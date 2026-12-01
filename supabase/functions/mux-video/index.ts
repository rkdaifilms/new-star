import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

function decodeMuxPkcs8(value: string): Uint8Array {
  const input = value.trim();
  let pem = input;
  if (!input.includes("-----BEGIN")) {
    let decodedText = "";
    try { decodedText = atob(input.replace(/\s+/g, "")); } catch { /* raw DER may be supplied */ }
    if (decodedText.includes("-----BEGIN")) {
      pem = decodedText;
    } else {
      const binary = decodedText || atob(input.replace(/\s+/g, ""));
      return Uint8Array.from(binary, (c) => c.charCodeAt(0));
    }
  }
  const match = pem.match(/-----BEGIN PRIVATE KEY-----([\s\S]+?)-----END PRIVATE KEY-----/);
  if (!match) throw new Error("Expected an unencrypted PKCS8 PRIVATE KEY.");
  const binary = atob(match[1].replace(/\s+/g, ""));
  return Uint8Array.from(binary, (c) => c.charCodeAt(0));
}

const ALLOWED_ORIGINS = new Set([
  "https://new-star-delta.vercel.app",
  "https://new-star-rkdaifilms-8858.vercel.app",
  "https://new-star-nepal.netlify.app",
]);
const MAX_VIDEO_SECONDS = 10 * 60;

function cors(req: Request) {
  const origin = req.headers.get("origin") || "";
  return {
    ...(ALLOWED_ORIGINS.has(origin) ? { "Access-Control-Allow-Origin": origin } : {}),
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Max-Age": "86400",
    "Vary": "Origin",
    "Cache-Control": "no-store",
  };
}
function json(body: unknown, status: number, headers: Record<string, string>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...headers, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}
async function validateMuxSigningConfig(): Promise<{ configured: boolean; valid: boolean }> {
  const keyId = Deno.env.get("MUX_SIGNING_KEY_ID")?.trim() || "";
  const encoded = Deno.env.get("MUX_SIGNING_PRIVATE_KEY")?.trim() || "";
  if (!keyId || !encoded) return { configured: false, valid: false };
  try {
    const der = decodeMuxPkcs8(encoded);
    await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
    return { configured: true, valid: true };
  } catch { return { configured: true, valid: false }; }
}


function muxAuthHeader() {
  const id = Deno.env.get("MUX_TOKEN_ID")?.trim();
  const secret = Deno.env.get("MUX_TOKEN_SECRET")?.trim();
  if (!id || !secret) throw new Error("Mux credentials are not configured in Supabase.");
  return "Basic " + btoa(id + ":" + secret);
}

function belongsToUser(value: unknown, userId: string): boolean {
  if (typeof value !== "string" || !value) return false;
  try {
    const metadata = JSON.parse(value);
    return metadata?.user_id === userId;
  } catch {
    return false;
  }
}
function assertMuxOwner(metadata: unknown, userId: string) {
  if (!belongsToUser(metadata, userId)) {
    const error = new Error("This Mux resource does not belong to the signed-in user.");
    (error as any).status = 403;
    throw error;
  }
}

async function muxRequest(path: string, method = "GET", body?: unknown) {
  const response = await fetch("https://api.mux.com" + path, {
    method,
    headers: {
      "Authorization": muxAuthHeader(),
      ...(body ? { "Content-Type": "application/json" } : {}),
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  });
  const raw = await response.text();
  let payload: any = {};
  try { payload = raw ? JSON.parse(raw) : {}; } catch { payload = {}; }
  if (!response.ok) {
    const message = String(payload?.error?.messages?.[0] || payload?.error?.message || payload?.message || "Mux API request failed");
    const error = new Error(message);
    (error as any).status = response.status;
    throw error;
  }
  return payload?.data ?? payload;
}

Deno.serve(async (req: Request) => {
  const headers = cors(req);
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers });
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405, headers);
  const origin = req.headers.get("origin");
  if (origin && !ALLOWED_ORIGINS.has(origin)) return json({ error: "Origin not allowed" }, 403, headers);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !anonKey) return json({ error: "Supabase server configuration incomplete." }, 503, headers);
  const authorization = req.headers.get("authorization") || "";
  if (!authorization.startsWith("Bearer ")) return json({ error: "Login required." }, 401, headers);
  const userClient = createClient(supabaseUrl, anonKey, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: authorization } },
  });
  const { data: auth, error: authError } = await userClient.auth.getUser();
  if (authError || !auth.user) return json({ error: "Valid login required." }, 401, headers);

  let body: any;
  try { body = await req.json(); } catch { return json({ error: "Invalid JSON." }, 400, headers); }
  const action = String(body?.action || "");
  try {
    if (action === "health") {
      const tokenIdConfigured = Boolean(Deno.env.get("MUX_TOKEN_ID")?.trim());
      const tokenSecretConfigured = Boolean(Deno.env.get("MUX_TOKEN_SECRET")?.trim());
      const signing = await validateMuxSigningConfig();
      const apiCredentialsConfigured = tokenIdConfigured && tokenSecretConfigured;
      if (!apiCredentialsConfigured) {
        return json({
          ok: false,
          provider: "mux",
          api: "not_configured",
          api_credentials_configured: false,
          token_id_configured: tokenIdConfigured,
          token_secret_configured: tokenSecretConfigured,
          required_secrets: [
            ...(!tokenIdConfigured ? ["MUX_TOKEN_ID"] : []),
            ...(!tokenSecretConfigured ? ["MUX_TOKEN_SECRET"] : []),
            ...(!signing.configured ? ["MUX_SIGNING_KEY_ID", "MUX_SIGNING_PRIVATE_KEY"] : []),
            ...(signing.configured && !signing.valid ? ["MUX_SIGNING_PRIVATE_KEY (valid unencrypted PKCS8 format)"] : []),
          ],
          user_id: auth.user.id,
          signing_key_configured: signing.configured,
          signing_key_valid: signing.valid,
        }, 200, headers);
      }
      // A read-only assets request does not prove that this token can create
      // Direct Uploads. Create a test-only upload (no media bytes are sent),
      // then cancel it immediately so diagnostics verifies the real write path
      // without creating a billable video asset.
      const diagnosticUpload = await muxRequest("/video/v1/uploads", "POST", {
        test: true,
        timeout: 3600,
        new_asset_settings: {
          playback_policies: ["signed"],
          video_quality: "basic",
          passthrough: JSON.stringify({ user_id: auth.user.id, diagnostics: true }),
        },
      });
      if (!diagnosticUpload?.id) {
        throw new Error("Mux accepted the diagnostic request without returning an upload ID.");
      }
      let diagnosticCancelled = false;
      try {
        const cancelled = await muxRequest(
          "/video/v1/uploads/" + encodeURIComponent(diagnosticUpload.id) + "/cancel",
          "PUT",
        );
        diagnosticCancelled = cancelled?.status === "cancelled";
      } catch (cancelError) {
        console.error("Mux diagnostic upload cleanup failed:", cancelError);
      }
      const playbackReady = signing.configured && signing.valid;
      const diagnosticsReady = diagnosticCancelled && playbackReady;
      return json({
        ok: diagnosticsReady,
        provider: "mux",
        api: "reachable",
        direct_upload_permission: true,
        playback_ready: playbackReady,
        diagnostic_upload_cancelled: diagnosticCancelled,
        ...(!diagnosticCancelled ? { error: "Mux Direct Upload permission works, but the temporary diagnostic upload could not be confirmed cancelled. Retry diagnostics before uploading." } : {}),
        ...(!playbackReady ? { error: "Mux signed playback keys are missing or invalid. Configure MUX_SIGNING_KEY_ID and a valid unencrypted PKCS8 MUX_SIGNING_PRIVATE_KEY before uploading." } : {}),
        diagnostic_upload_status: diagnosticUpload.status || "waiting",
        api_credentials_configured: true,
        token_id_configured: true,
        token_secret_configured: true,
        user_id: auth.user.id,
        signing_key_configured: signing.configured,
        signing_key_valid: signing.valid,
      }, 200, headers);
    }

    if (action === "create-upload") {
      const size = Number(body?.size_bytes);
      const duration = Number(body?.duration_seconds);
      if (!Number.isSafeInteger(size) || size < 1) {
        return json({ error: "Video file size could not be verified." }, 400, headers);
      }
      if (!Number.isInteger(duration) || duration < 1 || duration > MAX_VIDEO_SECONDS) {
        return json({ error: "Video duration must be between 1 second and 10 minutes." }, 400, headers);
      }
      const upload = await muxRequest("/video/v1/uploads", "POST", {
        timeout: 604800,
        new_asset_settings: {
          playback_policies: ["signed"],
          video_quality: "basic",
          max_resolution_tier: "1080p",
          passthrough: JSON.stringify({ user_id: auth.user.id, client_upload_id: String(body?.client_upload_id || "").slice(0, 120) }),
        },
      });
      if (!upload?.id || !upload?.url) return json({ error: "Mux did not return a valid upload URL." }, 502, headers);
      return json({
        ok: true,
        provider: "mux",
        upload_id: upload.id,
        upload_url: upload.url,
        status: upload.status || "waiting",
        timeout: upload.timeout || 604800,
      }, 200, headers);
    }

    if (action === "cancel-upload") {
      const id = String(body?.upload_id || "").trim();
      if (!/^[A-Za-z0-9_-]{8,128}$/.test(id)) return json({ error: "Invalid Mux upload ID." }, 400, headers);
      const upload = await muxRequest("/video/v1/uploads/" + encodeURIComponent(id));
      assertMuxOwner(upload?.new_asset_settings?.passthrough || upload?.passthrough, auth.user.id);
      if (upload.status === "waiting") {
        const cancelled = await muxRequest("/video/v1/uploads/" + encodeURIComponent(id) + "/cancel", "PUT");
        return json({ ok: true, cancelled: cancelled?.status === "cancelled", status: cancelled?.status || "unknown" }, 200, headers);
      }
      return json({ ok: true, cancelled: false, status: upload.status || "unknown" }, 200, headers);
    }

    if (action === "delete-asset") {
      const id = String(body?.asset_id || "").trim();
      if (!/^[A-Za-z0-9_-]{8,128}$/.test(id)) return json({ error: "Invalid Mux asset ID." }, 400, headers);
      const asset = await muxRequest("/video/v1/assets/" + encodeURIComponent(id));
      assertMuxOwner(asset?.passthrough, auth.user.id);
      await muxRequest("/video/v1/assets/" + encodeURIComponent(id), "DELETE");
      return json({ ok: true, deleted: true, asset_id: id }, 200, headers);
    }

    if (action === "upload-status") {
      const id = String(body?.upload_id || "").trim();
      if (!/^[A-Za-z0-9_-]{8,128}$/.test(id)) return json({ error: "Invalid Mux upload ID." }, 400, headers);
      const upload = await muxRequest("/video/v1/uploads/" + encodeURIComponent(id));
      assertMuxOwner(upload?.new_asset_settings?.passthrough || upload?.passthrough, auth.user.id);
      return json({
        ok: true, provider: "mux", upload_id: upload.id, status: upload.status,
        asset_id: upload.asset_id || null, error: upload.error || null,
      }, 200, headers);
    }

    if (action === "asset-status") {
      const id = String(body?.asset_id || "").trim();
      if (!/^[A-Za-z0-9_-]{8,128}$/.test(id)) return json({ error: "Invalid Mux asset ID." }, 400, headers);
      const asset = await muxRequest("/video/v1/assets/" + encodeURIComponent(id));
      assertMuxOwner(asset?.passthrough, auth.user.id);
      const playback = Array.isArray(asset.playback_ids) ? asset.playback_ids : [];
      return json({
        ok: true, provider: "mux", asset_id: asset.id, status: asset.status,
        duration: asset.duration || null, aspect_ratio: asset.aspect_ratio || null,
        max_stored_resolution: asset.max_stored_resolution || null,
        playback_ids: playback.map((item: any) => ({ id: item.id, policy: item.policy })),
        errors: asset.errors || null,
      }, 200, headers);
    }

    if (action === "create-live") {
      const title = String(body?.title || "New Star Live").trim().slice(0, 100) || "New Star Live";
      const stream = await muxRequest("/video/v1/live-streams", "POST", {
        playback_policies: ["signed"],
        new_asset_settings: {
          playback_policies: ["signed"],
          video_quality: "basic",
          max_resolution_tier: "1080p",
        },
        latency_mode: "low",
        reconnect_window: 60,
        passthrough: JSON.stringify({ user_id: auth.user.id, title }),
      });
      if (!stream?.id || !stream?.stream_key || !stream?.playback_ids?.[0]?.id) {
        return json({ error: "Mux did not return complete live stream credentials." }, 502, headers);
      }
      return json({
        ok: true, provider: "mux", live_stream_id: stream.id,
        stream_key: stream.stream_key,
        rtmp_url: "rtmps://global-live.mux.com:443/app",
        playback_id: stream.playback_ids[0].id,
        playback_policy: stream.playback_ids[0].policy,
        status: stream.status || "idle",
      }, 200, headers);
    }

    if (action === "live-status") {
      const id = String(body?.live_stream_id || "").trim();
      if (!/^[A-Za-z0-9_-]{8,128}$/.test(id)) return json({ error: "Invalid Mux live stream ID." }, 400, headers);
      const stream = await muxRequest("/video/v1/live-streams/" + encodeURIComponent(id));
      assertMuxOwner(stream?.passthrough, auth.user.id);
      return json({
        ok: true, provider: "mux", live_stream_id: stream.id, status: stream.status,
        playback_ids: stream.playback_ids || [], active_asset_id: stream.active_asset_id || null,
      }, 200, headers);
    }

    return json({ error: "Unsupported Mux action." }, 400, headers);
  } catch (error) {
    const status = Number((error as any)?.status || 502);
    const safeStatus = status >= 400 && status < 600 ? status : 502;
    const message = error instanceof Error ? error.message : "Mux API request failed";
    console.error("Mux provider request failed:", safeStatus, message);
    return json({
      error: safeStatus === 401 || safeStatus === 403
        ? "Mux rejected the configured credentials. Check that this token has Mux Video Read and Write permissions and belongs to the correct environment."
        : message.slice(0, 300),
      provider_status: safeStatus,
    }, safeStatus === 401 || safeStatus === 403 ? 502 : safeStatus, headers);
  }
});