import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const ALLOWED_ORIGINS = new Set([
  "https://new-star-rkdaifilms-8858.vercel.app",
  "https://new-star-delta.vercel.app",
  "https://new-star-nepal.netlify.app",
]);
const MAX_DURATION_SECONDS = 10 * 60;

function corsHeaders(origin: string | null): Record<string, string> {
  const headers: Record<string, string> = {
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type, tus-resumable, upload-length, upload-metadata, x-http-method-override",
    "Access-Control-Expose-Headers": "Location, stream-media-id, Tus-Resumable, Upload-Offset, Upload-Length",
    "Access-Control-Max-Age": "86400",
    "Vary": "Origin",
  };
  // Native Android clients do not send Origin. Browser clients must use an approved origin.
  if (origin && ALLOWED_ORIGINS.has(origin)) headers["Access-Control-Allow-Origin"] = origin;
  return headers;
}

function json(body: unknown, status: number, cors: Record<string, string>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...cors, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

function decodeMetadataValue(value: string): string {
  try {
    return atob(value);
  } catch {
    return "";
  }
}

Deno.serve(async (req: Request) => {
  const origin = req.headers.get("origin");
  const cors = corsHeaders(origin);

  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405, cors);
  if (origin && !ALLOWED_ORIGINS.has(origin)) return json({ error: "Origin not allowed" }, 403, cors);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const accountId = Deno.env.get("CLOUDFLARE_ACCOUNT_ID")?.trim();
  const cloudflareTokens = [
    Deno.env.get("CLOUDFLARE_STREAM_TOKEN"),
    Deno.env.get("CLOUDFLARE_API_TOKEN"),
  ].map((value) => (value || "").trim().replace(/^Bearer\s+/i, "").trim())
    .filter((value, index, all) => Boolean(value) && all.indexOf(value) === index);

  if (!supabaseUrl || !supabaseAnonKey || !accountId || cloudflareTokens.length === 0) {
    return json({ error: "Video upload service is not configured yet." }, 503, cors);
  }

  const authorization = req.headers.get("authorization");
  if (!authorization?.startsWith("Bearer ")) {
    return json({ error: "Login required." }, 401, cors);
  }

  const supabase = createClient(supabaseUrl, supabaseAnonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: authData, error: authError } = await supabase.auth.getUser();
  if (authError || !authData.user) return json({ error: "Valid login required." }, 401, cors);

  const tusVersion = req.headers.get("Tus-Resumable");
  const uploadLengthHeader = req.headers.get("Upload-Length");
  const uploadMetadata = req.headers.get("Upload-Metadata") || "";

  if (tusVersion !== "1.0.0") return json({ error: "Unsupported resumable upload protocol." }, 400, cors);
  if (!uploadLengthHeader || !/^\d+$/.test(uploadLengthHeader)) return json({ error: "Upload-Length is required." }, 400, cors);

  const uploadLength = Number(uploadLengthHeader);
  if (!Number.isSafeInteger(uploadLength) || uploadLength <= 0) {
    return json({ error: "Upload-Length must be a positive safe integer." }, 400, cors);
  }

  const metadata = new Map<string, string>();
  for (const part of uploadMetadata.split(",")) {
    const [key, value = ""] = part.trim().split(/\s+/, 2);
    if (key) metadata.set(key, value);
  }

  const durationEncoded = metadata.get("maxDurationSeconds");
  const durationSeconds = durationEncoded ? Number(decodeMetadataValue(durationEncoded)) : NaN;
  if (!Number.isInteger(durationSeconds) || durationSeconds < 1 || durationSeconds > MAX_DURATION_SECONDS) {
    return json({ error: "Video duration must be between 1 second and 10 minutes." }, 400, cors);
  }

  const expiry = new Date(Date.now() + 60 * 60 * 1000).toISOString();
  metadata.set("expiry", btoa(expiry));
  metadata.set("requiresignedurls", "");
  const safeMetadata = [...metadata.entries()]
    .map(([key, value]) => value ? key + " " + value : key)
    .join(",");

  const endpoint = `https://api.cloudflare.com/client/v4/accounts/${accountId}/stream?direct_user=true`;
  let upstream: Response | null = null;
  let networkFailure = false;
  for (const token of cloudflareTokens) {
    try {
      upstream = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${token}`,
          "Tus-Resumable": "1.0.0",
          "Upload-Length": String(uploadLength),
          "Upload-Metadata": safeMetadata,
          "Upload-Creator": authData.user.id.slice(0, 64),
        },
      });
      if (upstream.ok || ![401, 403].includes(upstream.status)) break;
      // A 401/403 can mean the dedicated Stream token is under-scoped.
      // Retry once with CLOUDFLARE_API_TOKEN when it is a different secret.
    } catch {
      networkFailure = true;
    }
  }
  if (!upstream) {
    return json({ error: networkFailure ? "Cloudflare could not be reached. Please retry." : "Cloudflare upload service is unavailable." }, 502, cors);
  }

  if (!upstream.ok) {
    const detail = await upstream.text();
    console.error("Cloudflare TUS initialization failed:", upstream.status, detail.slice(0, 1000));
    let providerMessages = "";
    try {
      const payload = JSON.parse(detail);
      providerMessages = [
        ...(Array.isArray(payload?.errors) ? payload.errors.map((item: any) => String(item?.message || "")) : []),
        ...(Array.isArray(payload?.messages) ? payload.messages.map((item: any) => String(item?.message || "")) : []),
      ].join(" ").toLowerCase();
    } catch {
      providerMessages = detail.toLowerCase();
    }
    if (upstream.status === 403 || providerMessages.includes("stream not enabled")) {
      return json({
        error: "Cloudflare Stream is not enabled for this account, or neither configured Cloudflare token has Account > Stream > Edit permission. Enable Stream and use an account-scoped token with Stream Edit.",
        providerStatus: upstream.status,
        code: "CLOUDFLARE_STREAM_NOT_ENABLED_OR_PERMISSION_MISSING",
      }, 503, cors);
    }
    if (upstream.status === 401) {
      return json({
        error: "Cloudflare rejected the configured account token. Check that it is valid, not expired, and scoped to the same account as CLOUDFLARE_ACCOUNT_ID with Stream Edit permission.",
        providerStatus: upstream.status,
        code: "CLOUDFLARE_STREAM_TOKEN_INVALID",
      }, 503, cors);
    }
    return json({ error: "Cloudflare could not create the upload session.", providerStatus: upstream.status }, 502, cors);
  }

  const location = upstream.headers.get("Location");
  const streamMediaId = upstream.headers.get("stream-media-id");
  if (!location || !streamMediaId) {
    return json({ error: "Cloudflare returned an incomplete upload session." }, 502, cors);
  }

  return new Response(null, {
    status: upstream.status,
    headers: {
      ...cors,
      "Location": location,
      "stream-media-id": streamMediaId,
      "Tus-Resumable": "1.0.0",
      "Cache-Control": "no-store",
    },
  });
});
