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
    "Cache-Control": "private, max-age=60",
    "Vary": "Origin",
  };
};
const reply = (data: unknown, status: number, headers: Record<string, string>) =>
  new Response(JSON.stringify(data), { status, headers });
const clean = (v: unknown, max: number) =>
  typeof v === "string" ? v.trim().slice(0, max) : "";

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
  if (!supabaseUrl || !anonKey) return reply({ ok: false, error: "Server configuration incomplete" }, 503, cors);

  const origin = req.headers.get("Origin") || "";
  if (origin && !ALLOWED_ORIGINS.has(origin)) return reply({ ok: false, error: "Origin not allowed" }, 403, cors);

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return reply({ ok: false, error: "Authentication required" }, 401, cors);
  const supabase = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: authError } = await supabase.auth.getUser();
  if (authError || !user) return reply({ ok: false, error: "Valid signed-in session required" }, 401, cors);

  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const admin = serviceRoleKey ? createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  }) : null;

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return reply({ ok: false, error: "Invalid JSON" }, 400, cors); }
  const query = clean(body.query, 120);
  const countryCode = clean(body.countryCode, 2).toUpperCase();
  const languageTag = clean(body.languageTag, 35) || "und";
  const page = Number(body.page ?? 1);
  if (!query || !Number.isInteger(page) || page < 1 || page > 5) {
    return reply({ ok: false, error: "Enter a search term; page must be between 1 and 5." }, 400, cors);
  }

  const params = new URLSearchParams({
    q: query,
    page: String(page),
    page_size: "20",
    license: "cc0,by,pdm",
    license_type: "commercial",
    category: "music,sound_effect",
    filter_dead: "true",
    mature: "false",
  });

  const catalogPromise = (async () => {
    if (!admin || !/^[A-Z]{2}$/.test(countryCode)) return [];
    const now = new Date().toISOString();
    const { data, error } = await admin.from("licensed_music_tracks")
      .select("id,provider,provider_track_id,title,artist,language_tag,country_code,genres,duration_seconds,preview_url,license_id,license_version,license_url,source_url,attribution_text,territory_codes,license_expires_at,license_status,catalog_distribution_allowed,video_synchronization_allowed,is_active,content_id_status,copyright_quarantined")
      .eq("license_status", "approved")
      .eq("catalog_distribution_allowed", true)
      .eq("video_synchronization_allowed", true)
      .eq("is_active", true)
      .eq("content_id_status", "verified_clear")
      .eq("copyright_quarantined", false)
      .contains("territory_codes", [countryCode])
      .or("license_expires_at.is.null,license_expires_at.gt." + now)
      .order("usage_count", { ascending: false })
      .limit(40);
    if (error) throw error;
    return (data || []).map((row: Record<string, unknown>) => {
      const audioUrl = safeHttps(row.preview_url);
      const sourcePage = safeHttps(row.source_url);
      const licenseUrl = safeHttps(row.license_url);
      if (!audioUrl || !sourcePage || !licenseUrl) return null;
      const licenseId = clean(row.license_id, 40).toLowerCase();
      if (!["cc0", "pdm", "by"].includes(licenseId)) return null;
      const title = clean(row.title, 240);
      if (!title) return null;
      return {
        id: "catalog:" + clean(row.id, 64),
        trackId: clean(row.id, 64),
        providerId: "new-star-approved-catalog",
        title,
        creator: clean(row.artist, 180),
        source: clean(row.provider, 80) || "New Star approved catalog",
        sourcePage,
        audioUrl,
        license: (licenseId === "by" ? "CC BY" : licenseId.toUpperCase()) + (clean(row.license_version, 20) ? " " + clean(row.license_version, 20) : ""),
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
  })();

  const jamendoPromise = (async () => {
    const clientId = clean(Deno.env.get("JAMENDO_CLIENT_ID"), 180);
    if (!clientId) return [];
    const jamendoParams = new URLSearchParams({
      client_id: clientId,
      format: "json",
      limit: "20",
      offset: String((page - 1) * 20),
      search: query,
      include: "licenses",
      ccnc: "0",
      ccnd: "0",
    });
    const response = await fetch("https://api.jamendo.com/v3.0/tracks/?" + jamendoParams.toString(), {
      headers: { "Accept": "application/json", "User-Agent": "NewStarCreatorHub/1.0 (licensed music discovery)" },
      signal: AbortSignal.timeout(10000),
    });
    if (!response.ok) throw new Error("Jamendo provider status " + response.status);
    const payload = await response.json();
    const results = Array.isArray(payload.results) ? payload.results : [];
    return results.map((item: Record<string, unknown>) => {
      const id = clean(item.id, 80);
      const title = clean(item.name, 240);
      const audioUrl = safeHttps(item.audio);
      const licenseUrl = safeHttps(item.license_ccurl);
      if (!id || !title || !audioUrl || !licenseUrl) return null;
      const creator = clean(item.artist_name, 180);
      const license = clean(item.license_ccname, 80) || "Creative Commons";
      return {
        id: "jamendo:" + id,
        providerId: "jamendo",
        title,
        creator,
        source: "Jamendo",
        sourcePage: "https://www.jamendo.com/track/" + encodeURIComponent(id),
        audioUrl,
        license,
        licenseId: new URL(licenseUrl).pathname.split("/").filter(Boolean).slice(-2, -1)[0] || "",
        licenseVersion: new URL(licenseUrl).pathname.split("/").filter(Boolean).slice(-1)[0] || "",
        licenseUrl,
        attribution: creator ? title + " by " + creator + " · Jamendo" : title + " · Jamendo",
        duration: Number.isFinite(Number(item.duration)) ? Number(item.duration) : null,
        fileType: "mp3",
        languageTag: languageTag,
        rightsReviewRequired: true,
        canAddToVideo: false,
      };
    }).filter((track: unknown) => track !== null);
  })();

  const openversePromise = (async () => {
    const response = await fetch("https://api.openverse.org/v1/audio/?" + params.toString(), {
      headers: { "Accept": "application/json", "User-Agent": "NewStarCreatorHub/1.0 (openly licensed audio discovery)" },
      signal: AbortSignal.timeout(12000),
    });
    if (!response.ok) throw new Error("Openverse provider status " + response.status);
    const payload = await response.json();
    const results = Array.isArray(payload.results) ? payload.results : [];
    const tracks = results.slice(0, 20).map((item: Record<string, unknown>) => ({
      id: clean(item.id, 160),
      providerId: "openverse",
      title: clean(item.title, 240),
      creator: clean(item.creator, 180),
      source: clean(item.provider, 80) || "Openverse",
      sourcePage: safeHttps(item.foreign_landing_url),
      audioUrl: safeHttps(item.url),
      license: clean(item.license, 40).toUpperCase(),
      licenseId: clean(item.license, 40).toLowerCase(),
      licenseVersion: clean(item.license_version, 20),
      licenseUrl: safeHttps(item.license_url),
      attribution: clean(item.attribution, 800),
      duration: Number.isFinite(Number(item.duration)) ? Number(item.duration) : null,
      fileType: clean(item.filetype, 12),
      rightsReviewRequired: true,
      canAddToVideo: false,
    })).filter((track: Record<string, unknown>) =>
      track.id && track.title && track.sourcePage && track.licenseUrl
    );
    return { tracks, pageCount: Math.min(Number(payload.page_count) || 1, 5) };
  })();

  const archivePromise = (async () => {
    const escaped = query.replace(/(["\\])/g, "\\$1");
    const licenseQueries = [
      { id: "cc0", query: "mediatype:audio AND licenseurl:http*creativecommons.org/publicdomain/zero/1.0* AND title:\"" + escaped + "\"" },
      { id: "by", query: "mediatype:audio AND licenseurl:http*creativecommons.org/licenses/by/* AND title:\"" + escaped + "\"" },
    ];
    const searchResults = await Promise.all(licenseQueries.map(async (entry) => {
      const searchParams = new URLSearchParams({ q: entry.query, output: "json", rows: "5", page: String(page) });
      for (const field of ["identifier", "title", "creator", "licenseurl", "language"]) searchParams.append("fl[]", field);
      const response = await fetch("https://archive.org/advancedsearch.php?" + searchParams.toString(), {
        headers: { "Accept": "application/json", "User-Agent": "NewStarCreatorHub/1.0 (licensed audio discovery)" },
        signal: AbortSignal.timeout(10000),
      });
      if (!response.ok) throw new Error("Internet Archive search status " + response.status);
      const payload = await response.json();
      return Array.isArray(payload.response?.docs) ? payload.response.docs : [];
    }));
    const seen = new Set<string>();
    const candidates = searchResults.flat().filter((item: Record<string, unknown>) => {
      const id = clean(item.identifier, 100);
      if (!id || seen.has(id)) return false;
      seen.add(id);
      return true;
    }).slice(0, 10);

    return await Promise.all(candidates.map(async (item: Record<string, unknown>) => {
      const identifier = clean(item.identifier, 100);
      try {
        const response = await fetch("https://archive.org/metadata/" + encodeURIComponent(identifier), {
          headers: { "Accept": "application/json", "User-Agent": "NewStarCreatorHub/1.0 (licensed audio discovery)" },
          signal: AbortSignal.timeout(10000),
        });
        if (!response.ok) return null;
        const metadataPayload = await response.json();
        const metadata = metadataPayload.metadata || {};
        const licenseUrl = safeHttps(metadata.licenseurl);
        if (!licenseUrl) return null;
        const licensePath = new URL(licenseUrl).pathname.toLowerCase();
        const isCc0 = licensePath.includes("/publicdomain/zero/1.0");
        const byMatch = licensePath.match(/\/licenses\/by\/(4\.0|3\.0|2\.5)\/?$/);
        if (!isCc0 && !byMatch) return null;
        const files = Array.isArray(metadataPayload.files) ? metadataPayload.files : [];
        const audioFile = files
          .filter((entry: Record<string, unknown>) => {
            const name = clean(entry.name, 300).toLowerCase();
            const format = clean(entry.format, 80).toLowerCase();
            return /\.(mp3|wav|flac|ogg|m4a|aac)$/i.test(name) &&
              !name.includes("__ia_thumb") &&
              (entry.source === "original" || format.includes("mp3") || format.includes("flac"));
          })
          .sort((a: Record<string, unknown>, b: Record<string, unknown>) => {
            const rank = (value: Record<string, unknown>) => clean(value.name, 300).toLowerCase().endsWith(".mp3") ? 0 : 1;
            return rank(a) - rank(b);
          })[0];
        if (!audioFile) return null;
        const filename = clean(audioFile.name, 300);
        const audioUrl = safeHttps("https://archive.org/download/" + encodeURIComponent(identifier) + "/" +
          filename.split("/").map((part) => encodeURIComponent(part)).join("/"));
        if (!audioUrl) return null;
        const creator = Array.isArray(metadata.creator) ? clean(metadata.creator[0], 180) : clean(metadata.creator, 180);
        const title = clean(metadata.title, 240) || clean(item.title, 240);
        if (!title) return null;
        const licenseId = isCc0 ? "cc0" : "by";
        const licenseVersion = isCc0 ? "1.0" : (byMatch?.[1] || "");
        return {
          id: "ia:" + identifier,
          providerId: "internet-archive",
          title,
          creator,
          source: "Internet Archive",
          sourcePage: "https://archive.org/details/" + encodeURIComponent(identifier),
          audioUrl,
          license: isCc0 ? "CC0" : "CC BY",
          licenseId,
          licenseVersion,
          licenseUrl,
          attribution: isCc0 ? "" : (" " + title + " by " + (creator || "Unknown creator") + " · Internet Archive"),
          duration: null,
          fileType: filename.split(".").pop() || "",
          rightsReviewRequired: true,
          canAddToVideo: false,
        };
      } catch (error) {
        console.error("Internet Archive item metadata failed", identifier, error);
        return null;
      }
    })).then((tracks) => tracks.filter((track) => track !== null));
  })();

  const [catalogResult, openverseResult, archiveResult, jamendoResult] = await Promise.allSettled([
    catalogPromise, openversePromise, archivePromise, jamendoPromise,
  ]);
  const catalogTracks = catalogResult.status === "fulfilled" ? catalogResult.value : [];
  const openverseTracks = openverseResult.status === "fulfilled" ? openverseResult.value.tracks : [];
  const archiveTracks = archiveResult.status === "fulfilled" ? archiveResult.value : [];
  const jamendoTracks = jamendoResult.status === "fulfilled" ? jamendoResult.value : [];
  const seenIds = new Set<string>();
  const seenUrls = new Set<string>();
  const tracks = [...catalogTracks, ...openverseTracks, ...archiveTracks, ...jamendoTracks]
    .filter((track: Record<string, unknown>) => {
      const id = clean(track.id, 200);
      const url = clean(track.audioUrl, 2048);
      if (!id || !url || seenIds.has(id) || seenUrls.has(url)) return false;
      seenIds.add(id);
      seenUrls.add(url);
      return true;
    })
    .slice(0, 90);
  const providers = [
    ...(catalogTracks.length ? ["New Star approved catalog"] : []),
    ...(openverseResult.status === "fulfilled" ? ["Openverse"] : []),
    ...(archiveResult.status === "fulfilled" ? ["Internet Archive"] : []),
    ...(jamendoTracks.length ? ["Jamendo"] : []),
  ];
  const allExternalProvidersFailed =
    openverseResult.status === "rejected" &&
    archiveResult.status === "rejected" &&
    (Deno.env.get("JAMENDO_CLIENT_ID") ? jamendoResult.status === "rejected" : true);
  if (tracks.length === 0 && allExternalProvidersFailed) {
    console.error("All global music discovery providers failed", {
      openverse: openverseResult.status === "rejected" ? String(openverseResult.reason) : "ok",
      internetArchive: archiveResult.status === "rejected" ? String(archiveResult.reason) : "ok",
      jamendo: jamendoResult.status === "rejected" ? String(jamendoResult.reason) : "not-configured-or-ok",
      catalog: catalogResult.status === "rejected" ? String(catalogResult.reason) : "ok",
    });
    return reply({ ok: false, error: "Music catalogs अभी उपलब्ध नहीं हैं। थोड़ी देर बाद फिर खोजें।" }, 502, cors);
  }
  return reply({
    ok: true,
    providers,
    query,
    countryCode,
    languageTag,
    page,
    pageCount: Math.max(
      openverseResult.status === "fulfilled" ? openverseResult.value.pageCount : 1,
      archiveResult.status === "fulfilled" ? 5 : 1,
      jamendoTracks.length === 20 ? 5 : 1,
    ),
    total: tracks.length,
    tracks,
    notice: "Only tracks from New Star's approved catalog are enabled for video synchronization. External Openverse, Internet Archive and Jamendo results are previews until the track's rights holder, commercial-use, adaptation, attribution, territory and Content ID status have been verified.",
  }, 200, cors);
});
