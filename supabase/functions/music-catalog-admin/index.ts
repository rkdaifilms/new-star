import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

function corsFor(req: Request) {
  const origin = req.headers.get("Origin") || "";
  const allowed = new Set([
    "https://new-star-delta.vercel.app",
    "https://new-star-nepal.netlify.app",
  ]);
  const headers = {
    "Access-Control-Allow-Origin": allowed.has(origin) ? origin : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Vary": "Origin",
  };
  return headers;
}
const json = (data: unknown, status: number, headers: Record<string, string>) =>
  new Response(JSON.stringify(data), { status, headers });
const clean = (v: unknown, max = 240) =>
  typeof v === "string" ? v.trim().slice(0, max) : "";
const httpsUrl = (v: unknown) => {
  const value = clean(v, 2048);
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !!url.hostname && !url.username && !url.password ? url.toString() : null;
  } catch { return null; }
};
const validCountryCodes = (v: unknown): string[] => {
  if (!Array.isArray(v) || v.length > 250) throw new Error("Territory list is invalid.");
  const values = [...new Set(v.map(x => clean(x, 2).toUpperCase()))];
  if (values.some(x => !/^[A-Z]{2}$/.test(x))) throw new Error("Territory codes must be ISO alpha-2 codes.");
  return values;
};

Deno.serve(async (req: Request) => {
  const cors = corsFor(req);
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ ok: false, error: "POST required" }, 405, cors);
  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return json({ ok: false, error: "Server configuration incomplete" }, 503, cors);

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return json({ ok: false, error: "Authentication required" }, 401, cors);
  const userClient = createClient(url, anon, { global: { headers: { Authorization: authorization } } });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) return json({ ok: false, error: "Invalid session" }, 401, cors);

  const admin = createClient(url, service);
  const { data: role, error: roleError } = await admin.schema("private").from("admin_users")
    .select("role").eq("user_id", user.id).maybeSingle();
  if (roleError || role?.role !== "owner") return json({ ok: false, error: "Verified developer owner access only" }, 403, cors);

  try {
    const body = await req.json();
    const action = clean(body.action, 40);

    if (action === "list_pending") {
      const { data: reviews, error } = await admin.schema("private").from("music_catalog_rights_reviews")
        .select("*").eq("review_status", "pending").order("created_at", { ascending: true }).limit(100);
      if (error) throw error;
      const ids = (reviews || []).map((r: any) => r.track_id);
      const { data: tracks, error: trackError } = ids.length
        ? await admin.from("licensed_music_tracks").select("*").in("id", ids)
        : { data: [], error: null };
      if (trackError) throw trackError;
      const byId = new Map((tracks || []).map((t: any) => [t.id, t]));
      return json({ ok: true, reviews: (reviews || []).map((r: any) => ({ ...r, track: byId.get(r.track_id) || null })) }, 200, cors);
    }

    if (action === "submit_track") {
      const provider = clean(body.provider, 80);
      const providerTrackId = clean(body.provider_track_id, 180);
      const title = clean(body.title, 240);
      const artist = clean(body.artist, 240);
      const languageTag = clean(body.language_tag || "und", 40);
      const countryCode = clean(body.country_code, 2).toUpperCase();
      const duration = Number(body.duration_seconds);
      const providerPage = httpsUrl(body.provider_track_page);
      const evidence = httpsUrl(body.evidence_url);
      const rightsHolder = clean(body.rights_holder, 180);
      const licenseReference = clean(body.license_reference, 180);
      const preview = body.preview_url ? httpsUrl(body.preview_url) : null;
      const album = clean(body.album, 240) || null;
      const expires = body.license_expires_at ? new Date(body.license_expires_at).toISOString() : null;
      const territories = validCountryCodes(body.territory_codes ?? []);
      const genres = Array.isArray(body.genres) ? body.genres.slice(0, 20).map((x: unknown) => clean(x, 60)).filter(Boolean) : [];
      if (!provider || !providerTrackId || !title || !artist || !providerPage || !evidence ||
          !rightsHolder || !licenseReference || !Number.isInteger(duration) || duration < 1 || duration > 900 ||
          (countryCode && !/^[A-Z]{2}$/.test(countryCode)) ||
          (body.preview_url && !preview) ||
          body.catalog_distribution_allowed !== true || body.video_synchronization_allowed !== true) {
        return json({ ok: false, error: "Track metadata and explicit catalog + video-sync rights evidence are required." }, 400, cors);
      }
      if (expires && !Number.isFinite(Date.parse(expires))) return json({ ok: false, error: "Invalid license expiry date." }, 400, cors);
      const { data: track, error: insertError } = await admin.from("licensed_music_tracks").insert({
        provider, provider_track_id: providerTrackId, title, artist, album,
        language_tag: languageTag, country_code: countryCode || null, genres,
        duration_seconds: duration, preview_url: preview, license_status: "pending",
        catalog_distribution_allowed: false, video_synchronization_allowed: false,
        territory_codes: [], license_expires_at: null, is_active: false,
      }).select("id").single();
      if (insertError) throw insertError;
      const { data: review, error: reviewError } = await admin.schema("private").from("music_catalog_rights_reviews").insert({
        track_id: track.id, provider_track_page: providerPage, rights_holder: rightsHolder,
        license_reference: licenseReference, evidence_url: evidence, territory_codes: territories,
        catalog_distribution_allowed: true, video_synchronization_allowed: true,
        license_expires_at: expires, submitted_by: user.id, review_status: "pending",
      }).select("id,track_id,review_status").single();
      if (reviewError) {
        await admin.from("licensed_music_tracks").delete().eq("id", track.id);
        throw reviewError;
      }
      return json({ ok: true, review, message: "Track saved as pending. It is not visible in creator search until owner approval." }, 200, cors);
    }

    if (action === "approve_track" || action === "reject_track") {
      const reviewId = clean(body.review_id, 64);
      if (!/^[0-9a-f]{8}-[0-9a-f-]{27}$/i.test(reviewId)) return json({ ok: false, error: "Invalid review ID." }, 400, cors);
      const { data: review, error: reviewError } = await admin.schema("private").from("music_catalog_rights_reviews")
        .select("*").eq("id", reviewId).eq("review_status", "pending").maybeSingle();
      if (reviewError || !review) return json({ ok: false, error: "Pending rights review not found." }, 404, cors);
      const { data: track, error: trackError } = await admin.from("licensed_music_tracks")
        .select("id,provider,provider_track_id,title,artist,copyright_quarantined").eq("id", review.track_id).maybeSingle();
      if (trackError || !track) return json({ ok: false, error: "Catalog track not found." }, 404, cors);

      if (action === "approve_track") {
        const { count: claimCount, error: claimError } = await admin.schema("private")
          .from("music_copyright_claims").select("id", { count: "exact", head: true })
          .eq("track_id", track.id);
        if (claimError) throw claimError;
        if (track.copyright_quarantined === true || (claimCount || 0) > 0) {
          return json({ ok: false, error: "This track has a copyright claim history and cannot be reactivated. Submit a separately licensed replacement track." }, 409, cors);
        }
        if (!httpsUrl(review.evidence_url) || !httpsUrl(review.provider_track_page) ||
            !review.rights_holder || !review.license_reference ||
            review.catalog_distribution_allowed !== true || review.video_synchronization_allowed !== true ||
            (review.license_expires_at && Date.parse(review.license_expires_at) <= Date.now())) {
          return json({ ok: false, error: "Rights evidence is incomplete or expired. Approval blocked." }, 409, cors);
        }
        const { error } = await admin.from("licensed_music_tracks").update({
          license_status: "approved", catalog_distribution_allowed: true,
          video_synchronization_allowed: true, territory_codes: review.territory_codes,
          license_expires_at: review.license_expires_at, is_active: true,
        }).eq("id", track.id);
        if (error) throw error;
        await admin.schema("private").from("music_catalog_rights_reviews").update({
          review_status: "approved", reviewed_by: user.id, reviewed_at: new Date().toISOString(),
        }).eq("id", reviewId);
      } else {
        const reason = clean(body.rejection_reason, 500) || "Rights evidence was not approved.";
        const { error } = await admin.from("licensed_music_tracks").update({
          license_status: "revoked", catalog_distribution_allowed: false,
          video_synchronization_allowed: false, is_active: false,
        }).eq("id", track.id);
        if (error) throw error;
        await admin.schema("private").from("music_catalog_rights_reviews").update({
          review_status: "rejected", rejection_reason: reason,
          reviewed_by: user.id, reviewed_at: new Date().toISOString(),
        }).eq("id", reviewId);
      }
      await admin.schema("private").from("admin_audit_logs").insert({
        actor_id: user.id,
        action: action === "approve_track" ? "music_catalog_rights_approved" : "music_catalog_rights_rejected",
        target_type: "licensed_music_track",
        target_id: track.id,
        details: { review_id: reviewId, provider: track.provider, provider_track_id: track.provider_track_id },
      });
      return json({ ok: true, message: action === "approve_track" ? "Track approved for licensed catalog distribution and video synchronization." : "Track rejected and kept inactive." }, 200, cors);
    }

    return json({ ok: false, error: "Unknown music catalog admin action." }, 400, cors);
  } catch (error) {
    console.error("music-catalog-admin", error);
    return json({ ok: false, error: error instanceof Error ? error.message : "Music catalog admin failed." }, 500, cors);
  }
});
