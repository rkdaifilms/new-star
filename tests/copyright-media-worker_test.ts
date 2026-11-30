Deno.test("Cloudflare media worker requires signed requests and atomically claims queued jobs", async () => {
  const worker = await Deno.readTextFile(new URL("../supabase/functions/copyright-media-worker/index.ts", import.meta.url));
  for (const required of [
    'COPYRIGHT_MEDIA_WORKER_SECRET',
    'x-newstar-timestamp',
    'x-newstar-signature',
    'HMAC',
    'admin.schema("private").rpc("claim_copyright_media_scan_jobs"',
    'admin.schema("private").rpc("complete_copyright_media_scan_job"',
    '["passed", "match_found", "inconclusive", "failed"]',
    'p_stream_video_id: streamId',
    'p_result: {',
    'resultProvider',
    'resultError',
    'This is not legal copyright clearance'
  ]) {
    if (!worker.includes(required)) throw new Error("Copyright media worker security/flow guard missing: " + required);
  }
});

Deno.test("video playback is allowed after a pass or fingerprint match, but not after inconclusive scans", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/video-url/index.ts", import.meta.url));
  for (const required of [
    'admin.schema("private")',
    '.from("copyright_media_scan_jobs")',
    '["passed","match_found"].includes(scanJob.status)',
    '!published||!accountAllows||!scanPassed',
    'visibility:"private",processing_status:"processing",provider_status:"ready"',
    'visibility:scanJob.original_visibility'
  ]) {
    if (!source.includes(required)) throw new Error("Video playback copyright gate missing: " + required);
  }
});

Deno.test("Cloudflare video queue migration preserves valid processing states and private visibility", async () => {
  const migration = await Deno.readTextFile(new URL("../supabase/migrations/20261130010000_cloudflare_ready_copyright_scan_queue.sql", import.meta.url));
  for (const required of [
    'private.copyright_media_scan_jobs',
    "'pending'",
    "visibility = 'private'",
    "processing_status = 'processing'",
    'on conflict (video_id) do nothing'
  ]) {
    if (!migration.includes(required)) throw new Error("Copyright media scan queue migration guard missing: " + required);
  }
});

Deno.test("atomic copyright scan completion publishes matched videos with a review badge", async () => {
  const migration = await Deno.readTextFile(new URL("../supabase/migrations/20261130210000_video_level_copyright_playback_policy.sql", import.meta.url));
  for (const required of [
    "for update",
    "update public.videos",
    "update private.copyright_media_scan_jobs",
    "if not found then",
    "return jsonb_build_object('ok',true,'duplicate',true",
    "p_status in ('passed','match_found')",
    "music_copyright_status = case when p_status='match_found' then 'quarantined' else 'clear' end",
    "creator_monetization_excluded = (p_status='match_found')"
  ]) {
    if (!migration.includes(required)) throw new Error("Atomic copyright completion guard missing: " + required);
  }
});

Deno.test("ACRCloud identification requires two bounded audio samples and trusted provider secrets", async () => {
  const worker = await Deno.readTextFile(new URL("../supabase/functions/copyright-media-worker/index.ts", import.meta.url));
  for (const required of [
    'body.action === "identify"',
    'ACRCLOUD_HOST',
    'ACRCLOUD_ACCESS_KEY',
    'ACRCLOUD_ACCESS_SECRET',
    'identify-(eu-west-1|ap-southeast-1|us-west-2)',
    'join("\\n")',
    'btoa(String.fromCharCode(...signatureBytes))',
    'body.action === "heartbeat"',
    'heartbeat_copyright_media_scan_job',
    'samples.length !== 2',
    'sample.length > 1_400_000',
    'binary.length > 1_000_000',
    '"/v1/identify"',
    'noMatchCount === 2 ? "passed" : "inconclusive"',
    'p_status: "inconclusive"',
    'raw.length > 3_000_000'
  ]) {
    if (!worker.includes(required)) throw new Error("ACRCloud identification guard missing: " + required);
  }
});

Deno.test("ACRCloud matching never treats a fingerprint as a legal claim", async () => {
  const worker = await Deno.readTextFile(new URL("../supabase/functions/copyright-media-worker/index.ts", import.meta.url));
  if (!worker.includes("A reference recording was identified. The video is published with a copyright review badge; monetization is excluded pending rights review. A fingerprint match alone is not a legal claim.")) {
    throw new Error("Copyright match must remain a review signal, not an automatic legal conclusion");
  }
});
