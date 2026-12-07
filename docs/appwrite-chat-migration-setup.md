# New Star Appwrite Inbox migration contract

This document defines the Appwrite-side contract for migrating only direct-message data.
Supabase Auth remains the identity provider. Supabase profiles, followers, follow requests,
notifications, wallet, gifts, payments, video, and live-room data remain in Supabase.

## Existing resources

- Project: `6b161cb9001f0ea319ad`
- Region endpoint: `https://sgp.cloud.appwrite.io/v1`
- Database: `new-star-assets`
- Existing table: `media_assets` (do not repurpose or rename it)
- Existing private storage bucket: `avatars` (do not make it public)

## Chat table to provision

Create a new table in database `new-star-assets`:

- Table ID: `chat_messages`
- Name: `New Star Chat Messages`
- Row security: enabled
- Table-level permissions: grant only `create` to authenticated users (`users`).
  Do not grant table-wide read, update, or delete access.

Create these columns:

| Column ID | Type | Required | Configuration |
|---|---|---:|---|
| `conversation_id` | string | yes | 36 chars |
| `sender_id` | string | yes | 36 chars |
| `recipient_id` | string | yes | 36 chars |
| `body` | string | yes | 2000 chars |
| `media_file_id` | string | no | 36 chars |
| `media_name` | string | no | 180 chars |
| `created_at` | datetime | yes | UTC ISO-8601 |
| `read_at` | datetime | no | UTC ISO-8601 |

Use Appwrite's system row ID as the message ID. Do not add a user-editable message ID.

Create indexes for:
- `conversation_id, created_at`
- `sender_id, created_at`
- `recipient_id, created_at`
- `sender_id, recipient_id, created_at`
- `recipient_id, read_at`

## Per-row access rules

Every message row must be created with row permissions:

- Read by `user:<sender_id>`
- Read by `user:<recipient_id>`
- Update by `user:<recipient_id>` only (for read status)

Do not grant public or all-authenticated-user read permissions. The app must verify the
signed-in Appwrite account ID matches the Supabase session user ID before any chat operation.

## Attachment rules

- Keep the bucket private and enable file security.
- Store only the Appwrite file ID in `media_file_id`; never store a public URL.
- Each attachment must be readable by the sender and recipient only.
- The sender may create the attachment; the recipient must not gain delete permission.
- Keep the current client-side 20 MiB attachment limit and MIME allowlist until a separately
  tested policy change is approved.
- If message-row creation fails after upload, delete the just-uploaded orphan file.

## Migration and cutover

1. Backfill old Supabase `messages` rows and their private media to Appwrite, preserving
   sender, recipient, conversation ID, creation time, read time, and attachment association.
2. Verify counts and sampled conversations per user pair before enabling Appwrite writes.
3. During the compatibility window, read both stores and merge by stable message identity.
4. Switch new message writes, read receipts, and message Realtime to Appwrite.
5. Keep the old Supabase rows and `message-media` bucket intact until rollback and data
   verification are complete.
6. Only after a separate verified cutover may old Supabase Chat storage/policies be retired.
   Never drop the `messages` table based only on the Inbox screen: inspect all database-side
   dependencies and other clients first.

## Current integration prerequisites

The existing Appwrite auth bridge is not automatically deployed by adding its source file.
It must be deployed as the Supabase Edge Function `appwrite-auth-bridge` with JWT verification
enabled, and the Supabase secret `APPWRITE_API_KEY` must be configured server-side. Never put
that key in Android source, the APK, or chat.

The current bridge key documented for `users.write` is only sufficient for Appwrite user
mapping and custom-token issuance. The chat table and indexes must be provisioned in the
Appwrite Console by a project administrator, or by a separately scoped server-side
provisioning workflow. Do not broaden the existing key's permissions unless that workflow
is deliberately implemented and reviewed.
