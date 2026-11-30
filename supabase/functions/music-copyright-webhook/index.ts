import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const encoder = new TextEncoder();
const json = (data: unknown, status = 200) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });

function hexToBytes(value: string): Uint8Array | null {
  if (!/^[0-9a-f]{64}$/i.test(value)) return null;
  const bytes = new Uint8Array(32);
  for (let i = 0; i < 32; i++) bytes[i] = Number.parseInt(value.slice(i * 2, i * 2 + 2), 16);
  return bytes;
}

function constantTimeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

async function verifySignature(secret: string, timestamp: string, rawBody: string, supplied: string) {
  const provided = hexToBytes(supplied);
  if (!provided) return false;
  const key = await crypto.subtle.importKey(
    "raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"],
  );
  const expected = new Uint8Array(await crypto.subtle.sign(
    "HMAC", key, encoder.encode(timestamp + "." + rawBody),
  ));
  return constantTimeEqual(expected, provided);
}

const clean = (value: unknown, max: number) =>
  typeof value === "string" ? value.trim().slice(0, max) : "";

function validEvidence(value: unknown): string | null {
  const raw = clean(value, 2048);
  try {
    const url = new URL(raw);
    return url.protocol === "https:" && !url.username && !url.password ? url.toString() : null;
  } catch { return null; }
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST required" }, 405);
  const secret = Deno.env.get("MUSIC_COPYRIGHT_WEBHOOK_SECRET") || "";
  const allowedProviders = new Set(
    (Deno.env.get("MUSIC_COPYRIGHT_WEBHOOK_PROVIDERS") || "")
      .split(",").map((v) => v.trim().toLowerCase()).filter(Boolean),
  );
  const url = Deno.env.get("SUPABASE_URL");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!secret || !allowedProviders.size || !url || !service) {
    return json({ ok: false, error: "Trusted copyright webhook bridge is not configured" }, 503);
  }

  const timestamp = req.headers.get("x-newstar-timestamp") || "";
  const signature = req.headers.get("x-newstar-signature") || "";
  const timestampSeconds = Number(timestamp);
  if (!/^\d{10}$/.test(timestamp) || !Number.isFinite(timestampSeconds) ||
      Math.abs(Date.now() / 1000 - timestampSeconds) > 300) {
    return json({ ok: false, error: "Webhook timestamp invalid or expired" }, 401);
  }

  const rawBody = await req.text();
  if (rawBody.length > 32_000) return json({ ok: false, error: "Webhook payload too large" }, 413);
  if (!await verifySignature(secret, timestamp, rawBody, signature)) {
    return json({ ok: false, error: "Webhook signature invalid" }, 401);
  }

  let body: Record<string, unknown>;
  try { body = JSON.parse(rawBody); } catch { return json({ ok: false, error: "Invalid JSON payload" }, 400); }
  const provider = clean(body.provider, 80).toLowerCase();
  const eventId = clean(body.external_event_id, 180);
  const providerTrackId = clean(body.provider_track_id, 180);
  const claimReference = clean(body.claim_reference, 180);
  const claimType = clean(body.claim_type, 40);
  const playbackPolicy = clean(body.playback_policy, 20);
  const verifiedRightsHolder = body.verified_rights_holder === true;
  const evidenceUrl = validEvidence(body.evidence_url);
  const details = clean(body.details, 1000);

  if (!allowedProviders.has(provider) || eventId.length < 3 || providerTrackId.length < 1 ||
      claimReference.length < 3 || !["rights_holder_notice", "platform_claim", "license_conflict", "other"].includes(claimType) ||
      !["allow", "mute", "block"].includes(playbackPolicy) ||
      (playbackPolicy === "allow" && (claimType !== "rights_holder_notice" || !verifiedRightsHolder)) ||
      !evidenceUrl) {
    return json({ ok: false, error: "Provider event is missing required verified claim fields" }, 400);
  }

  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data: track, error: trackError } = await admin.from("licensed_music_tracks")
    .select("id,provider,provider_track_id")
    .eq("provider", provider).eq("provider_track_id", providerTrackId).maybeSingle();
  if (trackError || !track) return json({ ok: false, error: "No unique catalog track matched this provider event" }, 404);

  // This policy is covered by the provider HMAC signature above.
  const { error: policyError } = await admin.from("videos")
    .update({ music_copyright_playback_policy: playbackPolicy })
    .eq("licensed_music_track_id", track.id);
  if (policyError) return json({ ok: false, error: "Could not persist the signed playback policy" }, 503);

  const { data: owner, error: ownerError } = await admin.schema("private").from("admin_users")
    .select("user_id").eq("role", "owner").limit(1).maybeSingle();
  if (ownerError || !owner?.user_id) return json({ ok: false, error: "Developer owner audit identity is unavailable" }, 503);

  const { data: receipt, error: receiptError } = await admin.schema("private")
    .from("music_copyright_webhook_events")
    .insert({ provider, external_event_id: eventId, track_id: track.id, processing_status: "received" })
    .select("id").single();

  if (receiptError) {
    const { data: existing } = await admin.schema("private").from("music_copyright_webhook_events")
      .select("id,processing_status,claim_id").eq("provider", provider)
      .eq("external_event_id", eventId).maybeSingle();
    if (!existing) return json({ ok: false, error: "Could not record webhook receipt" }, 500);
    if (existing.processing_status === "processed") {
      return json({ ok: true, duplicate: true, claim_id: existing.claim_id }, 200);
    }
    if (existing.processing_status === "received") {
      return json({ ok: false, retry: true, error: "This event is already being processed" }, 409);
    }
    const { error: retryError } = await admin.schema("private").from("music_copyright_webhook_events")
      .update({ processing_status: "received", failure_reason: null, track_id: track.id, received_at: new Date().toISOString() })
      .eq("id", existing.id).eq("processing_status", "failed");
    if (retryError) return json({ ok: false, retry: true, error: "Could not safely retry failed event" }, 409);
    const retryReceipt = existing.id;
    const result = await admin.rpc("quarantine_licensed_music_track", {
      p_track_id: track.id,
      p_claim_reference: provider + ":" + claimReference,
      p_claim_type: claimType,
      p_evidence_url: evidenceUrl,
      p_details: details || ("Verified provider webhook event " + eventId),
      p_reported_by: owner.user_id,
    });
    if (result.error) {
      await admin.schema("private").from("music_copyright_webhook_events")
        .update({ processing_status: "failed", failure_reason: result.error.message.slice(0, 500) }).eq("id", retryReceipt);
      return json({ ok: false, retry: true, error: "Claim quarantine failed; provider should retry this event" }, 503);
    }
    if (result.data?.claim_id) {
      const { error: claimPolicyError } = await admin.schema("private").from("music_copyright_claims")
        .update({ playback_policy: playbackPolicy, verified_rights_holder: verifiedRightsHolder })
        .eq("id", result.data.claim_id);
      if (claimPolicyError) {
        await admin.schema("private").from("music_copyright_webhook_events")
          .update({ processing_status: "failed", failure_reason: "Claim policy audit update failed" }).eq("id", retryReceipt);
        return json({ ok: false, retry: true, error: "Claim policy audit update failed" }, 503);
      }
      if (verifiedRightsHolder && claimType === "rights_holder_notice") {
        const { error: strikeError } = await admin.from("videos")
          .update({ music_copyright_strike: true, creator_monetization_excluded: true })
          .eq("licensed_music_track_id", track.id);
        if (strikeError) return json({ ok: false, retry: true, error: "Video strike record update failed" }, 503);
      }
    }
    await admin.schema("private").from("music_copyright_webhook_events")
      .update({ processing_status: "processed", claim_id: result.data?.claim_id || null, processed_at: new Date().toISOString() })
      .eq("id", retryReceipt);
    return json({ ok: true, duplicate: false, retried: true, result: result.data });
  }

  const result = await admin.rpc("quarantine_licensed_music_track", {
    p_track_id: track.id,
    p_claim_reference: provider + ":" + claimReference,
    p_claim_type: claimType,
    p_evidence_url: evidenceUrl,
    p_details: details || ("Verified provider webhook event " + eventId),
    p_reported_by: owner.user_id,
  });
  if (result.error) {
    await admin.schema("private").from("music_copyright_webhook_events")
      .update({ processing_status: "failed", failure_reason: result.error.message.slice(0, 500) }).eq("id", receipt.id);
    return json({ ok: false, retry: true, error: "Claim quarantine failed; provider should retry this event" }, 503);
  }

  if (result.data?.claim_id) {
    const { error: claimPolicyError } = await admin.schema("private").from("music_copyright_claims")
      .update({ playback_policy: playbackPolicy, verified_rights_holder: verifiedRightsHolder })
      .eq("id", result.data.claim_id);
    if (claimPolicyError) {
      await admin.schema("private").from("music_copyright_webhook_events")
        .update({ processing_status: "failed", failure_reason: "Claim policy audit update failed" }).eq("id", receipt.id);
      return json({ ok: false, retry: true, error: "Claim policy audit update failed" }, 503);
    }
    if (verifiedRightsHolder && claimType === "rights_holder_notice") {
      const { error: strikeError } = await admin.from("videos")
        .update({ music_copyright_strike: true, creator_monetization_excluded: true })
        .eq("licensed_music_track_id", track.id);
      if (strikeError) return json({ ok: false, retry: true, error: "Video strike record update failed" }, 503);
    }
  }
  const { error: updateError } = await admin.schema("private").from("music_copyright_webhook_events")
    .update({ processing_status: "processed", claim_id: result.data?.claim_id || null, processed_at: new Date().toISOString() })
    .eq("id", receipt.id);
  if (updateError) return json({ ok: false, retry: true, error: "Claim processed but webhook receipt update failed" }, 503);
  return json({ ok: true, result: result.data });
});
