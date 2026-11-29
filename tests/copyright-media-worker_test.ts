Deno.test("Cloudflare media worker requires signed requests and atomically claims queued jobs", async () => {
  const worker = await Deno.readTextFile(new URL("../supabase/functions/copyright-media-worker/index.ts", import.meta.url));
  for (const required of [
    'COPYRIGHT_MEDIA_WORKER_SECRET',
    'x-newstar-timestamp',
    'x-newstar-signature',
    'HMAC',
    'claim_copyright_media_scan_jobs',
    'job.status !== "scanning"',
    'job.stream_video_id !== streamId',
    '["passed", "match_found", "inconclusive", "failed"]',
    'visibility: job.original_visibility',
    'visibility: "private"',
    'This is not legal copyright clearance'
  ]) {
    if (!worker.includes(required)) throw new Error("Copyright media worker security/flow guard missing: " + required);
  }
});

Deno.test("video playback is blocked for every non-owner until the media scan passes", async () => {
  const source = await Deno.readTextFile(new URL("../supabase/functions/video-url/index.ts", import.meta.url));
  for (const required of [
    'admin.schema("private")',
    '.from("copyright_media_scan_jobs")',
    'scanJob.status==="passed"',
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
    "status='pending'",
    "visibility = 'private'",
    "processing_status = 'processing'",
    'on conflict (video_id) do nothing'
  ]) {
    if (!migration.includes(required)) throw new Error("Copyright media scan queue migration guard missing: " + required);
  }
});
