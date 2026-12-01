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

Deno.test("deferred copyright review never blocks video playback", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/video-url/index.ts", import.meta.url));
  for (const required of [
    'admin.schema("private")',
    '.from("copyright_media_scan_jobs")',
    'const scanPassed=true;',
    'visibility:scanJob.original_visibility'
  ]) {
    if (!source.includes(required)) throw new Error("Deferred video playback rule missing: " + required);
  }
  if (source.includes('if(scanJob&&!["passed","match_found"].includes(scanJob.status))')) {
    throw new Error("Pending copyright scans must not hide a published video");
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

Deno.test("Mux copyright scanning is queued after 200 distinct feed viewers and excludes only the video from monetization", async () => {
  const migration = await Deno.readTextFile(new URL("../supabase/migrations/20261201120000_mux_copyright_scan_after_200_feed_viewers.sql", import.meta.url));
  for (const required of [
    "media_provider text not null default 'cloudflare'",
    "private.enqueue_video_copyright_scan_after_initial_cohort",
    "count(distinct viewer_id)",
    "v_viewers < 200",
    "creator_monetization_excluded=true",
    "video_provider=v_job.media_provider",
    "p_status<>'passed'"
  ]) {
    if (!migration.includes(required)) throw new Error("Deferred Mux copyright queue guard missing: " + required);
  }
  const bridge = await Deno.readTextFile(new URL("../supabase/functions/copyright-media-worker/index.ts", import.meta.url));
  for (const required of [
    'body.action === "prepare-mux-audio"',
    'resolution: "audio-only"',
    'createMuxAudioToken(playback.id)',
    'https://stream.mux.com/'
  ]) {
    if (!bridge.includes(required)) throw new Error("Mux audio copyright bridge missing: " + required);
  }
});

Deno.test("three-minute Short format is consistent across feed views and monetization", async () => {
  const migration = await Deno.readTextFile(new URL("../supabase/migrations/20261201130000_align_three_minute_shorts_monetization.sql", import.meta.url));
  for (const required of [
    "v_declared_video_type",
    "v_declared_video_type=''short''",
    "v_declared_video_type=''long''",
    "coalesce(v_duration,0)<=180",
    "v_duration between 1 and 10800",
    "v.duration_seconds BETWEEN 1 AND 180",
    "update private.video_view_dedupe",
    "delete from private.creator_watch_daily",
  ]) {
    if (!migration.includes(required)) throw new Error("Three-minute Short monetization alignment missing: " + required);
  }
});
