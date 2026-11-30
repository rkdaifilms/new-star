import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const allowedOrigins = new Set([
  "https://new-star-delta.vercel.app",
  "https://new-star-nepal.netlify.app",
  "https://new-star.rkdaifilms.workers.dev",
]);

function cors(req: Request) {
  const origin = req.headers.get("Origin") || "";
  const allowed = !origin || allowedOrigins.has(origin) ||
    (() => {
      try {
        const u = new URL(origin);
        return u.protocol === "https:" && u.hostname.startsWith("new-star-") &&
          u.hostname.endsWith(".vercel.app") && u.hostname.includes("rkdaifilms-8858");
      } catch { return false; }
    })();
  return {
    "Access-Control-Allow-Origin": origin && allowed ? origin : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Cache-Control": "no-store",
    "Vary": "Origin",
  };
}
const reply = (data: unknown, status: number, headers: Record<string, string>) =>
  new Response(JSON.stringify(data), { status, headers });
const clean = (value: unknown, max: number) =>
  typeof value === "string" ? value.trim().slice(0, max) : "";
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

function httpsUrl(value: unknown): string | null {
  const raw = clean(value, 2048);
  try {
    const url = new URL(raw);
    return url.protocol === "https:" && !url.username && !url.password ? url.toString() : null;
  } catch { return null; }
}

Deno.serve(async (req: Request) => {
  const headers = cors(req);
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return reply({ ok: false, error: "POST required" }, 405, headers);
  const origin = req.headers.get("Origin") || "";
  if (origin && headers["Access-Control-Allow-Origin"] !== origin) {
    return reply({ ok: false, error: "Origin not allowed" }, 403, headers);
  }

  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return reply({ ok: false, error: "Copyright claim service is not configured" }, 503, headers);

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return reply({ ok: false, error: "Sign in required" }, 401, headers);
  const userClient = createClient(url, anon, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: authError } = await userClient.auth.getUser();
  if (authError || !user) return reply({ ok: false, error: "Valid signed-in session required" }, 401, headers);
  const admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return reply({ ok: false, error: "Invalid JSON" }, 400, headers); }
  const action = clean(body.action, 40);

  const ownerCheck = async () => {
    const { data, error } = await admin.schema("private").from("admin_users")
      .select("role").eq("user_id", user.id).maybeSingle();
    return !error && data?.role === "owner";
  };

  if (action === "report_track") {
    const trackId = clean(body.track_id, 64);
    const claimReference = clean(body.claim_reference, 180);
    const claimType = clean(body.claim_type, 40);
    const evidenceUrl = httpsUrl(body.evidence_url);
    const details = clean(body.details, 1000);
    if (!uuid.test(trackId) || claimReference.length < 3 ||
        !["rights_holder_notice", "platform_claim", "license_conflict", "other"].includes(claimType) ||
        !evidenceUrl) {
      return reply({ ok: false, error: "Track ID, claim reference, claim type and HTTPS evidence link are required." }, 400, headers);
    }
    const { data, error } = await admin.rpc("quarantine_licensed_music_track", {
      p_track_id: trackId,
      p_claim_reference: claimReference,
      p_claim_type: claimType,
      p_evidence_url: evidenceUrl,
      p_details: details,
      p_reported_by: user.id,
    });
    if (error) {
      console.error("Music copyright quarantine failed", error.message);
      const rateLimited = error.message.toLowerCase().includes("limit");
      return reply({ ok: false, error: rateLimited ? "Daily copyright report limit reached." : "Could not quarantine the reported track." }, rateLimited ? 429 : 400, headers);
    }
    const { data: owners } = await admin.schema("private").from("admin_users")
      .select("user_id").eq("role", "owner");
    const notices = (owners || []).map((owner: { user_id: string }) => ({
      user_id: owner.user_id,
      actor_id: user.id,
      type: "music_copyright_claim_pending",
      message: "A music copyright claim was reported. The track and linked videos were automatically quarantined pending review.",
      is_read: false,
    }));
    if (notices.length) {
      const { error: noticeError } = await admin.from("notifications").insert(notices);
      if (noticeError) console.error("Copyright owner notification failed", noticeError.message);
    }
    return reply(data, 200, headers);
  }

  if (action === "list_pending_claims" || action === "review_claim") {
    if (!await ownerCheck()) return reply({ ok: false, error: "Verified Developer Owner access required" }, 403, headers);
    if (action === "list_pending_claims") {
      const { data, error } = await admin.schema("private").from("music_copyright_claims")
        .select("id,track_id,provider,provider_track_id,claim_reference,claim_type,evidence_url,details,status,created_by,created_at")
        .eq("status", "pending").order("created_at", { ascending: false }).limit(100);
      if (error) return reply({ ok: false, error: "Could not load copyright claims" }, 500, headers);
      const ids = [...new Set((data || []).map((claim: { track_id: string }) => claim.track_id))];
      const { data: tracks, error: trackError } = ids.length
        ? await admin.from("licensed_music_tracks").select("id,title,artist,license_id,license_status,copyright_quarantined").in("id", ids)
        : { data: [], error: null };
      if (trackError) return reply({ ok: false, error: "Could not load quarantined tracks" }, 500, headers);
      const byId = new Map((tracks || []).map((track: { id: string }) => [track.id, track]));
      return reply({ ok: true, claims: (data || []).map((claim: { track_id: string }) => ({ ...claim, track: byId.get(claim.track_id) || null })) }, 200, headers);
    }

    const claimId = clean(body.claim_id, 64);
    const decision = clean(body.decision, 20);
    const note = clean(body.review_note, 1000);
    if (!uuid.test(claimId) || !["confirm", "dismiss"].includes(decision) || note.length < 5) {
      return reply({ ok: false, error: "Claim ID, decision and review note are required." }, 400, headers);
    }
    const { data, error } = await admin.rpc("review_music_copyright_claim", {
      p_claim_id: claimId,
      p_decision: decision,
      p_actor_id: user.id,
      p_review_note: note,
    });
    if (error) return reply({ ok: false, error: "Could not record copyright claim decision." }, 409, headers);
    return reply(data, 200, headers);
  }

  return reply({ ok: false, error: "Unsupported copyright claim action" }, 400, headers);
});
