# New Star deferred media copyright worker

## Deferred feed-threshold behavior

The database queues a media fingerprint scan only after 200 distinct accounts have actually recorded a Short Feed or Long Feed impression for that video. Upload and playback do not wait for the scan. Monetization is held only for that video until a conclusive no-match result is saved. A match sets that video's copyright review status and keeps that video's monetization excluded; other videos from the same creator are unaffected.

Mux videos use an on-demand audio-only static rendition. The signed bridge creates it only after the 200-viewer threshold is reached, polls until it is ready, and returns a short-lived signed audio URL to the trusted worker. The worker downloads only the audio rendition and extracts two non-overlapping samples. Cloudflare videos continue to use the audio-only Stream download endpoint.

Mux static audio renditions can incur additional provider processing, storage, and delivery charges. They are generated only for videos that cross the 200-distinct-viewer threshold, not at upload time. Production rollout should be approved with the account's Mux billing plan in mind.

## Current server-side contract

The Supabase Edge Function `copyright-media-worker` is the authenticated queue/callback bridge:

- `POST /functions/v1/copyright-media-worker`
- Requires `COPYRIGHT_MEDIA_WORKER_SECRET` in Supabase Edge Function secrets.
- Every request is signed with HMAC-SHA256 over `<unix-seconds>.<exact-raw-request-body>`.
- Headers: `x-newstar-timestamp` and lowercase-hex `x-newstar-signature`.
- Timestamps must be within five minutes.
- The endpoint has JWT verification disabled because it performs its own HMAC authentication. Never call it from the Android app or browser.

## Claim jobs

Sign and send:

```json
{"action":"claim","limit":5}
```

The response contains `job_id`, `video_id`, `user_id`, `stream_video_id`, and `attempt`. Claiming is atomic using `FOR UPDATE SKIP LOCKED`; stale jobs can be reclaimed after 20 minutes. Attempts are capped at five. Jobs that reach the retry limit are finalized as `failed` on the next claim cycle; an active fifth attempt is allowed to finish, while a fifth attempt stuck in `scanning` is finalized only after its 20-minute lease expires. Finalized rows carry a `terminal: true` result marker, so later queue polls do not repeatedly rewrite them. Their videos remain private. Every claimed job includes an incrementing `attempt` value. The worker must send that value with heartbeat, identify, and complete actions. SQL checks the attempt against the current claim, so an expired worker cannot refresh or complete a job after another worker has reclaimed it. The heartbeat RPC refreshes `updated_at` only while the same attempt is still `scanning`; the SQL functions are restricted to `service_role`.

## Required worker processing

A trusted server worker still needs to perform these steps:

1. Use a least-privilege Cloudflare Stream token to request the audio-only download resource for the claimed `stream_video_id`. Cloudflare audio download generation must be enabled for the account/video; a ready-to-stream playback URL is not an authorized download.
2. Download only that claimed video's audio resource, validate every HTTPS redirect, enforce the 1 GB download cap, and delete temporary media after processing.
3. Use FFprobe to validate duration (maximum three hours), then FFmpeg to extract two non-overlapping audio samples: 3 seconds for short clips, 6 seconds for medium clips, and 12 seconds for longer videos. Keep the samples separated so an intro-only sample cannot clear an entire video.
4. Submit valid audio samples to the configured ACRCloud identify endpoint using its official credentials.
5. Report `passed` only for a successful provider response that explicitly means no reference match. Report `match_found` for an identified reference, `inconclusive` for uncertain results, and `failed` for retryable infrastructure failures. A no-match is not legal clearance.

## Identify audio with ACRCloud

The signed `identify` action accepts exactly two base64-encoded audio samples from a trusted media extraction worker:

```json
{
  "action": "identify",
  "job_id": "<claimed job UUID>",
  "video_id": "<video UUID>",
  "stream_video_id": "<Cloudflare Stream ID>",
  "attempt": 1,
  "samples": ["<base64 sample one>", "<base64 sample two>"]
}
```

Each decoded sample must be between 16 KB and 1 MB. The request body is capped at 3 MB. The function signs each official ACRCloud `POST /v1/identify` request using the server-side access key and HMAC-SHA1 signature scheme. It never returns provider secrets. ACRCloud's explicit no-result response must be returned for both samples before the job can become `passed`. A recognized track becomes `match_found`; provider errors or uncertain responses become `inconclusive` and remain private.

## Complete a job

Send a signed request such as:

```json
{
  "action":"complete",
  "job_id":"<claimed job UUID>",
  "video_id":"<video UUID>",
  "stream_video_id":"<Cloudflare Stream ID>",
  "attempt":1,
  "provider_event_id":"<unique worker result ID>",
  "status":"passed",
  "matches":[]
}
```

For `match_found`, include only concise title/artist/ISRC/score metadata. A fingerprint match alone is not a legal claim. Matching, inconclusive, and failed videos remain private for review. A passed no-match scan restores the video's saved visibility through one atomic SQL transaction, while the creator's rights declaration remains required.

## Scheduled worker setup

The repository includes `.github/workflows/copyright-media-worker-run.yml`. GitHub scheduled workflows run from the repository's default branch, so this workflow becomes automatic only after the branch is merged there. It polls every five minutes, runs FFmpeg on a trusted hosted runner, and exits after the queue has been idle for three minutes.

Before enabling it, add a GitHub Actions repository secret named `COPYRIGHT_MEDIA_WORKER_SECRET` with the exact same value configured as the Supabase Edge Function secret. Do not paste that value into chat or commit it. Optional Cloudflare secrets are `CLOUDFLARE_ACCOUNT_ID` and `CLOUDFLARE_STREAM_TOKEN`; Mux API and signing credentials, plus ACRCloud credentials, remain server-side in Supabase.

The worker is not active just because its workflow file exists. Confirm the secret is present, merge the workflow to the default branch, run one manual dispatch, and verify a test scan completes before enabling production queueing.

## Not yet live

Production and the feature branch are not yet in sync. The live Supabase project currently has the deferred-upload copyright guard, but its scan-job table and claim RPC do not yet include the Mux media-provider contract. The deployed `copyright-media-worker` is still version 20, and the deployed `video-url` function has not yet received the branch's non-blocking playback change. The new Mux audio rendition preparation action, 200-distinct-feed-viewer queue migration, and scheduled GitHub Actions worker exist only in this feature branch.

The production worker scheduler and the required `COPYRIGHT_MEDIA_WORKER_SECRET` / ACRCloud secrets have not been verified. The GitHub Actions worker workflow runs automatically only after it is merged into the repository's default branch, and it requires a repository secret named `COPYRIGHT_MEDIA_WORKER_SECRET` matching the Supabase Edge Function secret. Do not apply the new queue migration until the matching Edge Function and worker scheduler are ready. Otherwise, videos reaching 200 feed viewers could enter a pending scan state with monetization held and no worker available to complete the scan.

Mux audio-only static renditions can incur extra provider processing, storage, and delivery charges. The code requests them only after a video reaches 200 distinct feed viewers, but production activation should wait until the account's Mux billing impact is accepted. Do not mark the integration as live or claim that a real upload has passed the deferred scan until a controlled end-to-end test succeeds.

## Coordinated production rollout checklist

The claim-attempt contract is intentionally not backward-compatible with the old callback payload. Do not apply only the SQL migration or only the new Edge Function.

1. Pause the external worker scheduler/container so no new claims or callbacks are sent. Confirm the worker process is stopped; do not infer this from an empty queue.
2. Wait for any in-flight scan to finish, or deliberately let its lease expire. Check that there are no rows with `status = 'scanning'` before proceeding. If any remain, stop the rollout and investigate them.
3. Apply the branch migrations in timestamp order, including the heartbeat, claim-attempt fencing, and exhausted-job finalization migrations (`20261130015000`, `20261130016000`, and `20261130017000`), after confirming all earlier required queue migrations are present.
4. Deploy the matching `copyright-media-worker` Edge Function from the same branch revision. Verify the deployed function version and inspect logs for signature/attempt validation errors.
5. Run a controlled non-production claim/heartbeat/identify/complete test with a test video and confirm stale attempts are rejected.
6. Only after the bridge and database contracts are verified, resume the external worker scheduler and monitor job status, heartbeat age, retry counts, and private-video behavior.

Read-only preflight query (run before step 3):

```sql
select status, count(*) as jobs
from private.copyright_media_scan_jobs
group by status
order by status;

select id, status, attempts, updated_at
from private.copyright_media_scan_jobs
where status = 'scanning'
order by updated_at;
```

If the second query returns any rows, do not proceed until each active worker is drained or its lease is deliberately expired and the resulting job state is understood. Never delete scan jobs to make the preflight pass. Keep the existing playback policy unchanged during the rollout; do not activate the new threshold queue before the worker is ready. Do not resume workers until the database migration set, matching Edge Function, and scheduled worker are deployed and tested together.

Rollback is also coordinated: pause workers first, then restore a database/function pair with matching RPC signatures. Do not roll back only the Edge Function while the attempt-aware SQL functions are active.

## Trusted media worker implementation

The repository includes a standalone Python worker under `workers/copyright-media-worker/`:

- Uses the signed bridge to claim only queued jobs.
- Requests Cloudflare's audio-only download resource for the exact claimed Stream ID, polls the same audio-only endpoint until ready, and validates every HTTPS redirect target.
- Downloads with a 1 GB hard cap, extracts two separate mono 16 kHz samples using FFmpeg (3, 6, or 12 seconds each based on media duration), and submits them to the signed ACRCloud identify action.
- Uses a temporary directory per job so source audio and samples are removed after each run.
- Runs in a non-root, read-only Docker container with bounded CPU, memory, and temporary storage.
- Infrastructure errors are recorded as failed worker diagnostics, not fabricated copyright matches. The database caps automatic attempts at five.

Deployment files: `workers/copyright-media-worker/Dockerfile`, `docker-compose.yml`, `requirements.txt`, and `.env.example`.

This worker is source code only until it is deployed on trusted server infrastructure and configured with real secrets. Cloudflare audio download permission, ACRCloud credentials, and the bridge secret still require operator-side configuration. No public upload should be enabled based solely on the existence of this source.
