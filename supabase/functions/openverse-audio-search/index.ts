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

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return reply({ ok: false, error: "Invalid JSON" }, 400, cors); }
  const query = clean(body.query, 120);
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

  const [openverseResult, archiveResult] = await Promise.allSettled([openversePromise, archivePromise]);
  const openverseTracks = openverseResult.status === "fulfilled" ? openverseResult.value.tracks : [];
  const archiveTracks = archiveResult.status === "fulfilled" ? archiveResult.value : [];
  const tracks = [...openverseTracks, ...archiveTracks].slice(0, 30);
  if (tracks.length === 0) {
    console.error("Global free audio discovery providers unavailable or no candidates", {
      openverse: openverseResult.status === "rejected" ? String(openverseResult.reason) : "ok",
      internetArchive: archiveResult.status === "rejected" ? String(archiveResult.reason) : "ok",
    });
    return reply({ ok: false, error: "अभी कोई उपयुक्त free-license audio नहीं मिला। बाद में फिर खोजें।" }, 502, cors);
  }
  return reply({
    ok: true,
    providers: ["Openverse", "Internet Archive"],
    query,
    page,
    pageCount: Math.max(openverseResult.status === "fulfilled" ? openverseResult.value.pageCount : 1, archiveResult.status === "fulfilled" ? 5 : 1),
    total: tracks.length,
    tracks,
    notice: "Search candidates only. Internet Archive and Openverse license metadata can be incomplete or uploader-supplied. Every source, recording, commercial-use, attribution and video-sync permission must be reviewed before a track can be added to a published video.",
  }, 200, cors);
});
