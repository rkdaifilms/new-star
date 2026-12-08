import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const APPWRITE_ENDPOINT = "https://sgp.cloud.appwrite.io/v1";
const APPWRITE_PROJECT_ID = "6b161cb9001f0ea319ad";
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function reply(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

function getPublishableKey(): string {
  const direct = Deno.env.get("SUPABASE_ANON_KEY") || Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (direct) return direct;
  const keys = Deno.env.get("SUPABASE_PUBLISHABLE_KEYS");
  if (keys) {
    try {
      const parsed = JSON.parse(keys);
      const value = parsed.publishable || parsed.default;
      if (typeof value === "string") return value;
    } catch {
      // Do not log environment values.
    }
  }
  throw new Error("Supabase publishable key is not configured for this function.");
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return reply(405, { error: "method_not_allowed" });

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) {
    return reply(401, { error: "missing_user_session" });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const appwriteKey = Deno.env.get("APPWRITE_API_KEY");
  if (!supabaseUrl || !appwriteKey) {
    return reply(503, { error: "bridge_not_configured", required_secret: "APPWRITE_API_KEY" });
  }

  try {
    // Verify the supplied bearer token against Supabase Auth; never trust a client-supplied user ID.
    const authResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: {
        Authorization: authorization,
        apikey: getPublishableKey(),
        Accept: "application/json",
      },
    });
    if (!authResponse.ok) return reply(401, { error: "invalid_supabase_session" });
    const authUser = await authResponse.json();
    const userId = String(authUser.id || "");
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(userId)) {
      return reply(401, { error: "invalid_user_identity" });
    }

    const headers = {
      "X-Appwrite-Project": APPWRITE_PROJECT_ID,
      "X-Appwrite-Key": appwriteKey,
      "Content-Type": "application/json",
      Accept: "application/json",
    };
    const userUrl = `${APPWRITE_ENDPOINT}/users/${encodeURIComponent(userId)}`;
    const lookup = await fetch(userUrl, { headers });
    if (lookup.status === 404) {
      const metadata = authUser.user_metadata && typeof authUser.user_metadata === "object"
        ? authUser.user_metadata : {};
      const createBody: Record<string, string> = { userId };
      if (typeof authUser.email === "string" && authUser.email.length <= 254) {
        createBody.email = authUser.email;
      }
      const displayName = typeof metadata.full_name === "string" ? metadata.full_name
        : typeof metadata.name === "string" ? metadata.name : "";
      if (displayName.trim()) createBody.name = displayName.trim().slice(0, 128);

      const created = await fetch(`${APPWRITE_ENDPOINT}/users`, {
        method: "POST",
        headers,
        body: JSON.stringify(createBody),
      });
      if (!created.ok && created.status !== 409) {
        return reply(502, { error: "appwrite_user_creation_failed", upstream_status: created.status });
      }
    } else if (!lookup.ok) {
      return reply(502, { error: "appwrite_user_lookup_failed", upstream_status: lookup.status });
    }

    // Create a one-time custom token. The app exchanges it immediately for an Appwrite session.
    const tokenResponse = await fetch(`${userUrl}/tokens`, {
      method: "POST",
      headers,
      body: JSON.stringify({ length: 32, expire: 300 }),
    });
    if (!tokenResponse.ok) {
      return reply(502, { error: "appwrite_token_creation_failed", upstream_status: tokenResponse.status });
    }
    const token = await tokenResponse.json();
    if (token.userId !== userId || typeof token.secret !== "string" || typeof token.$id !== "string") {
      return reply(502, { error: "appwrite_token_response_invalid" });
    }

    return reply(200, {
      userId,
      tokenId: token.$id,
      secret: token.secret,
      expiresAt: token.expire,
    });
  } catch (error) {
    // Avoid logging tokens, API keys, email addresses, or raw upstream response bodies.
    console.error("appwrite-auth-bridge failed", error instanceof Error ? error.message : "unknown");
    return reply(500, { error: "bridge_internal_error" });
  }
});
