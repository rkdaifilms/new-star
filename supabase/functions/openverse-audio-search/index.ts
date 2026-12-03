import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const ALLOWED_ORIGINS = new Set([
  "https://new-star-delta.vercel.app",
  "https://new-star-nepal.netlify.app",
  "https://new-star.rkdaifilms.workers.dev",
]);

const headersFor = (req: Request) => {
  const origin = req.headers.get("Origin") || "";
  return {
    "Access-Control-Allow-Origin": ALLOWED_ORIGINS.has(origin) ? origin : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Cache-Control": "private, max-age=30",
    "Vary": "Origin",
  };
};

const reply = (data: unknown, status: number, headers: Record<string, string>) =>
  new Response(JSON.stringify(data), { status, headers });

const clean = (value: unknown, max: number) =>
  typeof value === "string" ? value.trim().slice(0, max) : "";

function safeHttps(value: unknown): string | null {
  const raw = clean(value, 2048);
  try {
    const url = new URL(raw);
    return url.protocol === "https:" && !url.username && !url.password ? url.toString() : null;
  } catch {
    return null;
  }
}

Deno.serve(async (req: Request) => {
  const cors = headersFor(req);
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply({ ok: false, error: "POST required" }, 405, cors);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !anonKey || !serviceRoleKey) {
    return reply({ ok: false, error: "Music catalog service is not configured." }, 503, cors);
  }

  const origin = req.headers.get("Origin") || "";
  if (origin && !ALLOWED_ORIGINS.has(origin)) {
    return reply({ ok: false, error: "Origin not allowed" }, 403, cors);
  }

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) {
    return reply({ ok: false, error: "Authentication required" }, 401, cors);
  }

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) {
    return reply({ ok: false, error: "Valid signed-in session required" }, 401, cors);
  }

  let body: Record<string, unknown>;
  try {
    body = await req.json();
  } catch {
    return reply({ ok: false, error: "Invalid JSON" }, 400, cors);
  }

  const query = clean(body.query, 120);
  const countryCode = clean(body.countryCode, 2).toUpperCase();
  const languageTag = clean(body.languageTag, 35) || "und";
  const page = Number(body.page ?? 1);

  if (!query || !Number.isInteger(page) || page < 1 || page > 5) {
    return reply({ ok: false, error: "Enter a search term; page must be between 1 and 5." }, 400, cors);
  }
  if (!/^[A-Z]{2}$/.test(countryCode)) {
    return reply({ ok: true, providers: [], query, countryCode, languageTag, page, pageCount: 1, total: 0, tracks: [], notice: "Device country is unavailable. Set a supported country to check music rights territories." }, 200, cors);
  }

  // Only verified CC0 / Public Domain Mark tracks can enter the creator-facing music picker for Shorts and Long videos.
  // CC BY, NC, ND, ShareAlike, unreviewed provider previews and device files are excluded.
  const searchTerm = query.replace(/[^\p{L}\p{N}\s'-]/gu, " ").replace(/\s+/g, " ").trim();
  if (!searchTerm) {
    return reply({ ok: true, providers: [], query, countryCode, languageTag, page, pageCount: 1, total: 0, tracks: [], notice: "Search with a music title, mood or artist name." }, 200, cors);
  }

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const now = new Date().toISOString();
  const from = (page - 1) * 40;
  const to = from + 39;

  let catalogQuery = admin.from("licensed_music_tracks")
    .select("id,provider,provider_track_id,title,artist,language_tag,country_code,genres,duration_seconds,preview_url,license_id,license_version,license_url,source_url,attribution_text,territory_codes,license_expires_at,usage_count", { count: "exact" })
    .eq("license_status", "approved")
    .eq("catalog_distribution_allowed", true)
    .eq("video_synchronization_allowed", true)
    .eq("is_active", true)
    .eq("content_id_status", "verified_clear")
    .eq("copyright_quarantined", false)
    .in("license_id", ["cc0", "pdm"])
    .contains("territory_codes", [countryCode])
    .or("license_expires_at.is.null,license_expires_at.gt." + now)
    .or("title.ilike.%" + searchTerm + "%,artist.ilike.%" + searchTerm + "%,language_tag.ilike.%" + searchTerm + "%")
    .order("usage_count", { ascending: false })
    .range(from, to);

  const { data, error, count } = await catalogQuery;
  if (error) {
    console.error("Approved music catalog search failed", error.message);
    return reply({ ok: false, error: "Approved music catalog is temporarily unavailable." }, 503, cors);
  }

  const tracks = (data || []).map((row: Record<string, unknown>) => {
    const audioUrl = safeHttps(row.preview_url);
    const sourcePage = safeHttps(row.source_url);
    const licenseUrl = safeHttps(row.license_url);
    const licenseId = clean(row.license_id, 40).toLowerCase();
    const title = clean(row.title, 240);
    if (!audioUrl || !sourcePage || !licenseUrl || !title || !["cc0", "pdm"].includes(licenseId)) return null;

    return {
      id: "catalog:" + clean(row.id, 64),
      trackId: clean(row.id, 64),
      providerId: "new-star-approved-catalog",
      title,
      creator: clean(row.artist, 180),
      source: clean(row.provider, 80) || "New Star verified public-domain catalog",
      sourcePage,
      audioUrl,
      license: licenseId === "cc0" ? "CC0" : "Public Domain Mark",
      licenseId,
      licenseVersion: clean(row.license_version, 20),
      licenseUrl,
      attribution: clean(row.attribution_text, 1200),
      duration: Number(row.duration_seconds) || null,
      fileType: "audio",
      languageTag: clean(row.language_tag, 35) || "und",
      rightsReviewRequired: false,
      canAddToVideo: true,
    };
  }).filter((track: unknown) => track !== null);

  const total = Number(count) || 0;
  return reply({
    ok: true,
    providers: tracks.length ? ["New Star verified CC0 / Public Domain catalog"] : [],
    query,
    countryCode,
    languageTag,
    page,
    pageCount: Math.max(1, Math.min(5, Math.ceil(total / 40))),
    total,
    tracks,
    notice: "Only owner-reviewed CC0 / Public Domain tracks with documented recording rights, video-sync permission, territory coverage and clear rights checks are available here. Unreviewed external search results are never shown in this picker.",
  }, 200, cors);
});
