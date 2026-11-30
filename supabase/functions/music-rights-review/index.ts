import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const allowedOrigins = new Set([
  "https://new-star-delta.vercel.app",
  "https://new-star-nepal.netlify.app",
  "https://new-star.rkdaifilms.workers.dev",
]);
function cors(req: Request) {
  const origin = req.headers.get("Origin") || "";
  const allowed = !origin || allowedOrigins.has(origin) ||
    (() => { try { const u = new URL(origin); return u.protocol === "https:" && u.hostname.startsWith("new-star-") && u.hostname.endsWith(".vercel.app") && u.hostname.includes("rkdaifilms-8858"); } catch { return false; } })();
  return {
    "Access-Control-Allow-Origin": origin && allowed ? origin : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Cache-Control": "no-store",
    "Vary": "Origin",
  };
}
const reply = (data: unknown, status: number, headers: Record<string,string>) =>
  new Response(JSON.stringify(data), { status, headers });
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const allowedLicenses = new Set(["CC0", "PDM", "BY"]);
const licenseIds: Record<string, string> = { CC0: "cc0", PDM: "pdm", BY: "by" };
const clean = (value: unknown, max: number) =>
  typeof value === "string" ? value.trim().slice(0, max) : "";
function httpsUrl(value: unknown): string | null {
  const raw = clean(value, 2048);
  try {
    const url = new URL(raw);
    return url.protocol === "https:" && !url.username && !url.password ? url.toString() : null;
  } catch { return null; }
}

Deno.serve(async (req: Request) => {
  const headers = cors(req);
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return reply({ ok: false, error: "POST required" }, 405, headers);
  const origin = req.headers.get("Origin") || "";
  if (origin && headers["Access-Control-Allow-Origin"] !== origin) return reply({ ok: false, error: "Origin not allowed" }, 403, headers);

  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return reply({ ok: false, error: "Music review service is not configured" }, 503, headers);
  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return reply({ ok: false, error: "Sign in required" }, 401, headers);

  const userClient = createClient(url, anon, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) return reply({ ok: false, error: "Valid signed-in session required" }, 401, headers);
  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return reply({ ok: false, error: "Invalid JSON" }, 400, headers); }
  const action = clean(body.action, 40);

  const ownerCheck = async () => {
    const { data, error } = await admin.schema("private").from("admin_users")
      .select("role").eq("user_id", user.id).maybeSingle();
    return !error && data?.role === "owner";
  };

  if (action === "submit_openverse_candidate") {
    const providerTrackId = clean(body.provider_track_id, 64);
    const title = clean(body.title, 240);
    const artist = clean(body.artist, 240);
    const rightsHolder = clean(body.rights_holder, 180);
    const license = clean(body.license, 20).toUpperCase();
    const licenseVersion = clean(body.license_version, 20);
    const licenseReference = clean(body.license_reference, 180);
    const licenseId = clean(body.license_id, 40).toLowerCase();
    const attributionText = clean(body.attribution_text, 1200);
    const contentIdStatus = clean(body.content_id_status, 30) || "unknown";
    const contentIdEvidenceUrl = httpsUrl(body.content_id_evidence_url);
    const languageTag = clean(body.language_tag, 35) || "und";
    const providerPage = httpsUrl(body.provider_track_page);
    const audioUrl = httpsUrl(body.audio_url);
    const licenseUrl = httpsUrl(body.license_url);
    const durationMs = Number(body.duration_ms);
    const confirmed = body.rights_holder_confirmed === true;
    if (!uuid.test(providerTrackId) || !title || title.length > 240 || artist.length > 240 ||
        rightsHolder.length < 2 || !confirmed || !allowedLicenses.has(license) ||
        licenseReference.length < 2 || licenseId !== licenseIds[license] || !providerPage || !audioUrl || !licenseUrl ||
        !["unknown", "not_registered", "verified_clear", "registered", "claim_reported"].includes(contentIdStatus) ||
        (contentIdEvidenceUrl === null && contentIdStatus !== "unknown") ||
        !/^[a-zA-Z0-9-]{2,35}$/.test(languageTag) ||
        !Number.isFinite(durationMs) || durationMs < 1000 || durationMs > 900000) {
      return reply({ ok: false, error: "Track details or rights declaration are incomplete. Confirm the actual rights holder and submit a valid commercial-reuse license." }, 400, headers);
    }

    const { data: existing, error: existingError } = await admin.from("licensed_music_tracks")
      .select("id,license_status").eq("provider", "openverse")
      .eq("provider_track_id", providerTrackId).maybeSingle();
    if (existingError) return reply({ ok: false, error: "Could not check whether this track was already submitted" }, 503, headers);
    if (existing) return reply({ ok: false, error: "This track has already been submitted for review", track_id: existing.id, status: existing.license_status }, 409, headers);

    const durationSeconds = Math.max(1, Math.ceil(durationMs / 1000));
    const { data: track, error: trackError } = await admin.from("licensed_music_tracks").insert({
      provider: "openverse",
      provider_track_id: providerTrackId,
      title,
      artist,
      language_tag: languageTag,
      genres: ["openverse", "pending-review"],
      duration_seconds: durationSeconds,
      preview_url: audioUrl,
      license_id: licenseId,
      license_version: licenseVersion,
      license_url: licenseUrl,
      source_url: providerPage,
      attribution_text: attributionText,
      content_id_status: contentIdStatus,
      content_id_evidence_url: contentIdEvidenceUrl,
      license_status: "pending",
      catalog_distribution_allowed: false,
      video_synchronization_allowed: false,
      territory_codes: [],
      is_active: false,
    }).select("id,title,artist,license_status").single();
    if (trackError || !track) {
      console.error("Pending music track insert failed", trackError?.message);
      return reply({ ok: false, error: "Could not create the pending music review record" }, 500, headers);
    }

    const { data: review, error: reviewError } = await admin.schema("private").from("music_catalog_rights_reviews").insert({
      track_id: track.id,
      provider_track_page: providerPage,
      rights_holder: rightsHolder,
      license_reference: licenseReference,
      license_id: licenseId,
      license_version: licenseVersion,
      attribution_text: attributionText,
      commercial_use_allowed: false,
      modification_allowed: false,
      content_id_status: contentIdStatus,
      content_id_evidence_url: contentIdEvidenceUrl,
      evidence_url: licenseUrl,
      territory_codes: [],
      catalog_distribution_allowed: false,
      video_synchronization_allowed: false,
      review_status: "pending",
      submitted_by: user.id,
    }).select("id,review_status,created_at").single();
    if (reviewError || !review) {
      await admin.from("licensed_music_tracks").delete().eq("id", track.id);
      console.error("Music rights review insert failed", reviewError?.message);
      return reply({ ok: false, error: "Could not save the rights review. No track was approved." }, 500, headers);
    }

    const { data: owners } = await admin.schema("private").from("admin_users").select("user_id").eq("role", "owner");
    const notices = (owners || []).map((owner: { user_id: string }) => ({
      user_id: owner.user_id,
      actor_id: user.id,
      type: "music_rights_review_pending",
      message: "A free music track is waiting for license and video-sync rights review.",
      is_read: false,
    }));
    const { error: auditError } = await admin.schema("private").from("music_catalog_rights_review_events").insert({
      review_id: review.id,
      track_id: track.id,
      actor_id: user.id,
      event_type: "submitted",
      reason: "Submitted for manual license and platform-rights verification",
      details: { provider: "openverse", license, license_id: licenseId, content_id_status: contentIdStatus },
    });
    if (auditError) {
      await admin.schema("private").from("music_catalog_rights_reviews").delete().eq("id", review.id);
      await admin.from("licensed_music_tracks").delete().eq("id", track.id);
      return reply({ ok: false, error: "Could not write the rights audit record; submission was rolled back." }, 500, headers);
    }
    if (notices.length) {
      const { error: noticeError } = await admin.from("notifications").insert(notices);
      if (noticeError) console.error("Music review notification failed", noticeError.message);
    }
    return reply({ ok: true, track, review, status: "pending", playable_in_video: false }, 201, headers);
  }

  if (action === "list_pending_reviews" || action === "decide_review" || action === "suspend_track") {
    if (!await ownerCheck()) return reply({ ok: false, error: "Verified Developer Owner access required" }, 403, headers);
    if (action === "suspend_track") {
      const trackId = clean(body.track_id, 64);
      const reason = clean(body.reason, 1000);
      if (!uuid.test(trackId) || reason.length < 5) {
        return reply({ ok: false, error: "Track ID and a clear suspension reason are required." }, 400, headers);
      }
      const { data: track, error: trackLoadError } = await admin.from("licensed_music_tracks")
        .select("id,license_status").eq("id", trackId).maybeSingle();
      if (trackLoadError || !track) return reply({ ok: false, error: "Track not found." }, 404, headers);
      const { error: disableError } = await admin.from("licensed_music_tracks").update({
        is_active: false,
        license_status: "revoked",
        catalog_distribution_allowed: false,
        video_synchronization_allowed: false,
        content_id_status: "claim_reported",
      }).eq("id", trackId);
      if (disableError) return reply({ ok: false, error: "Could not disable the track." }, 500, headers);
      const { error: auditError } = await admin.schema("private").from("music_catalog_rights_review_events").insert({
        track_id: trackId,
        actor_id: user.id,
        event_type: "suspended",
        reason,
        details: { previous_license_status: track.license_status },
      });
      if (auditError) {
        console.error("Music suspension audit failed", auditError.message);
        return reply({ ok: false, error: "Track disabled, but audit logging failed; owner review is required." }, 500, headers);
      }
      return reply({ ok: true, suspended: true, playable_in_video: false }, 200, headers);
    }

    if (action === "list_pending_reviews") {
      const { data: reviews, error } = await admin.schema("private").from("music_catalog_rights_reviews")
        .select("id,track_id,provider_track_page,rights_holder,license_reference,license_id,license_version,attribution_text,commercial_use_allowed,modification_allowed,content_id_status,content_id_evidence_url,evidence_url,territory_codes,catalog_distribution_allowed,video_synchronization_allowed,license_expires_at,review_status,submitted_by,created_at")
        .eq("review_status", "pending").order("created_at", { ascending: false }).limit(100);
      if (error) return reply({ ok: false, error: "Could not load pending music reviews" }, 500, headers);
      const ids = (reviews || []).map((row: { track_id: string }) => row.track_id);
      const { data: tracks, error: tracksError } = ids.length
        ? await admin.from("licensed_music_tracks").select("id,title,artist,provider,provider_track_id,duration_seconds,preview_url,license_status").in("id", ids)
        : { data: [], error: null };
      if (tracksError) return reply({ ok: false, error: "Could not load track metadata" }, 500, headers);
      const byId = new Map((tracks || []).map((track: { id: string }) => [track.id, track]));
      return reply({ ok: true, reviews: (reviews || []).map((row: { track_id: string }) => ({ ...row, track: byId.get(row.track_id) || null })) }, 200, headers);
    }

    const reviewId = clean(body.review_id, 64);
    const decision = clean(body.decision, 20);
    const reason = clean(body.rejection_reason, 1000);
    if (!uuid.test(reviewId) || !["approve", "reject"].includes(decision)) {
      return reply({ ok: false, error: "Invalid review decision" }, 400, headers);
    }
    const { data: review, error: loadError } = await admin.schema("private").from("music_catalog_rights_reviews")
      .select("id,track_id,review_status").eq("id", reviewId).maybeSingle();
    if (loadError || !review) return reply({ ok: false, error: "Music rights review not found" }, 404, headers);
    if (review.review_status !== "pending") return reply({ ok: false, error: "This review has already been decided" }, 409, headers);

    if (decision === "reject") {
      if (reason.length < 5) return reply({ ok: false, error: "A rejection reason is required" }, 400, headers);
      const { error: reviewError } = await admin.schema("private").from("music_catalog_rights_reviews").update({
        review_status: "rejected", rejection_reason: reason, reviewed_by: user.id, reviewed_at: new Date().toISOString(), updated_at: new Date().toISOString(),
      }).eq("id", reviewId).eq("review_status", "pending");
      if (reviewError) return reply({ ok: false, error: "Could not reject this music review" }, 500, headers);
      const { error: trackError } = await admin.from("licensed_music_tracks").update({
        license_status: "revoked", is_active: false, catalog_distribution_allowed: false, video_synchronization_allowed: false,
      }).eq("id", review.track_id);
      if (trackError) return reply({ ok: false, error: "Review rejected, but catalog track status needs reconciliation" }, 500, headers);
      const { error: auditError } = await admin.schema("private").from("music_catalog_rights_review_events").insert({
        review_id: reviewId, track_id: review.track_id, actor_id: user.id, event_type: "rejected", reason,
      });
      if (auditError) return reply({ ok: false, error: "Review rejected and track disabled, but audit logging failed." }, 500, headers);
      return reply({ ok: true, decision: "rejected", playable_in_video: false }, 200, headers);
    }

    const { data: claimTrack, error: claimTrackError } = await admin.from("licensed_music_tracks")
      .select("copyright_quarantined").eq("id", review.track_id).maybeSingle();
    if (claimTrackError || !claimTrack) return reply({ ok: false, error: "Could not verify copyright status for this track." }, 503, headers);
    const { count: claimCount, error: claimError } = await admin.schema("private")
      .from("music_copyright_claims").select("id", { count: "exact", head: true })
      .eq("track_id", review.track_id);
    if (claimError) return reply({ ok: false, error: "Could not verify previous copyright claims." }, 503, headers);
    if (claimTrack.copyright_quarantined === true || (claimCount || 0) > 0) {
      return reply({ ok: false, error: "This track has a copyright claim history and cannot be reactivated. Submit a separately licensed replacement track." }, 409, headers);
    }

    const catalogAllowed = body.catalog_distribution_allowed === true;
    const syncAllowed = body.video_synchronization_allowed === true;
    const commercialAllowed = body.commercial_use_allowed === true;
    const modificationAllowed = body.modification_allowed === true;
    const licenseId = clean(body.license_id, 40).toLowerCase();
    const licenseVersion = clean(body.license_version, 20);
    const attributionText = clean(body.attribution_text, 1200);
    const contentIdStatus = clean(body.content_id_status, 30);
    const contentIdEvidenceUrl = httpsUrl(body.content_id_evidence_url);
    const territories = Array.isArray(body.territory_codes)
      ? [...new Set(body.territory_codes.map((value) => clean(value, 2).toUpperCase()).filter((value) => /^[A-Z]{2}$/.test(value)))].slice(0, 250)
      : [];
    const expiresAt = body.license_expires_at ? new Date(String(body.license_expires_at)) : null;
    if (!catalogAllowed || !syncAllowed || !commercialAllowed || !modificationAllowed ||
        !["cc0", "pdm", "by"].includes(licenseId) || !licenseVersion || territories.length === 0 ||
        !httpsUrl(body.license_url) || !httpsUrl(body.source_url) ||
        contentIdStatus !== "verified_clear" ||
        !contentIdEvidenceUrl ||
        (licenseId === "by" && attributionText.length < 10) ||
        (body.license_expires_at && (!expiresAt || !Number.isFinite(expiresAt.getTime()) || expiresAt.getTime() <= Date.now()))) {
      return reply({ ok: false, error: "Approval requires evidence for commercial use, editing, catalog distribution, video synchronization, explicit territories, attribution when required, and a checked Content ID status." }, 400, headers);
    }
    const expiry = expiresAt?.toISOString() || null;
    const { error: trackError } = await admin.from("licensed_music_tracks").update({
      license_status: "approved",
      catalog_distribution_allowed: true,
      video_synchronization_allowed: true,
      license_id: licenseId,
      license_version: licenseVersion,
      license_url: httpsUrl(body.license_url),
      source_url: httpsUrl(body.source_url),
      attribution_text: attributionText,
      content_id_status: contentIdStatus,
      content_id_evidence_url: contentIdEvidenceUrl,
      territory_codes: territories,
      license_expires_at: expiry,
      is_active: true,
    }).eq("id", review.track_id);
    if (trackError) return reply({ ok: false, error: "Could not activate the approved music track" }, 500, headers);
    const { error: reviewError } = await admin.schema("private").from("music_catalog_rights_reviews").update({
      review_status: "approved",
      license_id: licenseId,
      license_version: licenseVersion,
      attribution_text: attributionText,
      commercial_use_allowed: true,
      modification_allowed: true,
      content_id_status: contentIdStatus,
      content_id_evidence_url: contentIdEvidenceUrl,
      catalog_distribution_allowed: true,
      video_synchronization_allowed: true,
      territory_codes: territories,
      license_expires_at: expiry,
      reviewed_by: user.id,
      reviewed_at: new Date().toISOString(),
      updated_at: new Date().toISOString(),
    }).eq("id", reviewId).eq("review_status", "pending");
    if (reviewError) {
      await admin.from("licensed_music_tracks").update({
        license_status: "pending", is_active: false, catalog_distribution_allowed: false, video_synchronization_allowed: false,
      }).eq("id", review.track_id);
      return reply({ ok: false, error: "Review update failed; the track has been kept disabled" }, 500, headers);
    }
    const { error: auditError } = await admin.schema("private").from("music_catalog_rights_review_events").insert({
      review_id: reviewId,
      track_id: review.track_id,
      actor_id: user.id,
      event_type: "approved",
      reason: "Owner approved documented license scope",
      details: { license_id: licenseId, license_version: licenseVersion, territories, content_id_status: contentIdStatus },
    });
    if (auditError) {
      await admin.from("licensed_music_tracks").update({
        license_status: "pending", is_active: false, catalog_distribution_allowed: false, video_synchronization_allowed: false,
      }).eq("id", review.track_id);
      await admin.schema("private").from("music_catalog_rights_reviews").update({
        review_status: "pending", reviewed_by: null, reviewed_at: null, updated_at: new Date().toISOString(),
      }).eq("id", reviewId);
      return reply({ ok: false, error: "Audit logging failed; track and review were returned to disabled pending status." }, 500, headers);
    }
    return reply({ ok: true, decision: "approved", playable_in_video: true }, 200, headers);
  }

  return reply({ ok: false, error: "Unknown music review action" }, 400, headers);
});
