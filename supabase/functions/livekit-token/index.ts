import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Cache-Control": "no-store",
  "Content-Type": "application/json",
};

function json(body: unknown, status: number) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json({ ok: false, error: "method_not_allowed" }, 405);

  const authorization = request.headers.get("authorization") || "";
  if (!authorization.startsWith("Bearer ")) return json({ ok: false, error: "login_required" }, 401);

  const apiBase = (Deno.env.get("NEWSTAR_LIVE_API_URL") || "").trim().replace(/\/$/, "");
  if (!apiBase.startsWith("https://")) {
    return json({ ok: false, error: "newstar_live_api_not_configured" }, 503);
  }

  let payload: { room_id?: string; role?: string; participant_name?: string };
  try {
    payload = await request.json();
  } catch {
    return json({ ok: false, error: "invalid_json" }, 400);
  }

  const roomId = typeof payload.room_id === "string" ? payload.room_id.trim() : "";
  const role = typeof payload.role === "string" ? payload.role.trim() : "";
  if (!roomId || !["publisher", "subscriber"].includes(role)) {
    return json({ ok: false, error: "invalid_room_or_role" }, 400);
  }

  try {
    const response = await fetch(apiBase + "/v1/live/token", {
      method: "POST",
      headers: {
        "Authorization": authorization,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        room_id: roomId,
        role,
        participant_name: typeof payload.participant_name === "string"
          ? payload.participant_name.slice(0, 64)
          : "",
      }),
      signal: AbortSignal.timeout(10000),
    });
    const body = await response.json().catch(() => ({ ok: false, error: "live_api_invalid_response" }));
    return json(body, response.status);
  } catch (error) {
    console.error("New Star LIVE API request failed:", error instanceof Error ? error.message : "unknown");
    return json({ ok: false, error: "newstar_live_api_unreachable" }, 502);
  }
});
