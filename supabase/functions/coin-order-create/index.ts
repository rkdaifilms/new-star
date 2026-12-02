import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

/**
 * New Star Coin order creation — deliberately disabled scaffold.
 *
 * This function performs authentication only. It does not read or write
 * payment_orders, does not create an order, does not contact a provider,
 * and cannot charge a customer or credit Coins.
 *
 * Keep platform verify_jwt enabled when deploying this function. The
 * in-handler getUser(token) check is an additional identity validation.
 * Do not add service-role access or provider credentials until a separately
 * reviewed, adult-authorized merchant integration is ready.
 */

function json(body: Record<string, unknown>, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

Deno.serve(async (req: Request): Promise<Response> => {
  if (req.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Max-Age": "86400",
      },
    });
  }

  if (req.method !== "POST") {
    return json({ success: false, error: "METHOD_NOT_ALLOWED" }, 405);
  }

  const authorization = req.headers.get("Authorization") ?? "";
  const match = /^Bearer\s+(.+)$/i.exec(authorization);
  if (!match) {
    return json({ success: false, error: "AUTHENTICATION_REQUIRED" }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !anonKey) {
    return json({ success: false, error: "AUTH_SERVICE_NOT_CONFIGURED" }, 503);
  }

  const userClient = createClient(supabaseUrl, anonKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data, error } = await userClient.auth.getUser(match[1]);
  if (error || !data.user) {
    return json({ success: false, error: "INVALID_SESSION" }, 401);
  }

  // Intentionally disabled: no order insert, no provider checkout, no wallet credit.
  return json({
    success: false,
    error: "PAYMENT_PROVIDER_NOT_CONFIGURED",
    message: "Coin purchases are not available yet.",
  }, 503);
});
