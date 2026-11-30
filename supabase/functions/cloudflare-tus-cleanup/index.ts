import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const ALLOWED_ORIGINS = new Set([
  "https://new-star-rkdaifilms-8858.vercel.app",
  "https://new-star-delta.vercel.app",
  "https://new-star-nepal.netlify.app",
]);

function corsHeaders(origin: string | null): Record<string, string> {
  return {
    "Access-Control-Allow-Origin": origin && ALLOWED_ORIGINS.has(origin)
      ? origin
      : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
    "Access-Control-Max-Age": "86400",
    "Vary": "Origin",
  };
}

function json(body: unknown, status: number, cors: Record<string, string>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...cors, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

Deno.serve(async (req: Request) => {
  const origin = req.headers.get("origin");
  const cors = corsHeaders(origin);
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405, cors);
  // Native Android requests may not send an Origin header. They are still\n  // required to pass the Supabase Bearer-token check below. Browser requests\n  // with an Origin must match the explicit allowlist.\n  if (origin && !ALLOWED_ORIGINS.has(origin)) return json({ error: "Origin not allowed" }, 403, cors);

  const authorization = req.headers.get("authorization");
  if (!authorization?.startsWith("Bearer ")) return json({ error: "Login required." }, 401, cors);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const accountId = Deno.env.get("CLOUDFLARE_ACCOUNT_ID");
  const streamToken = Deno.env.get("CLOUDFLARE_STREAM_TOKEN");
  if (!supabaseUrl || !anonKey || !serviceRoleKey || !accountId || !streamToken) {
    return json({ error: "Verified upload cleanup is not configured." }, 503, cors);
  }

  const authClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: authData, error: authError } = await authClient.auth.getUser();
  if (authError || !authData.user) return json({ error: "Valid login required." }, 401, cors);

  let body: { stream_media_id?: unknown };
  try {
    body = await req.json();
  } catch {
    return json({ error: "Invalid JSON body." }, 400, cors);
  }
  const mediaId = typeof body.stream_media_id === "string" ? body.stream_media_id : "";
  if (!/^[0-9a-fA-F]{32}$/.test(mediaId)) return json({ error: "Invalid Stream media ID." }, 400, cors);

  // Fail closed if any app video row already references this Cloudflare asset.
  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: existingRows, error: lookupError } = await admin
    .from("videos")
    .select("id")
    .eq("provider_video_id", mediaId)
    .limit(1);
  if (lookupError) {
    console.error("Cloudflare cleanup ownership lookup failed:", lookupError.message);
    return json({ error: "Could not verify whether this media is already registered." }, 503, cors);
  }
  if (existingRows && existingRows.length > 0) {
    return json({ error: "Registered videos are never removed by upload cleanup.", deleted: false }, 409, cors);
  }

  const base = `https://api.cloudflare.com/client/v4/accounts/${accountId}/stream/${mediaId}`;
  let detailsResponse: Response;
  try {
    detailsResponse = await fetch(base, {
      headers: { Authorization: `Bearer ${streamToken}` },
    });
  } catch {
    return json({ error: "Could not verify the Cloudflare upload owner." }, 502, cors);
  }
  if (detailsResponse.status === 404) {
    return json({ ok: true, deleted: true, already_absent: true }, 200, cors);
  }
  if (!detailsResponse.ok) {
    console.error("Cloudflare media ownership check failed:", detailsResponse.status);
    return json({ error: "Cloudflare media ownership could not be verified." }, 502, cors);
  }
  const details = await detailsResponse.json();
  const media = details?.result;
  if (!details?.success || !media || media.uid !== mediaId ||
      media.creator !== authData.user.id.slice(0, 64)) {
    return json({ error: "Cloudflare creator ownership did not match; nothing was deleted.", deleted: false }, 403, cors);
  }

  let deleteResponse: Response;
  try {
    deleteResponse = await fetch(base, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${streamToken}` },
    });
  } catch {
    return json({ error: "Cloudflare cleanup request failed; the upload draft was retained." }, 502, cors);
  }
  if (!deleteResponse.ok) {
    const detail = await deleteResponse.text();
    console.error("Cloudflare orphan cleanup failed:", deleteResponse.status, detail.slice(0, 500));
    return json({ error: "Cloudflare did not confirm cleanup; the upload draft was retained." }, 502, cors);
  }
  return json({ ok: true, deleted: true }, 200, cors);
});
