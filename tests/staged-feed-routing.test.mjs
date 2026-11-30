import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const html = await readFile(new URL("../index.html", import.meta.url), "utf8");
const native = await readFile(new URL("../android/app/src/main/java/com/newstar/live/MainActivity.kt", import.meta.url), "utf8");
const nativeTracker = await readFile(new URL("../android/app/src/main/java/com/newstar/live/NativeVideoWatchTracker.kt", import.meta.url), "utf8");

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
