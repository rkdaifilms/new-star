# New Star — Appwrite to Backblaze B2 gateway

This is the Appwrite Function source for secure, authenticated media uploads to Backblaze B2's S3-compatible API.

## Required Appwrite Function secret variables

Set these in Appwrite Console → Functions → `new-star-b2-gateway` → Variables. Do not put them in Android, GitHub source, or chat.

- `SUPABASE_URL`
- `SUPABASE_ANON_KEY`
- `B2_ENDPOINT` (for example, the endpoint shown in the B2 bucket's details)
- `B2_REGION`
- `B2_BUCKET`
- `B2_KEY_ID`
- `B2_APPLICATION_KEY`

All seven variables must be configured before the function can connect. Use a B2 application key restricted to this bucket and the minimum required read/write capabilities.

## Routes

All POST routes require `Authorization: Bearer <Supabase access token>`.

- `GET /health` — reports whether server configuration is present (does not prove B2 access).
- `POST /upload-url` — creates a 15-minute presigned PUT URL for a single upload (up to the S3 single-PUT limit).
- `POST /multipart/create` — creates a multipart upload.
- `POST /multipart/part-url` — creates a presigned URL for one part.
- `POST /multipart/complete` — completes the upload using part numbers and ETags returned by B2.
- `POST /multipart/abort` — aborts an incomplete multipart upload.

Object keys are isolated by authenticated Supabase user ID under `videos/{userId}/` or `images/{userId}/`.

## Important integration notes

- This function is an upload gateway only. It does not implement video playback URLs, CDN delivery, transcoding, copyright scanning, or live streaming.
- The Android app must PUT bytes directly to each presigned URL and report progress. For multipart, upload parts (5 MiB minimum except the final part), preserve each response ETag, then call complete.
- The current native upload worker must be wired to these routes before end-to-end upload works.
- Keep Supabase Auth and Database as the source of identity and core app data. Appwrite is only the serverless gateway here.
- A deployment must be built and activated in Appwrite before it can run.
