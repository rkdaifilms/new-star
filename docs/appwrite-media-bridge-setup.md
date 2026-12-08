# Appwrite media bridge setup

This bridge keeps Supabase Auth as the source of identity and uses Appwrite only for auxiliary private media.

## Required Appwrite API key

Create a server API key in the Appwrite Console for project `New Star` with only this scope:

- `users.write` — required to create a mapped Appwrite user and issue a one-time custom token.

Do not add the key to Android, GitHub, source files, build config, or chat.

## Supabase Edge Function secret

In the Supabase Dashboard for project `uzsusgoetrkujmofxcmb`, open **Edge Functions → Secrets** and add:

- Name: `APPWRITE_API_KEY`
- Value: the Appwrite server API key created above.

The function also reads Supabase's built-in `SUPABASE_URL` and publishable/anon key environment variables. Do not create replacement values for those unless the project runtime does not provide them.

## Deploy

Deploy `supabase/functions/appwrite-auth-bridge/index.ts` as the Edge Function named `appwrite-auth-bridge` with JWT verification enabled.

The handler independently validates the incoming Supabase bearer token against Supabase Auth. It never accepts a user ID from the request body. It maps the verified Supabase UUID to the Appwrite user ID, creates the Appwrite user if missing, then creates a one-time custom token with a five-minute expiry.

## Current Android state

The Inbox now uses the existing OkHttp dependency for Appwrite REST authentication and Realtime. The Android SDK dependency and the old `uploadPrivateAsset` helper are not used. Appwrite media upload/download is not integrated yet; keep profile and chat attachments on their existing private Supabase paths until per-file ACLs, secure download/open, progress reporting, and orphan cleanup are implemented and tested.

## Safety boundaries

- Never return the Appwrite API key to a client.
- Do not turn the media bucket public.
- Do not upload creator videos, live streams, wallet data, payment records, or identity documents through this helper.
- The current Appwrite bucket limit is 50 MB per file; this limit does not change the existing 20 MiB Supabase Chat attachment policy.
- Do not switch existing Supabase profile/chat media reads to Appwrite until migration and rollback tests pass.
- Supabase remains the source of truth for accounts, profile rows, social graph, coins, gifts, wallets, payments, and live-room state.
