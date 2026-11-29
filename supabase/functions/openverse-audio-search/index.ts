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
    license: "cc0,by,by-sa,pdm",
    license_type: "commercial",
    category: "music,sound_effect",
    filter_dead: "true",
    mature: "false",
  });
  try {
    const response = await fetch("https://api.openverse.org/v1/audio/?" + params.toString(), {
      headers: { "Accept": "application/json", "User-Agent": "NewStarCreatorHub/1.0 (openly licensed audio discovery)" },
      signal: AbortSignal.timeout(12000),
    });
    if (!response.ok) {
      console.error("Openverse response", response.status);
      return reply({ ok: false, error: response.status === 429 ? "Free music search is busy. Try again shortly." : "Free music provider is temporarily unavailable." }, 502, cors);
    }
    const payload = await response.json();
    const results = Array.isArray(payload.results) ? payload.results : [];
    const tracks = results.slice(0, 20).map((item: Record<string, unknown>) => ({
      id: clean(item.id, 160),
      title: clean(item.title, 240),
      creator: clean(item.creator, 180),
      source: clean(item.provider, 80),
      sourcePage: safeHttps(item.foreign_landing_url),
      audioUrl: safeHttps(item.url),
      license: clean(item.license, 40).toUpperCase(),
      licenseId: clean(item.license, 40).toLowerCase(),
      licenseVersion: clean(item.license_version, 20),
      licenseUrl: safeHttps(item.license_url),
      attribution: clean(item.attribution, 800),
      duration: Number.isFinite(Number(item.duration)) ? Number(item.duration) : null,
      fileType: clean(item.filetype, 12),
      // Discovery only: Openverse warns that license metadata may be inaccurate.
      // Never treat a search result as approved for synchronization or redistribution.
      rightsReviewRequired: true,
      canAddToVideo: false,
    })).filter((track: Record<string, unknown>) =>
      track.id && track.title && track.sourcePage && track.licenseUrl
    );
    return reply({
      ok: true,
      provider: "Openverse",
      query,
      page,
      pageCount: Math.min(Number(payload.page_count) || 1, 5),
      total: Number(payload.result_count) || tracks.length,
      tracks,
      notice: "Search candidates only. Each source license and video-sync permission must be reviewed before a track can be added to a published video.",
    }, 200, cors);
  } catch (error) {
    console.error("Openverse audio search failed", error);
    return reply({ ok: false, error: "Could not reach the free music catalog." }, 502, cors);
  }
});
