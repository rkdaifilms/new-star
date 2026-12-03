import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const OPENVERSE_AUDIO_URL = "https://api.openverse.org/v1/audio/";
const ALLOWED_LICENSES = "cc0,pdm,by,by-sa";
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
  "Cache-Control": "private, max-age=120",
};

type OpenverseAudio = {
  id?: string;
  title?: string | null;
  creator?: string | null;
  creator_url?: string | null;
  url?: string | null;
  foreign_landing_url?: string | null;
  license?: string | null;
  license_version?: string | null;
  license_url?: string | null;
  attribution?: string | null;
  provider?: string | null;
  duration?: number | null;
  category?: string | null;
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json({ ok: false, error: "Method not allowed" }, 405);

  let body: { query?: unknown };
  try {
    body = await request.json();
  } catch {
    return json({ ok: false, error: "Invalid JSON body" }, 400);
  }

  const rawQuery = typeof body.query === "string" ? body.query.trim() : "";
  if (rawQuery.length > 160) return json({ ok: false, error: "Search query is too long" }, 400);
  const query = rawQuery || "instrumental background music";

  const url = new URL(OPENVERSE_AUDIO_URL);
  url.searchParams.set("q", query);
  url.searchParams.set("category", "music");
  url.searchParams.set("license_type", "commercial");
  url.searchParams.set("license", ALLOWED_LICENSES);
  url.searchParams.set("filter_dead", "true");
  url.searchParams.set("mature", "false");
  url.searchParams.set("page", "1");
  url.searchParams.set("page_size", "20");

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 10_000);
  try {
    const upstream = await fetch(url, {
      method: "GET",
      headers: { Accept: "application/json" },
      signal: controller.signal,
    });
    if (!upstream.ok) {
      console.error("Openverse audio search failed", upstream.status);
      const status = upstream.status === 429 ? 503 : 502;
      return json({
        ok: false,
        error: upstream.status === 429
          ? "Music catalog is busy. Please try again shortly."
          : "Music catalog search is temporarily unavailable.",
      }, status);
    }

    const payload = await upstream.json();
    const rawResults = Array.isArray(payload?.results) ? payload.results as OpenverseAudio[] : [];
    const results = rawResults.flatMap((item) => {
      const previewUrl = typeof item.url === "string" ? item.url : "";
      const title = typeof item.title === "string" ? item.title.trim() : "";
      if (!previewUrl.startsWith("https://") || !title || item.category !== "music") return [];
      const license = (item.license || "").toLowerCase();
      if (!ALLOWED_LICENSES.split(",").includes(license)) return [];
      const creator = typeof item.creator === "string" && item.creator.trim()
        ? item.creator.trim()
        : "Unknown creator";
      const licenseVersion = item.license_version || "";
      const licenseLabel = `${license.toUpperCase()}${licenseVersion ? ` ${licenseVersion}` : ""}`;
      const attribution = typeof item.attribution === "string" && item.attribution.trim()
        ? item.attribution.trim()
        : `${title} by ${creator} · ${licenseLabel}`;
      return [{
        id: item.id || previewUrl,
        title: title.slice(0, 180),
        creator: creator.slice(0, 180),
        creator_url: item.creator_url || "",
        preview_url: previewUrl,
        landing_url: item.foreign_landing_url || "",
        license,
        license_label: licenseLabel,
        license_url: item.license_url || "",
        attribution: attribution.slice(0, 700),
        provider: item.provider || "Openverse",
        duration_ms: typeof item.duration === "number" ? item.duration : 0,
      }];
    });

    return json({
      ok: true,
      query,
      count: results.length,
      results,
      source: "Openverse",
      usage_note: "Open-license music filtered for commercial-use licenses. Preserve creator and license attribution when required.",
    });
  } catch (error) {
    console.error("Music catalog request failed", error);
    return json({ ok: false, error: "Music catalog connection failed. Please try again." }, 502);
  } finally {
    clearTimeout(timeout);
  }
});
