import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { Script } from "node:vm";

const html = readFileSync(new URL("../camera.html", import.meta.url), "utf8");
const inlineScripts = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)]
  .map((match) => match[1])
  .filter((source) => source.trim().length > 0);

test("camera upload inline JavaScript parses", () => {
  assert.ok(inlineScripts.length > 0, "camera.html should contain its application script");
  for (const source of inlineScripts) new Script(source);
});

test("creator metadata is visible on the editor screen, not a second publish page", () => {
  assert.match(html, /id="publishPanel" class="card"/);
  assert.match(html, /id="videoTitle"/);
  assert.match(html, /id="videoDescription"/);
  assert.doesNotMatch(html, /id="saveEditsButton"/);
  assert.doesNotMatch(html, /id="backToPreviewButton"/);
});

test("long and short output formats are explicit and validated", () => {
  assert.match(html, /id="videoFormat"/);
  assert.match(html, /value="long">Long Video · 16:9/);
  assert.match(html, /value="short">Short Video · 9:16/);
  assert.match(html, /mediaInfo\.duration>60\.05/);
  assert.match(html, /aspectRatioSetting=videoFormat==="short"\?"9:16":"16:9"/);
  assert.match(html, /video_type:videoType/);
});

test("copyright fingerprinting runs automatically without a creator-facing panel", () => {
  assert.match(html, /runAutomaticCopyrightScan\(fileForCopyrightScan\)/);
  assert.match(html, /db\.functions\.invoke\("copyright-scan"/);
  assert.match(html, /rights_attested: true/);
  assert.match(html, /copyright_scan_id:copyrightResult\?\.scan_session_id/);
  assert.match(html, /effectiveVisibility = copyrightPublishAllowed \? visibility : "private"/);
  assert.match(html, /\["no_match", "match_found"\]/);
  assert.match(html, /hasFingerprintMatch \? "quarantined"/);
});

test("manual copyright panel and dead manual check are not exposed", () => {
  assert.doesNotMatch(html, /id="copyrightPanel"/);
  assert.doesNotMatch(html, /id="copyrightButton"/);
});

const nativeScreens = readFileSync(new URL("../android/app/src/main/java/com/newstar/live/NativeScreens.kt", import.meta.url), "utf8");
const muxFunction = readFileSync(new URL("../supabase/functions/mux-video/index.ts", import.meta.url), "utf8");
const muxChunkUploader = readFileSync(new URL("../android/app/src/main/java/com/newstar/live/NativeMuxChunkUploader.kt", import.meta.url), "utf8");
const musicPicker = readFileSync(new URL("../android/app/src/main/java/com/newstar/live/NativeLicensedMusicCatalog.kt", import.meta.url), "utf8");
const musicMigration = readFileSync(new URL("../supabase/migrations/20261130160000_rank_music_by_current_country.sql", import.meta.url), "utf8");
const tusProxy = readFileSync(new URL("../supabase/functions/cloudflare-tus-proxy/index.ts", import.meta.url), "utf8");
const liveFunction = readFileSync(new URL("../supabase/functions/cloudflare-live/index.ts", import.meta.url), "utf8");
test("Mux health reports which server credentials are missing before calling the provider", () => {
  assert.match(muxFunction, /const tokenIdConfigured = Boolean\(Deno\.env\.get\("MUX_TOKEN_ID"\)/);
  assert.match(muxFunction, /const tokenSecretConfigured = Boolean\(Deno\.env\.get\("MUX_TOKEN_SECRET"\)/);
  assert.match(muxFunction, /api: "not_configured"/);
  assert.match(muxFunction, /required_secrets:/);
  assert.ok(muxFunction.includes("}, 200, headers);"));
  assert.ok(nativeScreens.includes('JSONObject().put("action", "health")'));
  assert.match(nativeScreens, /वीडियो फ़ाइल अभी फोन से कॉपी या अपलोड नहीं की गई/);
  assert.match(muxFunction, /await muxRequest\("\/video\/v1\/uploads", "POST"/);
  assert.match(muxFunction, /diagnostic_upload_cancelled/);
  assert.match(muxFunction, /direct_upload_permission: true/);
  assert.match(muxFunction, /playback_ready/);
  assert.match(muxFunction, /MUX_SIGNING_PRIVATE_KEY/);
});


test("native Android upload survives gallery providers without persistable URI grants", () => {
  assert.match(nativeScreens, /takePersistableUriPermission/);
  assert.match(nativeScreens, /video-upload-source/);
  assert.match(nativeScreens, /Uri\.fromFile\(copy\)/);
  assert.match(nativeScreens, /fileUriSize/);
});

test("native Android video upload uses Mux resumable PUT chunks with Content-Range", () => {
  assert.ok(nativeScreens.includes("NativeMuxChunkUploader.upload"));
  assert.match(muxChunkUploader, /\.put\(body\)/);
  assert.match(muxChunkUploader, /Content-Range/);
  assert.match(muxChunkUploader, /bytes \$start-\$endInclusive\/\$total/);
  assert.ok(muxChunkUploader.includes("isSuccessfulChunkResponse(response.code)"));
  assert.ok(muxChunkUploader.includes("status in setOf(200, 201, 202, 204, 308)"));
  assert.match(nativeScreens, /"action", "create-upload"/);
  assert.match(nativeScreens, /"action", "upload-status"/);
  assert.match(nativeScreens, /video_provider", "mux"/);
  assert.match(nativeScreens, /video-url/);
  assert.ok(!nativeScreens.includes("NativeMuxTusUploader"));
  assert.ok(!muxChunkUploader.includes("Tus-Resumable"));
  assert.ok(!muxChunkUploader.includes("Upload-Offset"));
  const gradle = readFileSync(new URL("../android/app/build.gradle.kts", import.meta.url), "utf8");
  assert.ok(!gradle.includes("com.mux.video:upload"));
  assert.doesNotMatch(nativeScreens, /cloudflare-tus-proxy/);
});
test("native music picker is a minimal country-aware search with no decorative catalog controls", () => {
  assert.ok(musicPicker.includes('placeholder = { Text("Search music") }'));
  assert.match(musicPicker, /resolveMusicCountryCode/);
  assert.doesNotMatch(musicPicker, /Comedy|Funny|Meme|New Releases|Global Music Search|Free audio discovery/);
  assert.match(musicMigration, /territory_codes/);
  assert.ok(musicMigration.includes("case when upper(coalesce(t.country_code"));
  assert.ok(musicMigration.includes("p.country = any"));
});

test("native creator profile keeps video type filters compact", () => {
  assert.match(nativeScreens, /Text\("Videos"/);
  assert.match(nativeScreens, /"All Videos" to "All", "Short Videos" to "Shorts", "Long Videos" to "Long"/);
});


test("native Android upload has no arbitrary GiB file-size cap while duration rules remain explicit", () => {
  const policy = readFileSync(new URL("../android/app/src/main/java/com/newstar/live/NativeVideoUploadPolicy.kt", import.meta.url), "utf8");
  assert.doesNotMatch(policy, /MAX_VIDEO_BYTES|5 GiB/);
  assert.match(policy, /require\(sizeBytes > 0L\)/);
  assert.ok(policy.includes("MAX_VIDEO_DURATION_SECONDS = 10 * 60"));
  assert.ok(policy.includes("MAX_CAMERA_RECORDING_DURATION_SECONDS = 10 * 60"));
  assert.ok(policy.includes("MAX_SHORT_DURATION_SECONDS = 3 * 60"));
  assert.ok(muxFunction.includes("if (!Number.isSafeInteger(size) || size < 1)"));
  assert.doesNotMatch(muxFunction, /MAX_VIDEO_BYTES|5 GiB/);
  assert.doesNotMatch(nativeScreens, /5 GiB|5L \\* 1024 \\* 1024 \\* 1024/);
  assert.ok(nativeScreens.includes("A provider fallback already created a durable app-private file."));
  assert.ok(muxChunkUploader.includes("CHUNK_BYTES = 8L * 1024L * 1024L"));
  assert.match(muxChunkUploader, /callTimeout\(10, TimeUnit\.MINUTES\)/);
  assert.match(muxChunkUploader, /onBytesUploaded\(offset\)/);
  assert.ok(muxFunction.includes("MAX_VIDEO_SECONDS = 10 * 60"));
});

test("native publish stays disabled while a gallery video is being prepared", () => {
  assert.match(nativeScreens, /var preparingSelection by remember \{ mutableStateOf\(false\) \}/);
  assert.match(nativeScreens, /selected != null && !preparingSelection && !uploading/);
  assert.match(nativeScreens, /finally \{\s*preparingSelection = false/);
});


test("camera LIVE and Gaming LIVE use the same normalized Cloudflare Stream credentials as TUS uploads", () => {
  assert.match(liveFunction, /Deno\.env\.get\("CLOUDFLARE_ACCOUNT_ID"\)\?\.trim\(\)/);
  assert.match(liveFunction, /Deno\.env\.get\("CLOUDFLARE_STREAM_TOKEN"[\s\S]*?\.replace\(\/\^Bearer\\s\+\/i, ""\)/);
  assert.match(liveFunction, /const authFailure = response\.status === 401 \|\| response\.status === 403/);
  assert.match(liveFunction, /Stream Write permission/);
  assert.match(liveFunction, /room_type: roomType/);
  assert.match(liveFunction, /const streamMode = roomType === "gaming" \? "screen" : "camera"/);
});
