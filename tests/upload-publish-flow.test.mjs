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
