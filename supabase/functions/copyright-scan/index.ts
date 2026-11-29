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
    (() => {
      try {
        const u = new URL(origin);
        return u.protocol === "https:" && u.hostname.startsWith("new-star-") &&
          u.hostname.endsWith(".vercel.app") && u.hostname.includes("rkdaifilms-8858");
      } catch { return false; }
    })();
  return {
    "Access-Control-Allow-Origin": origin && allowed ? origin : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Cache-Control": "no-store",
    "Vary": "Origin",
  };
}

const reply = (body: unknown, status: number, headers: Record<string, string>) =>
  new Response(JSON.stringify(body), { status, headers });

function base64Bytes(value: string): Uint8Array | null {
  if (!/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(value)) return null;
  try {
    const binary = atob(value);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
    return bytes;
  } catch { return null; }
}

Deno.serve(async (req: Request) => {
  const headers = cors(req);
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return reply({ ok: false, error: "POST required" }, 405, headers);
  const origin = req.headers.get("Origin") || "";
  if (origin && headers["Access-Control-Allow-Origin"] !== origin) {
    return reply({ ok: false, error: "Origin not allowed" }, 403, headers);
  }

  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return reply({ ok: false, error: "Copyright scan service is not configured" }, 503, headers);

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return reply({ ok: false, error: "Sign in required" }, 401, headers);
  const userClient = createClient(url, anon, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) return reply({ ok: false, error: "Valid signed-in session required" }, 401, headers);

  const declaredLength = Number(req.headers.get("content-length") || 0);
  if (declaredLength > 7_200_000) return reply({ ok: false, error: "Audio sample request is too large" }, 413, headers);

  let payload: Record<string, unknown>;
  try { payload = await req.json(); } catch { return reply({ ok: false, error: "Invalid JSON" }, 400, headers); }
  if (payload.rights_attested !== true) {
    return reply({ ok: false, error: "Creator rights declaration is required before copyright scanning" }, 403, headers);
  }

  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });
  const licensedTrackId = typeof payload.licensed_music_track_id === "string"
    ? payload.licensed_music_track_id.trim() : "";
  if (licensedTrackId && !/^[0-9a-fA-F-]{36}$/.test(licensedTrackId)) {
    return reply({ ok: false, error: "Licensed music track ID is invalid" }, 400, headers);
  }
  let licensedTrackTitle = "";
  if (licensedTrackId) {
    const { data: licensedTrack, error: licensedTrackError } = await admin
      .from("licensed_music_tracks")
      .select("id,title,is_active,license_status,copyright_quarantined,catalog_distribution_allowed,video_synchronization_allowed,license_expires_at")
      .eq("id", licensedTrackId)
      .eq("is_active", true)
      .eq("license_status", "approved")
      .eq("copyright_quarantined", false)
      .eq("catalog_distribution_allowed", true)
      .eq("video_synchronization_allowed", true)
      .maybeSingle();
    const licenseExpiry = licensedTrack?.license_expires_at
      ? Date.parse(String(licensedTrack.license_expires_at)) : null;
    if (licensedTrackError || !licensedTrack || (licenseExpiry !== null && (!Number.isFinite(licenseExpiry) || licenseExpiry <= Date.now()))) {
      return reply({ ok: false, error: "Selected catalog music is not currently approved for video synchronization" }, 403, headers);
    }
    licensedTrackTitle = String(licensedTrack.title || "");
  }
  const { data: rateAllowed, error: rateError } = await admin.rpc("consume_ai_gateway_rate_limit", {
    p_user_id: user.id,
    p_limit: 20,
  });
  if (rateError || rateAllowed !== true) {
    return reply({ ok: false, error: rateError ? "Copyright scan rate limit is unavailable" : "Copyright scan limit reached" }, rateError ? 503 : 429, headers);
  }
  const recordScan = async (
    scanStatus: string, publishAllowed: boolean, holdUpload: boolean,
    matched: boolean, matches: Record<string, unknown>[] = []
  ) => {
    const { data, error } = await admin.from("music_copyright_scan_sessions").insert({
      user_id: user.id, provider: "acrcloud", scan_status: scanStatus,
      publish_allowed: publishAllowed, hold_upload: holdUpload,
      matched, matches,
    }).select("id").single();
    if (error || !data?.id) throw new Error("Copyright scan session could not be recorded");
    return String(data.id);
  };

  if (payload.no_audio_track === true) {
    const licensedCatalogAudio = Boolean(licensedTrackId && licensedTrackTitle);
    const scanSessionId = await recordScan(
      "no_audio_track", licensedCatalogAudio, !licensedCatalogAudio, false
    );
    return reply({ ok: true, configured: true, scan_status: "no_audio_track",
      scan_session_id: scanSessionId, recognized: null, hold_upload: !licensedCatalogAudio,
      publish_allowed: licensedCatalogAudio, requires_rights_review: !licensedCatalogAudio,
      licensed_catalog_track_verified: licensedCatalogAudio,
      rights_attestation_required: true,
      note: licensedCatalogAudio
        ? "The source video has no audio track. The selected New Star catalog music is currently approved for video synchronization."
        : "No audio track could be verified. Publishing is held unless an approved New Star catalog track supplies the final audio." }, 200, headers);
  }

  const encoded = typeof payload.sample_base64 === "string" ? payload.sample_base64 : "";
  if (!encoded || encoded.length > 7_000_000) return reply({ ok: false, error: "Audio sample is missing or too large" }, 400, headers);

  const sample = base64Bytes(encoded);
  if (!sample || sample.byteLength < 1024 || sample.byteLength > 5 * 1024 * 1024) {
    return reply({ ok: false, error: "Audio sample must be valid base64 between 1 KB and 5 MB" }, 400, headers);
  }
  const mime = typeof payload.sample_mime === "string" ? payload.sample_mime.toLowerCase().split(";")[0].trim() : "";
  const allowedMime = new Set(["audio/mpeg", "audio/mp3", "audio/mp4", "audio/aac", "audio/wav", "audio/x-wav", "audio/ogg", "audio/webm", "audio/flac", "application/octet-stream"]);
  if (!allowedMime.has(mime)) return reply({ ok: false, error: "Unsupported audio sample type" }, 415, headers);

  const host = Deno.env.get("ACR_CLOUD_HOST");
  const accessKey = Deno.env.get("ACR_CLOUD_ACCESS_KEY");
  const accessSecret = Deno.env.get("ACR_CLOUD_ACCESS_SECRET");
  if (!host || !accessKey || !accessSecret) {
    const scanSessionId = await recordScan("unavailable", false, true, false);
    return reply({ ok: true, configured: false, scan_status: "unavailable", scan_session_id: scanSessionId,
      recognized: null, hold_upload: true, publish_allowed: false, requires_rights_review: true,
      note: "Copyright scanning is unavailable. Keep this upload unpublished until a rights check can run." }, 200, headers);
  }

  const cleanHost = host.replace(/^https?:\/\//i, "").replace(/\/$/, "");
  if (!/^[a-z0-9.-]+$/i.test(cleanHost)) {
    const scanSessionId = await recordScan("provider_error", false, true, false);
    return reply({ ok: true, scan_status: "provider_error", scan_session_id: scanSessionId,
      hold_upload: true, publish_allowed: false, requires_rights_review: true,
      note: "Fingerprint provider configuration is invalid. Publishing remains blocked." }, 200, headers);
  }

  try {
    const timestamp = Math.floor(Date.now() / 1000).toString();
    const stringToSign = ["POST", "/v1/identify", accessKey, "audio", "1", timestamp].join("\n");
    const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(accessSecret),
      { name: "HMAC", hash: "SHA-1" }, false, ["sign"]);
    const signatureBytes = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(stringToSign)));
    let binary = "";
    for (let i = 0; i < signatureBytes.length; i++) binary += String.fromCharCode(signatureBytes[i]);

    const form = new FormData();
    const sampleBuffer = new Uint8Array(sample.byteLength);
    sampleBuffer.set(sample);
    form.append("sample", new Blob([sampleBuffer.buffer as ArrayBuffer], { type: mime }), "new-star-audio-sample");
    form.append("sample_bytes", String(sample.byteLength));
    form.append("access_key", accessKey);
    form.append("data_type", "audio");
    form.append("signature_version", "1");
    form.append("timestamp", timestamp);
    form.append("signature", btoa(binary));

    const response = await fetch(`https://${cleanHost}/v1/identify`, {
      method: "POST", body: form, signal: AbortSignal.timeout(20000),
    });
    const result = await response.json().catch(() => null);
    if (!response.ok) {
      const scanSessionId = await recordScan("provider_error", false, true, false);
      return reply({ ok: true, scan_status: "provider_error", scan_session_id: scanSessionId,
        hold_upload: true, publish_allowed: false, requires_rights_review: true,
        note: "Fingerprint provider request failed. Publishing remains blocked." }, 200, headers);
    }

    const statusCode = Number(result?.status?.code);
    if (statusCode === 0) {
      const music = Array.isArray(result?.metadata?.music) ? result.metadata.music : [];
      const matches = music.slice(0, 5).map((item: Record<string, unknown>) => {
        const album = item.album && typeof item.album === "object"
          ? item.album as Record<string, unknown> : {};
        const externalIds = item.external_ids && typeof item.external_ids === "object"
          ? item.external_ids as Record<string, unknown> : {};
        const artists = Array.isArray(item.artists) ? item.artists : [];
        return {
          title: String(item.title || ""),
          artist: artists.map((artist) => {
            if (!artist || typeof artist !== "object") return "";
            return String((artist as Record<string, unknown>).name || "");
          }).filter(Boolean).join(", "),
          album: String(album.name || ""),
          isrc: String(externalIds.isrc || ""),
          score: Number(item.score || 0),
        };
      });
      const recognized = matches.length > 0;
      const scanStatus = recognized ? "match_found" : "no_match";
      const publishAllowed = !recognized;
      const scanSessionId = await recordScan(scanStatus, publishAllowed, recognized, recognized, matches);
      return reply({ ok: true, configured: true, scan_status: scanStatus, scan_session_id: scanSessionId,
        recognized, matched: recognized, matches,
        hold_upload: recognized, publish_allowed: publishAllowed, requires_rights_review: recognized,
        rights_attestation_required: true,
        note: recognized
          ? "A reference recording was identified. Publishing is held for rights review; a fingerprint match alone is not a legal claim."
          : "No reference match was returned. This is not copyright clearance; publishing may proceed only with the creator's rights declaration." }, 200, headers);
    }
    if (statusCode === 1001 || statusCode === 1000) {
      const scanSessionId = await recordScan("no_match", true, false, false);
      return reply({ ok: true, configured: true, scan_status: "no_match", scan_session_id: scanSessionId,
        recognized: false, matched: false, hold_upload: false, publish_allowed: true, requires_rights_review: false,
        rights_attestation_required: true,
        note: "No reference audio match was returned. This does not prove the audio is copyright-free; creator rights declaration remains required." }, 200, headers);
    }
    const scanSessionId = await recordScan("inconclusive", false, true, false);
    return reply({ ok: true, configured: true, scan_status: "inconclusive", scan_session_id: scanSessionId,
      recognized: null, hold_upload: true, publish_allowed: false, requires_rights_review: true,
      note: "Fingerprint provider returned an inconclusive result. Publishing remains blocked." }, 200, headers);
  } catch {
    try {
      const scanSessionId = await recordScan("scan_error", false, true, false);
      return reply({ ok: true, scan_status: "scan_error", scan_session_id: scanSessionId,
        hold_upload: true, publish_allowed: false, requires_rights_review: true,
        note: "Copyright scan could not complete. Publishing remains blocked." }, 200, headers);
    } catch {
      return reply({ ok: false, scan_status: "scan_error", hold_upload: true,
        publish_allowed: false, requires_rights_review: true, error: "Copyright scan could not complete or be audited" }, 503, headers);
    }
  }
});