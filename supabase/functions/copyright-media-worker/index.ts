import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const encoder = new TextEncoder();
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
});

function hexBytes(value: string): Uint8Array | null {
  if (!/^[0-9a-f]{64}$/i.test(value)) return null;
  const bytes = new Uint8Array(32);
  for (let i = 0; i < 32; i++) bytes[i] = Number.parseInt(value.slice(i * 2, i * 2 + 2), 16);
  return bytes;
}

function equalBytes(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

async function authorized(req: Request, raw: string, secret: string): Promise<boolean> {
  const timestamp = req.headers.get("x-newstar-timestamp") || "";
  const signature = hexBytes(req.headers.get("x-newstar-signature") || "");
  const seconds = Number(timestamp);
  if (!/^\d{10}$/.test(timestamp) || !signature || !Number.isFinite(seconds) ||
      Math.abs(Date.now() / 1000 - seconds) > 300) return false;
  const key = await crypto.subtle.importKey("raw", encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const expected = new Uint8Array(await crypto.subtle.sign(
    "HMAC", key, encoder.encode(timestamp + "." + raw),
  ));
  return equalBytes(expected, signature);
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST required" }, 405);
  const secret = Deno.env.get("COPYRIGHT_MEDIA_WORKER_SECRET") || "";
  const url = Deno.env.get("SUPABASE_URL") || "";
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
  if (!secret || !url || !service) return json({ ok: false, error: "Copyright media worker is not configured" }, 503);

  const raw = await req.text();
  if (raw.length > 64_000) return json({ ok: false, error: "Payload too large" }, 413);
  if (!await authorized(req, raw, secret)) return json({ ok: false, error: "Worker signature invalid or expired" }, 401);

  let body: Record<string, unknown>;
  try { body = JSON.parse(raw); } catch { return json({ ok: false, error: "Invalid JSON" }, 400); }
  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });

  if (body.action === "claim") {
    const requested = Number(body.limit ?? 5);
    const limit = Number.isInteger(requested) ? Math.min(10, Math.max(1, requested)) : 5;
    const { data, error } = await admin.schema("private").rpc("claim_copyright_media_scan_jobs", { p_limit: limit });
    if (error) return json({ ok: false, error: "Could not claim copyright scan jobs" }, 503);
    return json({ ok: true, jobs: data || [] });
  }

  if (body.action !== "complete") return json({ ok: false, error: "Unknown worker action" }, 400);
  const jobId = typeof body.job_id === "string" ? body.job_id : "";
  const videoId = typeof body.video_id === "string" ? body.video_id : "";
  const streamId = typeof body.stream_video_id === "string" ? body.stream_video_id : "";
  const eventId = typeof body.provider_event_id === "string" ? body.provider_event_id.slice(0, 180) : "";
  const status = typeof body.status === "string" ? body.status : "";
  if (!/^[0-9a-f-]{36}$/i.test(jobId) || !/^[0-9a-f-]{36}$/i.test(videoId) ||
      !/^[a-zA-Z0-9_-]{8,128}$/.test(streamId) || eventId.length < 3 ||
      !["passed", "match_found", "inconclusive", "failed"].includes(status)) {
    return json({ ok: false, error: "Invalid scan completion fields" }, 400);
  }
  const matches = Array.isArray(body.matches) ? body.matches.slice(0, 5) : [];
  const safeMatches = matches.map((item) => {
    if (!item || typeof item !== "object" || Array.isArray(item)) return {};
    const value = item as Record<string, unknown>;
    return {
      title: typeof value.title === "string" ? value.title.slice(0, 180) : "",
      artist: typeof value.artist === "string" ? value.artist.slice(0, 180) : "",
      isrc: typeof value.isrc === "string" ? value.isrc.slice(0, 20) : "",
      score: Number.isFinite(Number(value.score)) ? Math.max(0, Math.min(100, Number(value.score))) : null,
    };
  });

  const result = await admin.schema("private").rpc("complete_copyright_media_scan_job", {
    p_job_id: jobId,
    p_video_id: videoId,
    p_stream_video_id: streamId,
    p_provider_event_id: eventId,
    p_status: status,
    p_result: { provider: "acrcloud", status, matches: safeMatches },
  });
  if (result.error) {
    const conflict = result.error.message.includes("not currently claimed");
    return json({ ok: false, retry: !conflict,
      error: conflict ? "Job is not currently claimed or event was already processed" :
        "Could not atomically save copyright scan result" }, conflict ? 409 : 503);
  }
  return json({
    ...(result.data && typeof result.data === "object" ? result.data : { ok: true, status }),
    note: status === "passed"
      ? "No reference match was returned. This is not legal copyright clearance; creator rights declaration still applies."
      : "Video remains private for human rights review. A fingerprint match alone is not a legal claim.",
  });
});
