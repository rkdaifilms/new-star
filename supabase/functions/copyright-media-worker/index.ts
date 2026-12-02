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
  if (raw.length > 3_000_000) return json({ ok: false, error: "Payload too large" }, 413);
  if (!await authorized(req, raw, secret)) return json({ ok: false, error: "Worker signature invalid or expired" }, 401);

  let body: Record<string, unknown>;
  try { body = JSON.parse(raw); } catch { return json({ ok: false, error: "Invalid JSON" }, 400); }
  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });

  if (body.action === "heartbeat") {
    const jobId = typeof body.job_id === "string" ? body.job_id : "";
    const attempt = body.attempt;
    if (!/^[0-9a-f-]{36}$/i.test(jobId) || !Number.isInteger(attempt) || Number(attempt) < 1) {
      return json({ ok: false, error: "Invalid copyright scan job ID" }, 400);
    }
    const { data, error } = await admin.schema("private")
      .rpc("heartbeat_copyright_media_scan_job", { p_job_id: jobId, p_attempt: attempt });
    if (error) return json({ ok: false, error: "Could not refresh copyright scan job lease" }, 503);
    if (data !== true) return json({ ok: false, error: "Copyright scan job is no longer claimed" }, 409);
    return json({ ok: true, heartbeat: true });
  }

  if (body.action === "claim") {
    const requested = Number(body.limit ?? 5);
    const limit = Number.isInteger(requested) ? Math.min(10, Math.max(1, requested)) : 5;
    const { data, error } = await admin.schema("private").rpc("claim_copyright_media_scan_jobs", { p_limit: limit });
    if (error) return json({ ok: false, error: "Could not claim copyright scan jobs" }, 503);
    return json({ ok: true, jobs: data || [] });
  }

  if (body.action === "identify") {
    const acrHost = Deno.env.get("ACR_CLOUD_HOST") || Deno.env.get("ACRCLOUD_HOST") || "";
    const acrKey = Deno.env.get("ACR_CLOUD_ACCESS_KEY") || Deno.env.get("ACRCLOUD_ACCESS_KEY") || "";
    const acrSecret = Deno.env.get("ACR_CLOUD_ACCESS_SECRET") || Deno.env.get("ACRCLOUD_ACCESS_SECRET") || "";
    if (!/^identify-(eu-west-1|ap-southeast-1|us-west-2)\.acrcloud\.com$/i.test(acrHost) || !acrKey || !acrSecret) {
      return json({ ok: false, error: "ACRCloud provider is not configured" }, 503);
    }

    const jobId = typeof body.job_id === "string" ? body.job_id : "";
    const videoId = typeof body.video_id === "string" ? body.video_id : "";
    const streamId = typeof body.stream_video_id === "string" ? body.stream_video_id : "";
    const attempt = body.attempt;
    const samples = Array.isArray(body.samples) ? body.samples : [];
    if (!/^[0-9a-f-]{36}$/i.test(jobId) || !/^[0-9a-f-]{36}$/i.test(videoId) ||
        !/^[a-zA-Z0-9_-]{8,128}$/.test(streamId) || !Number.isInteger(attempt) || Number(attempt) < 1 || samples.length !== 2 ||
        samples.some((sample) => typeof sample !== "string" || sample.length < 100 || sample.length > 1_400_000)) {
      return json({ ok: false, error: "Two bounded base64 audio samples are required" }, 400);
    }

    const { data: job, error: jobError } = await admin.schema("private")
      .from("copyright_media_scan_jobs")
      .select("id,video_id,stream_video_id,status,attempts")
      .eq("id", jobId).maybeSingle();
    if (jobError || !job || job.video_id !== videoId || job.stream_video_id !== streamId || job.status !== "scanning" || job.attempts !== attempt) {
      return json({ ok: false, error: "Claimed copyright scan job not found or media identity mismatch" }, 409);
    }

    const audioSamples: Uint8Array[] = [];
    for (const encoded of samples as string[]) {
      try {
        const binary = atob(encoded);
        if (binary.length < 16_000 || binary.length > 1_000_000) {
          return json({ ok: false, error: "Audio sample size is outside the allowed range" }, 413);
        }
        const bytes = new Uint8Array(binary.length);
        for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
        audioSamples.push(bytes);
      } catch {
        return json({ ok: false, error: "Audio sample encoding is invalid" }, 400);
      }
    }

    async function identifyAudio(sample: Uint8Array): Promise<{ kind: "match" | "no_match" | "unknown"; match?: Record<string, unknown>; providerCode?: number }> {
      const timestamp = Math.floor(Date.now() / 1000).toString();
      const dataType = "audio";
      const signatureVersion = "1";
      const stringToSign = ["POST", "/v1/identify", acrKey, dataType, signatureVersion, timestamp].join("\n");
      const signingKey = await crypto.subtle.importKey("raw", encoder.encode(acrSecret),
        { name: "HMAC", hash: "SHA-1" }, false, ["sign"]);
      const signatureBytes = new Uint8Array(await crypto.subtle.sign("HMAC", signingKey, encoder.encode(stringToSign)));
      const signature = btoa(String.fromCharCode(...signatureBytes));
      const form = new FormData();
      form.set("access_key", acrKey);
      form.set("data_type", dataType);
      form.set("signature_version", signatureVersion);
      form.set("signature", signature);
      form.set("sample_bytes", String(sample.byteLength));
      form.set("timestamp", timestamp);
      // Copy into a concrete ArrayBuffer so Deno 2 accepts it as a BlobPart.
      const sampleBuffer = new ArrayBuffer(sample.byteLength);
      new Uint8Array(sampleBuffer).set(sample);
      form.set("sample", new Blob([sampleBuffer], { type: "application/octet-stream" }), "sample.bin");
      const response = await fetch("https://" + acrHost + "/v1/identify", {
        method: "POST", body: form, signal: AbortSignal.timeout(12_000),
      });
      if (!response.ok) return { kind: "unknown", providerCode: response.status };
      const payload = await response.json();
      const code = Number(payload?.status?.code);
      if (code === 1001) return { kind: "no_match", providerCode: code };
      if (code !== 0) return { kind: "unknown", providerCode: code };
      const music = Array.isArray(payload?.metadata?.music) ? payload.metadata.music : [];
      if (!music.length) return { kind: "unknown", providerCode: code };
      const first = music[0] || {};
      const artists = Array.isArray(first.artists) ? first.artists.map((artist: Record<string, unknown>) =>
        typeof artist?.name === "string" ? artist.name : "").filter(Boolean).join(", ") : "";
      return { kind: "match", providerCode: code, match: {
        title: typeof first.title === "string" ? first.title.slice(0, 180) : "",
        artist: artists.slice(0, 180),
        isrc: typeof first.external_ids?.isrc === "string" ? first.external_ids.isrc.slice(0, 20) : "",
        score: null,
      }};
    }

    const eventId = "acrcloud-" + crypto.randomUUID();
    const completeInconclusive = async (reason: string, providerCode?: number) => {
      const completed = await admin.schema("private").rpc("complete_copyright_media_scan_job", {
        p_job_id: jobId, p_video_id: videoId, p_stream_video_id: streamId,
        p_provider_event_id: eventId, p_status: "inconclusive", p_attempt: attempt,
        p_result: { provider: "acrcloud", status: "inconclusive", samples_checked: audioSamples.length,
          ...(providerCode === undefined ? {} : { provider_code: providerCode }), reason },
      });
      if (completed.error) return json({ ok: false, retry: true, error: "Could not save inconclusive ACRCloud result" }, 503);
      return json({ ...(completed.data && typeof completed.data === "object" ? completed.data : { ok: true }),
        provider: "acrcloud", status: "inconclusive", video_private: false, note: reason });
    };
    let noMatchCount = 0;
    const matches: Record<string, unknown>[] = [];
    for (const sample of audioSamples) {
      try {
        const identified = await identifyAudio(sample);
        if (identified.kind === "match" && identified.match) matches.push(identified.match);
        else if (identified.kind === "no_match") noMatchCount++;
        else return await completeInconclusive(
          "ACRCloud could not return a conclusive identification result; leave publication unchanged and request rights review",
          identified.providerCode,
        );
      } catch {
        return await completeInconclusive("ACRCloud identification request failed; leave publication unchanged and request rights review");
      }
    }

    const status = matches.length ? "match_found" : noMatchCount === 2 ? "passed" : "inconclusive";
    const completed = await admin.schema("private").rpc("complete_copyright_media_scan_job", {
      p_job_id: jobId, p_video_id: videoId, p_stream_video_id: streamId,
      p_provider_event_id: eventId, p_status: status, p_attempt: attempt,
      p_result: { provider: "acrcloud", status, samples_checked: 2, matches },
    });
    if (completed.error) return json({ ok: false, retry: true, error: "Could not save ACRCloud identification result" }, 503);
    return json({
      ...(completed.data && typeof completed.data === "object" ? completed.data : { ok: true, status }),
      provider: "acrcloud", samples_checked: 2,
      note: status === "passed"
        ? "ACRCloud returned no reference match for both samples. This is not legal copyright clearance."
        : status === "match_found"
          ? "A reference recording was identified. The video is published with a copyright review badge; monetization is excluded pending rights review. A fingerprint match alone is not a legal claim."
          : "The result was inconclusive. The video remains published; publication state is unchanged and rights review is needed.",
    });
  }

  if (body.action !== "complete") return json({ ok: false, error: "Unknown worker action" }, 400);
  const jobId = typeof body.job_id === "string" ? body.job_id : "";
  const videoId = typeof body.video_id === "string" ? body.video_id : "";
  const streamId = typeof body.stream_video_id === "string" ? body.stream_video_id : "";
  const attempt = body.attempt;
  const eventId = typeof body.provider_event_id === "string" ? body.provider_event_id.slice(0, 180) : "";
  const status = typeof body.status === "string" ? body.status : "";
  if (!/^[0-9a-f-]{36}$/i.test(jobId) || !/^[0-9a-f-]{36}$/i.test(videoId) ||
      !/^[a-zA-Z0-9_-]{8,128}$/.test(streamId) || !Number.isInteger(attempt) || Number(attempt) < 1 || eventId.length < 3 ||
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

  const suppliedResult = body.result && typeof body.result === "object" && !Array.isArray(body.result)
    ? body.result as Record<string, unknown> : {};
  const resultProvider = typeof suppliedResult.provider === "string"
    ? suppliedResult.provider.slice(0, 40) : "acrcloud";
  const resultError = typeof suppliedResult.error === "string"
    ? suppliedResult.error.slice(0, 240) : undefined;
  const result = await admin.schema("private").rpc("complete_copyright_media_scan_job", {
    p_job_id: jobId,
    p_video_id: videoId,
    p_stream_video_id: streamId,
    p_provider_event_id: eventId,
    p_status: status,
    p_attempt: attempt,
    p_result: {
      provider: resultProvider,
      status,
      matches: safeMatches,
      ...(resultError ? { error: resultError } : {}),
    },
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
