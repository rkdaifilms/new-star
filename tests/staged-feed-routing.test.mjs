import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const html = await readFile(new URL("../index.html", import.meta.url), "utf8");
const native = await readFile(new URL("../android/app/src/main/java/com/newstar/live/MainActivity.kt", import.meta.url), "utf8");
const nativeTracker = await readFile(new URL("../android/app/src/main/java/com/newstar/live/NativeVideoWatchTracker.kt", import.meta.url), "utf8");
const cohortMigration = await readFile(new URL("../supabase/migrations/20261130170000_video_distribution_recipient_cohorts.sql", import.meta.url), "utf8");

test("home feed uses staged recommendation RPC, not an unrestricted table fallback", () => {
  const start = html.indexOf("async function loadFeed()");
  const end = html.indexOf("async function getFollowingIds()", start);
  assert.ok(start >= 0 && end > start, "loadFeed function exists");
  const body = html.slice(start, end);
  assert.match(body, /get_recommended_video_feed_v2/);
  assert.match(body, /p_search:\s*null/);
  assert.doesNotMatch(body, /loadDirectPublicFeed\s*\(/);
  assert.match(body, /if\s*\(rpcError\)\s*throw/);
});

test("feed impressions are recorded only after playback starts", () => {
  const start = html.indexOf("function renderVideo()");
  const end = html.indexOf("function ", start + 20);
  const body = html.slice(start, end > start ? end : undefined);
  assert.match(body, /player\.onplay\s*=\s*\(\)\s*=>/);
  assert.match(body, /record_video_feed_impression/);
  assert.match(body, /p_surface:\s*surface/);
  assert.match(body, /startWatchSession\(renderingId\)/);
  assert.doesNotMatch(body, /views_count\s*\+\+/);
});

test("native Android home feed uses the same staged RPC and never bypasses it", () => {
  const start = native.indexOf("suspend fun load(");
  const end = native.indexOf("suspend fun loadFollowing(", start);
  assert.ok(start >= 0 && end > start, "native feed loader exists");
  const body = native.slice(start, end);
  assert.match(body, /get_recommended_video_feed_v2/);
  assert.match(body, /p_search.*JSONObject\.NULL/);
  assert.doesNotMatch(body, /get_recommended_video_feed\(/);
  assert.doesNotMatch(body, /rest\/v1\/videos\?select=.*created_at\.desc/);
  assert.match(body, /Recommended feed response invalid/);
});

test("native feed records idempotent impressions only on actual feed playback", () => {
  assert.match(native, /feedSurface = "short_feed"/);
  assert.match(native, /feedSurface = "long_feed"/);
  assert.match(nativeTracker, /if \(!impressionRecorded && feedSurface in setOf\("short_feed", "long_feed"\)\)/);
  assert.match(nativeTracker, /\/rest\/v1\/rpc\/record_video_feed_impression/);
  assert.match(nativeTracker, /\.put\("p_video_id", videoId\)/);
  assert.match(nativeTracker, /\.put\("p_surface", feedSurface\)/);
  assert.match(nativeTracker, /impressionRecorded = true/);
});

test("web and native feeds prioritize assigned stage-cohort videos before ranked results", () => {
  const webStart = html.indexOf("async function loadFeed()");
  const webEnd = html.indexOf("async function getFollowingIds()", webStart);
  const webBody = html.slice(webStart, webEnd);
  assert.match(webBody, /get_video_distribution_cohort_feed/);
  assert.match(webBody, /\.\.\.cohortVideos,\.\.\.rankedVideos/);
  assert.match(webBody, /seenVideoIds/);
  assert.match(webBody, /legacyPortrait=!type&&Number\(v\?\.height\)>Number\(v\?\.width\)/);

  const nativeStart = native.indexOf("suspend fun load(");
  const nativeEnd = native.indexOf("suspend fun loadFollowing(", nativeStart);
  const nativeBody = native.slice(nativeStart, nativeEnd);
  assert.match(nativeBody, /get_video_distribution_cohort_feed/);
  assert.match(nativeBody, /orderedRows\.putIfAbsent/);
  assert.match(nativeBody, /orderedRows\.values\.take\(PAGE_SIZE\)/);
  assert.match(nativeBody, /legacyPortrait = rowType\.isBlank\(\)[\s\S]*row\.optInt\("height", 0\) > row\.optInt\("width", 0\)/);
});

test("recipient cohort migration uses unique eligible recipients and playback-confirmed delivery", () => {
  assert.match(cohortMigration, /create table if not exists private\.video_distribution_recipients/);
  assert.match(cohortMigration, /primary key \(video_id, stage_number, recipient_id\)/);
  assert.match(cohortMigration, /last_sign_in_at >= now\(\) - interval '30 days'/);
  assert.match(cohortMigration, /v\.video_type = 'short'/);
  assert.doesNotMatch(cohortMigration, /duration_seconds is not null then v\.duration_seconds <= 60/);
  assert.match(cohortMigration, /for update;\s*if not found then\s*return 0;/);
  assert.match(cohortMigration, /ds\.stage_reached_at is null/);
  assert.match(cohortMigration, /and ds\.status = 'active'\s+and ds\.stage_reached_at is null/);
  assert.match(cohortMigration, /email_confirmed_at is not null/);
  assert.match(cohortMigration, /public\.user_blocks/);
  assert.match(cohortMigration, /not exists \(\s*select 1 from private\.video_feed_impressions/);
  assert.match(cohortMigration, /after insert or update of stage_number on private\.video_distribution_state/);
  assert.match(cohortMigration, /get_video_distribution_cohort_feed/);
  assert.match(cohortMigration, /status = 'delivered'/);
  assert.match(cohortMigration, /after insert on private\.video_feed_impressions/);
  assert.match(cohortMigration, /Initialize staged state for public Shorts that existed before this migration/);
  assert.match(cohortMigration, /on conflict \(video_id\) do nothing/);
  assert.match(cohortMigration, /grant execute on function public\.get_video_distribution_cohort_feed.*to authenticated/);
  assert.match(cohortMigration, /revoke all on private\.video_distribution_recipients from anon, authenticated/);
  const refillStart = cohortMigration.indexOf("-- Refill incomplete cohorts when recently active users return to the app.");
  const refillEnd = cohortMigration.indexOf("  return query", refillStart);
  const refillQuery = cohortMigration.slice(refillStart, refillEnd);
  assert.match(refillQuery, /ds\.stage_reached_at is null/);
});

const explicitFormatMigration = await readFile(new URL("../supabase/migrations/20261130173000_respect_explicit_video_type_in_feed.sql", import.meta.url), "utf8");

test("explicit Long/Short selection takes priority over duration in both feed RPCs", () => {
  assert.equal((explicitFormatMigration.match(/when v\.video_type in \('short','long'\) then v\.video_type/g) || []).length, 5);
  assert.doesNotMatch(explicitFormatMigration, /duration_seconds\s+is\s+not\s+null\s+then\s+case\s+when\s+v\.duration_seconds\s*<=\s*60/i);
  assert.match(explicitFormatMigration, /create or replace function public\.get_recommended_video_feed_v2/i);
  assert.match(explicitFormatMigration, /create or replace function public\.record_video_feed_impression/i);
});
