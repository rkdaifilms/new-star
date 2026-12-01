import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const PUBLIC_KEY_PEM = `-----BEGIN PUBLIC KEY-----
MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEAune8+8vPz/pQD6IzdWvX
Q66nh/RcywopCI01Wjo6i7vlH2iVOP1oCkgbObe12iMmVXKRiXgMNT6aXIGe6Ggw
dodzAmt3vT1fmrgub7Of6MgJ56ri2uH1O54DTjbnEbEcLXX13teOusZavntrkNpp
x1c8L0Ol41mRvImJeMHM6I16rLhqB/w1m7USMvof/K6GaP+VmmciZTPyZ6IsXxvB
k0ZoqWqrt2xENlg4O6LXMo7eHEiG+edm9uDpbZK1RhiCd6hyDZ/t4bBQNg4misFF
WezQSiUlPwBLRg1AJ3CNrtBzs49BZ30U7WSPUS0Gsq1lhhDtUtJUt4CdkDAfkVY6
2C6aaqKV940GcPFN7MjOeFus3VNJE3zyHVLT8DStuLMXHY+gQBGFOyxN6heZbm7a
Sl9fi7VXlDTlv1jpk4DFMQYF2fpAyomm95GavhllJnDxC2t8ebu0O23B88hPGI3K
kyLtPA8ie6UNmwNqLYpOEN/pwayYw75FcENBDxnWhoe9AgMBAAE=
-----END PUBLIC KEY-----`;

const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), {
  status,
  headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
});
const uuid = (value: unknown) => typeof value === "string" &&
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);

async function verifyYotiSignature(body: Record<string, unknown>): Promise<boolean> {
  const signature = typeof body.signature === "string" ? body.signature : "";
  if (!signature) return false;
  let signatureBytes: Uint8Array;
  try {
    signatureBytes = Uint8Array.from(atob(signature), (c) => c.charCodeAt(0));
  } catch { return false; }
  const saltLength = signatureBytes.length - 32 - 2;
  if (saltLength < 0) return false;

  const { signature: _signature, sequence_number: _sequence, ...signedFields } = body;
  const canonicalPayload = JSON.stringify(signedFields).replace(/\s/g, "");
  const pemBody = PUBLIC_KEY_PEM
    .replace("-----BEGIN PUBLIC KEY-----", "")
    .replace("-----END PUBLIC KEY-----", "")
    .replace(/\s/g, "");
  const keyBytes = Uint8Array.from(atob(pemBody), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    "spki", keyBytes, { name: "RSA-PSS", hash: "SHA-256" }, false, ["verify"],
  );
  return await crypto.subtle.verify(
    { name: "RSA-PSS", saltLength },
    key,
    signatureBytes,
    new TextEncoder().encode(canonicalPayload),
  );
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST required" }, 405);
  const supabaseUrl = Deno.env.get("SUPABASE_URL") || "";
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "";
  if (!supabaseUrl || !serviceKey) return json({ ok: false, error: "Webhook service is not configured" }, 503);

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return json({ ok: false, error: "Invalid JSON" }, 400); }
  if (!await verifyYotiSignature(body)) return json({ ok: false, error: "Provider signature invalid" }, 401);

  const sessionId = body.session_key;
  const referenceId = body.reference_id;
  const notificationId = body.id;
  const sequence = Number(body.sequence_number);
  const state = typeof body.state === "string" ? body.state.toUpperCase() : "";
  const method = typeof body.method === "string" ? body.method.toUpperCase() : "";
  if (!uuid(sessionId) || !uuid(referenceId) || !uuid(notificationId) ||
      !Number.isInteger(sequence) || sequence < 1 ||
      !["COMPLETE", "FAIL", "ERROR"].includes(state) || method !== "DOC_SCAN") {
    return json({ ok: false, error: "Provider notification fields are invalid" }, 400);
  }

  const admin = createClient(supabaseUrl, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const table = admin.schema("private").from("creator_age_verifications");
  const { data: row, error: readError } = await table
    .select("creator_id,status,provider,provider_session_id,provider_reference_id,last_notification_id,last_sequence_number")
    .eq("provider", "yoti")
    .eq("provider_session_id", sessionId)
    .eq("provider_reference_id", referenceId)
    .maybeSingle();
  if (readError) return json({ ok: false, error: "Could not match provider verification" }, 500);
  if (!row) return json({ ok: false, error: "No matching verification session" }, 404);

  if (row.last_notification_id === notificationId || sequence <= Number(row.last_sequence_number || 0)) {
    return json({ ok: true, duplicate: true });
  }

  const approved = state === "COMPLETE";
  const { error: updateError } = await table.update({
    status: approved ? "approved" : state === "FAIL" ? "rejected" : "pending",
    verification_method: "yoti_doc_scan",
    verified_at: approved ? new Date().toISOString() : null,
    reviewed_at: new Date().toISOString(),
    last_notification_id: notificationId,
    last_sequence_number: sequence,
    last_result_state: state,
    updated_at: new Date().toISOString(),
  }).eq("creator_id", row.creator_id)
    .eq("provider_session_id", sessionId)
    .eq("provider_reference_id", referenceId)
    .lt("last_sequence_number", sequence);
  if (updateError) return json({ ok: false, error: "Could not save provider result" }, 500);
  return json({ ok: true, verified: approved, status: approved ? "approved" : state === "FAIL" ? "rejected" : "pending" });
});
