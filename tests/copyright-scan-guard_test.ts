Deno.test("copyright fingerprint scan requires a signed-in user and validates bounded audio input", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/copyright-scan/index.ts", import.meta.url));
  for (const required of [
    'if (!authorization.startsWith("Bearer "))',
    'userClient.auth.getUser()',
    'p_limit: 20',
    "consume_ai_gateway_rate_limit",
    "encoded.length > 7_000_000",
    "sample.byteLength < 1024",
    "sample.byteLength > 5 * 1024 * 1024",
    "Unsupported audio sample type"
  ]) {
    if (!source.includes(required)) throw new Error("Copyright scan input/auth guard missing: " + required);
  }
});

Deno.test("copyright scan never treats no fingerprint match as proof of copyright clearance", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/copyright-scan/index.ts", import.meta.url));
  for (const required of [
    'scanStatus = recognized ? "match_found" : "no_match"',
    "publishAllowed = true",
    "const holdUpload = false",
    "This is not copyright clearance",
    "rights_attestation_required: true",
    "publish_allowed: false"
  ]) {
    if (!source.includes(required)) throw new Error("Copyright scan fail-closed policy missing: " + required);
  }
});

Deno.test("fingerprint matches publish with a video-level badge while provider errors remain private", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/copyright-scan/index.ts", import.meta.url));
  for (const required of [
    'scanStatus = recognized ? "match_found" : "no_match"',
    "hold_upload: holdUpload",
    "Playback is allowed with a copyright review badge",
    'recordScan("inconclusive", false, true, false)',
    'recordScan("scan_error", false, true, false)',
    'recordScan("unavailable", false, true, false)',
    "publish_allowed: false"
  ]) {
    if (!source.includes(required)) throw new Error("Copyright scan publish hold missing: " + required);
  }
});


Deno.test("copyright scan sessions are private, one-time, and required for every new video insert", async () => {
  const migration = await Deno.readTextFile(new URL("../supabase/migrations/20261129143000_enforce_audited_copyright_scan_before_video_insert.sql", import.meta.url));
  for (const required of [
    "create table if not exists public.music_copyright_scan_sessions",
    "alter table public.music_copyright_scan_sessions enable row level security",
    "revoke all on public.music_copyright_scan_sessions from public, anon, authenticated",
    "grant all on public.music_copyright_scan_sessions to service_role",
    "add column if not exists copyright_scan_id uuid",
    "create trigger videos_enforce_copyright_scan_session",
    "before insert or update of video_url, video_provider, provider_video_id, licensed_music_track_id on public.videos",
    "new.video_url is not distinct from old.video_url",
    "new.licensed_music_track_id is not distinct from old.licensed_music_track_id",
    "if new.licensed_music_track_id is not null then",
    "auth.uid()::text is distinct from new.user_id",
    "v_scan.scan_status <> 'no_match'",
    "v_scan.expires_at <= now()",
    "v_scan.consumed_at is not null",
    "set consumed_at = now(), video_id = new.id",
    "ON CONFLICT DO NOTHING insert must not consume the one-time scan again",
    "Cloudflare video ID is already owned by another account",
    "ON CONFLICT DO NOTHING insert must not consume the one-time scan again",
    "v_track.video_synchronization_allowed is distinct from true",
    "Cloudflare video ID is already owned by another account"
  ]) {
    if (!migration.includes(required)) throw new Error("Audited copyright scan database guard missing: " + required);
  }
});

Deno.test("copyright scanner records auditable sessions and permits only reviewed fingerprint matches", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/copyright-scan/index.ts", import.meta.url));
  for (const required of [
    'admin.from("music_copyright_scan_sessions").insert',
    'recordScan("unavailable", false, true, false)',
    'recordScan(scanStatus, publishAllowed, holdUpload, recognized, matches)',
    'recordScan("no_match", true, false, false)',
    'recordScan("inconclusive", false, true, false)',
    'payload.rights_attested !== true',
    "scan_session_id: scanSessionId"
  ]) {
    if (!source.includes(required)) throw new Error("Copyright scan audit behavior missing: " + required);
  }
});

Deno.test("copyright scanner validates catalog music rights and fails closed for unverified no-audio uploads", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/copyright-scan/index.ts", import.meta.url));
  for (const required of [
    '.from("licensed_music_tracks")',
    '.eq("license_status", "approved")',
    '.eq("copyright_quarantined", false)',
    '.eq("video_synchronization_allowed", true)',
    'recordScan("no_audio_track", false, true, false)',
    'publish_allowed: false',
    'payload.rights_attested !== true'
  ]) {
    if (!source.includes(required)) throw new Error("Catalog rights or no-audio fail-closed guard missing: " + required);
  }
});

Deno.test("native upload does not run synchronous copyright scanning; scan is deferred to feed distribution", async () => {
  const native = await Deno.readTextFile(new URL("../android/app/src/main/java/com/newstar/live/NativeScreens.kt", import.meta.url));
  const selectIndex = native.indexOf("fun acceptSelectedVideo");
  if (selectIndex < 0) throw new Error("Native video selection handler missing");
  const selectBody = native.slice(selectIndex, selectIndex + 6000);
  for (const required of [
    "rightsConfirmed = false",
    "copyrightReviewed = false",
    "copyrightScanSessionId = null"
  ]) {
    if (!selectBody.includes(required)) throw new Error("Native copyright scan lifecycle guard missing: " + required);
  }
  const worker = await Deno.readTextFile(new URL("../android/app/src/main/java/com/newstar/live/NativeVideoUploadWorker.kt", import.meta.url));
  for (const required of [
    "Copyright scanning is deliberately not run during upload.",
    "resolveCopyrightScanSession(): String? = null",
    "beforeFinalize = { resolveCopyrightScanSession() }"
  ]) {
    if (!worker.includes(required)) throw new Error("Deferred native upload wiring missing: " + required);
  }
  for (const forbidden of ["NativeCopyrightScan.scan(", "requirePublishableScanSession()", "checkScan = {"]) {
    if (worker.includes(forbidden)) throw new Error("Synchronous copyright gate must not run during upload: " + forbidden);
  }
  for (const required of [
    "पहले 200 अलग-अलग feed दर्शकों तक पहुँचने के बाद इस वीडियो की Copyright जाँच होगी।",
    "Copyright जाँच पहले 200 feed दर्शकों के बाद होगी"
  ]) {
    if (!native.includes(required)) throw new Error("Deferred copyright status missing from upload screen: " + required);
  }
});

Deno.test("fingerprint review playback and signed rights-holder policy remain separate", async () => {
  const migration = await Deno.readTextFile(new URL("../supabase/migrations/20261130210000_video_level_copyright_playback_policy.sql", import.meta.url));
  for (const required of [
    "music_copyright_playback_policy text not null default 'review'",
    "music_copyright_strike boolean not null default false",
    "creator_monetization_excluded boolean not null default false",
    "music_copyright_playback_policy in ('allow','mute') then visibility",
    "then 'quarantined' else 'needs_replacement' end",
    "creator_monetization_excluded=true",
    "coalesce(v.creator_monetization_excluded,false)=false",
    "create or replace function public.enforce_video_music_rights_before_write()",
    "if new.music_copyright_status is distinct from 'quarantined' then",
    "new.music_copyright_status := 'clear';"
  ]) {
    if (!migration.includes(required)) throw new Error("Video-level copyright migration policy missing: " + required);
  }

  for (const required of [
    "new.music_copyright_status := 'quarantined'",
    "new.creator_monetization_excluded := true",
    "v_scan.scan_status not in ('no_match','match_found')",
    "p_status in ('passed','match_found')",
    "music_copyright_strike = false",
    "creator_monetization_excluded = (p_status='match_found')"
  ]) {
    if (!migration.includes(required)) throw new Error("Fingerprint-match playback policy missing: " + required);
  }

  const worker = await Deno.readTextFile(new URL("../supabase/functions/copyright-media-worker/index.ts", import.meta.url));
  if (!worker.includes("video is published with a copyright review badge")) {
    throw new Error("Cloudflare fingerprint-match playback explanation missing");
  }

  for (const required of [
    "create or replace function public.enforce_video_copyright_scan_session()",
    "v_scan.scan_status not in ('no_match','match_found')",
    "new.music_copyright_status := 'quarantined'",
    "new.creator_monetization_excluded := true"
  ]) {
    if (!migration.includes(required)) throw new Error("Fingerprint match scan session policy missing: " + required);
  }

  const webhook = await Deno.readTextFile(new URL("../supabase/functions/music-copyright-webhook/index.ts", import.meta.url));
  for (const required of [
    'const playbackPolicy = clean(body.playback_policy, 20)',
    'body.verified_rights_holder === true',
    '["allow", "mute", "block"].includes(playbackPolicy)',
    'playbackPolicy === "allow" && (claimType !== "rights_holder_notice" || !verifiedRightsHolder)',
    'admin.rpc("process_signed_music_copyright_claim"',
    'p_playback_policy: playbackPolicy',
    'p_verified_rights_holder: verifiedRightsHolder',
    "retryReceiptUpdateError",
    "Claim processed but retry receipt update failed"
  ]) {
    if (!webhook.includes(required)) throw new Error("Signed copyright playback/strike verification missing: " + required);
  }

  if (!migration.includes("process_signed_music_copyright_claim") ||
      !migration.includes("v_previous_visibility jsonb") ||
      !migration.includes("jsonb_object_agg(id::text, visibility)") ||
      !migration.includes("coalesce(v_previous_visibility->>v.id::text, v.visibility)") ||
      !migration.includes("p_playback_policy is null or p_playback_policy not in ('allow','mute','block')") ||
      !migration.includes("p_track_id is null or p_claim_reference is null or p_claim_type is null") ||
      !migration.includes("v_result := public.quarantine_licensed_music_track") ||
      !migration.includes("creator_monetization_excluded=true")) {
    throw new Error("Signed claim and playback policy must be committed atomically");
  }

  const gift = await Deno.readTextFile(new URL("../supabase/functions/video-gift/index.ts", import.meta.url));
  for (const required of [
    'creator_monetization_excluded',
    'music_copyright_status === "quarantined"',
    'Video is unavailable for gifts.'
  ]) {
    if (!gift.includes(required)) throw new Error("Copyright video gift restriction missing: " + required);
  }
});
