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

const nativeFeedSurfacePolicy = await readFile(new URL("../android/app/src/main/java/com/newstar/live/NativeFeedSurfacePolicy.kt", import.meta.url), "utf8");

test("native feed records impressions only for the matching recommendation surface", () => {
  assert.match(native, /feedSurface = NativeFeedSurfacePolicy\\.resolve\\(feedMode, video\\.type\\)/);
  assert.match(nativeTracker, /if \\(!impressionRecorded && feedSurface in setOf\\("short_feed", "long_feed"\\)\\)/);
  assert.match(nativeTracker, /\\/rest\\/v1\\/rpc\\/record_video_feed_impression/);
  assert.match(nativeTracker, /\\.put\\("p_video_id", videoId\\)/);
  assert.match(nativeTracker, /\\.put\\("p_surface", feedSurface\\)/);
  assert.match(nativeTracker, /impressionRecorded = true/);
  assert.match(nativeFeedSurfacePolicy, /feedMode\\.equals\\("Following", ignoreCase = true\\)/);
  assert.match(nativeFeedSurfacePolicy, /feedMode\\.equals\\("Friends", ignoreCase = true\\)/);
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


const reachMigration = await readFile(new URL("../supabase/migrations/20261130180000_expand_video_distribution_reach_ladder.sql", import.meta.url), "utf8");
const fairRefillMigration = await readFile(new URL("../supabase/migrations/20261130183000_fair_video_distribution_cohort_refill.sql", import.meta.url), "utf8");

test("distribution reach ladder contains the requested milestones through one trillion", () => {
  for (const target of [
    "200::bigint", "500", "1000", "2000", "5000", "10000", "15000", "20000",
    "40000", "50000", "100000", "150000", "200000", "1000000",
    "1000000000", "1000000000000"
  ]) assert.ok(reachMigration.includes(target), "Missing reach milestone " + target);
  assert.match(reachMigration, /p_current_target \* 2/);
  assert.match(reachMigration, /9223372036854775807/);
  assert.match(reachMigration, /v_completion_rate>=0\.50 and v_like_rate>=0\.10 and v_comment_rate>=0\.10/);
});

test("cohort refill rotates fairly instead of starving videos beyond the first batch", () => {
  assert.match(fairRefillMigration, /video_distribution_state_refill_idx/);
  assert.match(fairRefillMigration, /set updated_at = now\(\)\s+where video_id = p_video_id/);
  assert.match(fairRefillMigration, /order by ds\.updated_at asc, v\.created_at asc\s+limit 100/);
  assert.match(fairRefillMigration, /last_sign_in_at >= now\(\) - interval '30 days'/);
  assert.match(fairRefillMigration, /not exists \(\s*select 1 from private\.video_distribution_recipients prior/);
});


const recoveryMigration = await readFile(new URL("../supabase/migrations/20261130184000_recover_dormant_distribution_recipients.sql", import.meta.url), "utf8");

test("dormant pending recipients expire and can recover when that viewer returns", () => {
  assert.match(recoveryMigration, /status = 'expired'/);
  assert.match(recoveryMigration, /queued_at < now\(\) - interval '7 days'/);
  assert.match(recoveryMigration, /status = 'pending', queued_at = now\(\)/);
  assert.match(recoveryMigration, /r\.recipient_id = v_viewer/);
  assert.match(recoveryMigration, /r\.status = 'expired'/);
  assert.match(recoveryMigration, /status in \('pending','delivered','expired'\)/);
  assert.match(recoveryMigration, /r\.status = 'pending'/);
});


const androidManifest = await readFile(new URL("../android/app/src/main/AndroidManifest.xml", import.meta.url), "utf8");
const androidMain = await readFile(new URL("../android/app/src/main/java/com/newstar/live/MainActivity.kt", import.meta.url), "utf8");

test("native Android share and referral navigation do not depend on website hosting", () => {
  assert.doesNotMatch(androidManifest, /vercel|netlify/i);
  assert.doesNotMatch(androidMain, /new-star-delta\.vercel\.app|netlify\.app/i);
  assert.match(androidManifest, /android:scheme="com\.newstar\.live" android:host="video"/);
  assert.match(androidManifest, /android:scheme="com\.newstar\.live" android:host="live"/);
  assert.match(androidManifest, /android:scheme="com\.newstar\.live" android:host="referral"/);
  assert.match(androidMain, /Uri\.Builder\(\)\.scheme\("com\.newstar\.live"\)\.authority\("video"\)/);
  assert.match(androidMain, /uri\.host\.equals\("referral", ignoreCase = true\)/);
});
