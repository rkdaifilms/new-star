import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), {
  status,
  headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
});
const uuid = (value: unknown) => typeof value === "string" &&
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST required" }, 405);
  const auth = req.headers.get("Authorization") || "";
  if (!auth.startsWith("Bearer ")) return json({ ok: false, error: "Login required" }, 401);

  const supabaseUrl = Deno.env.get("SUPABASE_URL") || "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") || "";
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
  const yotiApiKey = Deno.env.get("YOTI_AGE_API_KEY") || "";
  const yotiSdkId = Deno.env.get("YOTI_AGE_SDK_ID") || "";
  const appUrl = (Deno.env.get("NEWSTAR_PUBLIC_APP_URL") || "https://new-star-delta.vercel.app").replace(/\/$/, "");
  if (!supabaseUrl || !anonKey || !serviceKey) return json({ ok: false, error: "Server configuration incomplete" }, 503);

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: auth } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) return json({ ok: false, error: "Invalid login session" }, 401);

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return json({ ok: false, error: "Invalid JSON" }, 400); }
  const action = body.action === "status" ? "status" : body.action === "start" ? "start" : "";
  if (!action) return json({ ok: false, error: "Unsupported action" }, 400);

  const admin = createClient(supabaseUrl, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const table = admin.schema("private").from("creator_age_verifications");
  const { data: existing, error: readError } = await table
    .select("creator_id,status,verification_method,verified_at,provider,provider_session_id,provider_reference_id,provider_expires_at,last_result_state")
    .eq("creator_id", user.id).maybeSingle();
  if (readError) return json({ ok: false, error: "Could not read age verification status" }, 500);

  if (existing?.status === "approved" && existing.verified_at && existing.verification_method === "yoti_doc_scan") {
    return json({ ok: true, verified: true, status: "approved" });
  }

  if (action === "status") {
    if (!existing) return json({ ok: true, verified: false, status: "not_started" });
    if (existing.provider !== "yoti" || !existing.provider_session_id || !yotiApiKey || !yotiSdkId) {
      return json({
        ok: true, verified: false, status: existing.status || "pending",
        result_state: existing.last_result_state || null,
      });
    }
    try {
      const resultResponse = await fetch(
        `https://age.yoti.com/api/v1/sessions/${existing.provider_session_id}/result`,
        { headers: { Authorization: `Bearer ${yotiApiKey}`, "Yoti-Sdk-Id": yotiSdkId, Accept: "application/json" } },
      );
      if (resultResponse.ok) {
        const result = await resultResponse.json();
        const state = String(result.status || "").toUpperCase();
        const method = String(result.method || "").toUpperCase();
        const validOver18DocScan = result.type === "OVER" &&
          result.doc_scan?.allowed === true && Number(result.doc_scan?.threshold) === 18;
        if ((state === "COMPLETE" || state === "FAIL") && method === "DOC_SCAN" && validOver18DocScan) {
          const approved = state === "COMPLETE";
          const { error: updateError } = await table.update({
            status: approved ? "approved" : "rejected",
            verification_method: "yoti_doc_scan",
            verified_at: approved ? new Date().toISOString() : null,
            reviewed_at: new Date().toISOString(),
            last_result_state: state,
            updated_at: new Date().toISOString(),
          }).eq("creator_id", user.id).eq("provider_session_id", existing.provider_session_id);
          if (updateError) return json({ ok: false, error: "Could not save trusted verification result" }, 500);
          return json({ ok: true, verified: approved, status: approved ? "approved" : "rejected", result_state: state });
        }
        return json({
          ok: true, verified: false, status: existing.status || "pending",
          result_state: state || existing.last_result_state || "PENDING",
        });
      }
      if (resultResponse.status !== 404 && resultResponse.status !== 410) {
        return json({ ok: false, error: "Age verification provider status is temporarily unavailable" }, 502);
      }
    } catch {
      return json({ ok: false, error: "Age verification provider status is temporarily unavailable" }, 502);
    }
    return json({ ok: true, verified: false, status: existing.status || "pending", result_state: "EXPIRED" });
  }

  if (!yotiApiKey || !yotiSdkId) {
    return json({
      ok: false,
      code: "AGE_PROVIDER_NOT_CONFIGURED",
      error: "Trusted age verification is not configured yet. The New Star account owner and an adult guardian must complete the provider setup.",
    }, 503);
  }

  if (existing?.status === "pending" && existing.provider === "yoti" &&
      existing.provider_session_id && existing.provider_expires_at &&
      !["ERROR", "EXPIRED", "CANCELLED", "SESSION_CREATE_ERROR"].includes(String(existing.last_result_state || "").toUpperCase()) &&
      new Date(existing.provider_expires_at).getTime() > Date.now()) {
    return json({
      ok: true, verified: false, status: "pending",
      verification_url: `https://age.yoti.com?sessionId=${encodeURIComponent(existing.provider_session_id)}&sdkId=${encodeURIComponent(yotiSdkId)}`,
    });
  }

  const referenceId = crypto.randomUUID();
  const notificationUrl = `${supabaseUrl.replace(/\/$/, "")}/functions/v1/creator-age-verification-webhook`;
  const sessionPayload = {
    type: "OVER",
    age_estimation: { allowed: false },
    digital_id: { allowed: false },
    doc_scan: {
      allowed: true, threshold: 18, retry_enabled: false, retry_limit: 1,
      level: "PASSIVE", authenticity: "AUTO",
    },
    credit_card: { allowed: false },
    mobile: { allowed: false },
    yoti_key: { allowed: false },
    electronic_id: { allowed: false },
    la_wallet: { allowed: false },
    social_security_number: { allowed: false },
    us_florida_hb3: { allowed: false },
    double_anonymity: { allowed: false },
    ttl: 900,
    reference_id: referenceId,
    callback: { url: appUrl + "/", auto: true },
    cancel_url: appUrl + "/",
    notification_url: notificationUrl,
    synchronous_checks: true,
    retry_enabled: false,
    resume_enabled: false,
  };

  const { error: pendingError } = await table.upsert({
    creator_id: user.id,
    status: "pending",
    verification_method: "yoti_doc_scan",
    provider: "yoti",
    provider_session_id: null,
    provider_reference_id: referenceId,
    provider_expires_at: null,
    verified_at: null,
    reviewed_at: null,
    reviewer_id: null,
    last_notification_id: null,
    last_sequence_number: 0,
    last_result_state: "SESSION_CREATING",
    updated_at: new Date().toISOString(),
  }, { onConflict: "creator_id" });
  if (pendingError) return json({ ok: false, error: "Could not start a secure verification record" }, 500);

  let providerResponse: Response;
  try {
    providerResponse = await fetch("https://age.yoti.com/api/v1/sessions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${yotiApiKey}`,
        "Yoti-Sdk-Id": yotiSdkId,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify(sessionPayload),
    });
  } catch {
    await table.update({ last_result_state: "SESSION_CREATE_ERROR", updated_at: new Date().toISOString() })
      .eq("creator_id", user.id).eq("provider_reference_id", referenceId);
    return json({ ok: false, error: "Age verification provider could not be reached" }, 502);
  }

  if (!providerResponse.ok) {
    const safeStatus = providerResponse.status;
    await table.update({ last_result_state: "SESSION_CREATE_ERROR", updated_at: new Date().toISOString() })
      .eq("creator_id", user.id).eq("provider_reference_id", referenceId);
    return json({ ok: false, error: `Age verification provider rejected the session setup (${safeStatus})` }, 502);
  }

  const providerData = await providerResponse.json();
  const sessionId = providerData?.id;
  const expiresAt = providerData?.expires_at;
  if (!uuid(sessionId) || typeof expiresAt !== "string" || !Number.isFinite(Date.parse(expiresAt))) {
    return json({ ok: false, error: "Age verification provider returned an invalid session" }, 502);
  }

  const { error: saveError } = await table.update({
    provider_session_id: sessionId,
    provider_expires_at: expiresAt,
    last_result_state: "PENDING",
    updated_at: new Date().toISOString(),
  }).eq("creator_id", user.id).eq("provider_reference_id", referenceId);
  if (saveError) return json({ ok: false, error: "Could not save the secure provider session" }, 500);

  return json({
    ok: true,
    verified: false,
    status: "pending",
    verification_url: `https://age.yoti.com?sessionId=${encodeURIComponent(sessionId)}&sdkId=${encodeURIComponent(yotiSdkId)}`,
  });
});
