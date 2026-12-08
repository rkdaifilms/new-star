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
    } catch { /* Never log environment values. */ }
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
  if (!supabaseUrl || !appwriteKey) return reply(503, { error: "receipt_bridge_not_configured" });

  try {
    const authResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: { Authorization: authorization, apikey: publishableKey(), Accept: "application/json" },
    });
    if (!authResponse.ok) return reply(401, { error: "invalid_supabase_session" });
    const authUser = await authResponse.json();
    const readerId = String(authUser.id || "");
    if (!isUuid(readerId)) return reply(401, { error: "invalid_user_identity" });

    const input = await req.json().catch(() => null);
    if (!input || !isUuid(input.messageId)) return reply(400, { error: "invalid_message_id" });

    const headers = {
      "X-Appwrite-Project": APPWRITE_PROJECT_ID,
      "X-Appwrite-Key": appwriteKey,
      "Content-Type": "application/json",
      Accept: "application/json",
    };
    const messageResponse = await fetch(
      `${APPWRITE_ENDPOINT}/tablesdb/new-star-assets/tables/chat_messages/rows/${encodeURIComponent(input.messageId)}`,
      { headers: { "X-Appwrite-Project": APPWRITE_PROJECT_ID, "X-Appwrite-Key": appwriteKey, Accept: "application/json" } },
    );
    if (!messageResponse.ok) return reply(404, { error: "message_not_found" });
    const message = await messageResponse.json();
    const data = message.data || {};
    if (data.recipient_id !== readerId) return reply(403, { error: "not_message_recipient" });

    const readAt = new Date().toISOString();
    const receiptResponse = await fetch(
      `${APPWRITE_ENDPOINT}/tablesdb/new-star-assets/tables/chat_read_receipts/rows/${encodeURIComponent(input.messageId)}`,
      {
        method: "PUT",
        headers,
        body: JSON.stringify({
          rowId: input.messageId,
          data: {
            message_id: input.messageId,
            conversation_id: data.conversation_id,
            sender_id: data.sender_id,
            reader_id: readerId,
            read_at: readAt,
          },
          permissions: [
            `read("user:${data.sender_id}")`,
            `read("user:${readerId}")`,
          ],
        }),
      },
    );
    if (!receiptResponse.ok) {
      return reply(502, { error: "appwrite_receipt_write_failed", upstream_status: receiptResponse.status });
    }
    return reply(200, { messageId: input.messageId, readAt });
  } catch (error) {
    console.error("appwrite-chat-receipt failed", error instanceof Error ? error.message : "unknown");
    return reply(500, { error: "receipt_bridge_internal_error" });
  }
});
