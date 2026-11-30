import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const html = await readFile(new URL("../index.html", import.meta.url), "utf8");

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
