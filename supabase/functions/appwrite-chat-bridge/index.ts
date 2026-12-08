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

function publishableKey(): string {
  const direct = Deno.env.get("SUPABASE_ANON_KEY") || Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (direct) return direct;
  const values = Deno.env.get("SUPABASE_PUBLISHABLE_KEYS");
  if (values) {
    try {
      const parsed = JSON.parse(values);
      const value = parsed.publishable || parsed.default;
      if (typeof value === "string") return value;
    } catch {
      // Never log environment values.
    }
  }
  throw new Error("Supabase publishable key is not configured.");
}

function isUuid(value: unknown): value is string {
  return typeof value === "string" &&
    /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return reply(405, { error: "method_not_allowed" });

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return reply(401, { error: "missing_user_session" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const appwriteKey = Deno.env.get("APPWRITE_API_KEY");
  if (!supabaseUrl || !appwriteKey) {
    return reply(503, { error: "chat_bridge_not_configured" });
  }

  try {
    // The sender identity always comes from Supabase Auth, never from the request body.
    const authResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: {
        Authorization: authorization,
        apikey: publishableKey(),
        Accept: "application/json",
      },
    });
    if (!authResponse.ok) return reply(401, { error: "invalid_supabase_session" });
    const authUser = await authResponse.json();
    const senderId = String(authUser.id || "");
    if (!isUuid(senderId)) return reply(401, { error: "invalid_user_identity" });

    const input = await req.json().catch(() => null);
    if (!input || !isUuid(input.recipientId) || input.recipientId === senderId ||
        typeof input.conversationId !== "string" ||
        !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(input.conversationId) ||
        typeof input.body !== "string" || input.body.trim().length < 1 || input.body.trim().length > 2000) {
      return reply(400, { error: "invalid_message_payload" });
    }

    const supabaseProfileUrl = new URL(`${supabaseUrl}/rest/v1/creator_public_profiles`);
    supabaseProfileUrl.searchParams.set("select", "user_id,is_private");
    supabaseProfileUrl.searchParams.set("user_id", `eq.${input.recipientId}`);
    supabaseProfileUrl.searchParams.set("limit", "1");
    const profileResponse = await fetch(supabaseProfileUrl, {
      headers: {
        Authorization: authorization,
        apikey: publishableKey(),
        Accept: "application/json",
      },
    });
    if (!profileResponse.ok) {
      return reply(502, { error: "recipient_profile_check_failed", upstream_status: profileResponse.status });
    }
    const profiles = await profileResponse.json();
    if (!Array.isArray(profiles) || profiles.length === 0) {
      return reply(404, { error: "recipient_not_found" });
    }
    if (profiles[0].is_private === true) {
      return reply(403, { error: "recipient_private_account" });
    }

    const headers = {
      "X-Appwrite-Project": APPWRITE_PROJECT_ID,
      "X-Appwrite-Key": appwriteKey,
      "Content-Type": "application/json",
      Accept: "application/json",
    };

    // Ensure the recipient has an Appwrite identity before assigning a row ACL to them.
    const recipientUrl = `${APPWRITE_ENDPOINT}/users/${encodeURIComponent(input.recipientId)}`;
    const recipientLookup = await fetch(recipientUrl, { headers });
    if (recipientLookup.status === 404) {
      const createdUser = await fetch(`${APPWRITE_ENDPOINT}/users`, {
        method: "POST",
        headers,
        body: JSON.stringify({ userId: input.recipientId }),
      });
      if (!createdUser.ok && createdUser.status !== 409) {
        return reply(502, { error: "recipient_identity_setup_failed", upstream_status: createdUser.status });
      }
    } else if (!recipientLookup.ok) {
      return reply(502, { error: "recipient_identity_lookup_failed", upstream_status: recipientLookup.status });
    }

    const rowId = crypto.randomUUID();
    const created = await fetch(
      `${APPWRITE_ENDPOINT}/tablesdb/new-star-assets/tables/chat_messages/rows`,
      {
        method: "POST",
        headers,
        body: JSON.stringify({
          rowId,
          data: {
            conversation_id: input.conversationId,
            sender_id: senderId,
            recipient_id: input.recipientId,
            body: input.body.trim(),
            created_at: new Date().toISOString(),
          },
          permissions: [
            `read("user:${senderId}")`,
            `read("user:${input.recipientId}")`,
            `update("user:${input.recipientId}")`,
          ],
        }),
      },
    );
    if (!created.ok) {
      return reply(502, { error: "appwrite_message_create_failed", upstream_status: created.status });
    }
    const row = await created.json();
    return reply(200, { messageId: row.$id || rowId, createdAt: row.$createdAt || new Date().toISOString() });
  } catch (error) {
    // Never log tokens, API keys, message text, or raw upstream bodies.
    console.error("appwrite-chat-bridge failed", error instanceof Error ? error.message : "unknown");
    return reply(500, { error: "chat_bridge_internal_error" });
  }
});
