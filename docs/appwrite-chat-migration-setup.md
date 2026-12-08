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

## Provisioned chat tables

The following tables are created in database `new-star-assets`; do not repurpose `media_assets`.

- Table ID: `chat_messages`
- Name: `New Star Chat Messages`
- Row security: enabled
- Table-level permissions: **none**. Only the trusted Supabase Edge Function may create rows with its server API key. Do not grant table-wide read, create, update, or delete access to client users.

Provisioned columns:

| Column ID | Type | Required | Configuration |
|---|---|---:|---|
| `conversation_id` | string | yes | 36 chars |
| `sender_id` | string | yes | 36 chars |
| `recipient_id` | string | yes | 36 chars |
| `body` | string | yes | 2000 chars |
| `media_file_id` | string | no | 36 chars |
| `media_name` | string | no | 180 chars |
| `created_at` | datetime | yes | UTC ISO-8601 |
| `read_at` | datetime | no | Legacy/backfill compatibility; new read receipts use the separate table |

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
- No update or delete permission. Read receipts live in a separate table.

Do not grant public or all-authenticated-user read permissions. The app obtains a short-lived Appwrite custom-token session from the verified Supabase identity and verifies that the Appwrite account ID matches the Supabase session user ID before chat reads.

## Read receipts table

- Table ID: `chat_read_receipts`
- Row security: enabled
- Table-level permissions: none; the trusted receipt bridge writes rows.
- Columns: `message_id` (varchar 36, required), `conversation_id` (varchar 36, required),
  `sender_id` (varchar 36, required), `reader_id` (varchar 36, required),
  `read_at` (datetime, required).
- Indexes: unique `message_id`, plus `sender_id, conversation_id` and
  `reader_id, conversation_id`.
- Row permissions: read by `user:<sender_id>` and `user:<reader_id>`; no client update or
  delete permission. The server bridge verifies the authenticated reader is the original
  message recipient before upserting the receipt with the message ID as its row ID.

This keeps message bodies immutable. A recipient cannot edit a message just to set its
read status.

## Attachment rules

- Keep the bucket private and enable file security.
- Store only the Appwrite file ID in `media_file_id`; never store a public URL.
- Each attachment must be readable by the sender and recipient only.
- The sender may create the attachment; the recipient must not gain delete permission.
- Keep the current client-side 20 MiB attachment limit and MIME allowlist until a separately
  tested policy change is approved.
- The current Android attachment sender still uses the legacy private Supabase `message-media` bucket. Do not switch it to Appwrite until bucket CREATE permission, per-file sender/recipient ACLs, secure download/open, and orphan cleanup are implemented and tested.
- If message-row creation fails after an Appwrite attachment upload, delete the just-uploaded orphan file.

## Migration and cutover

Current rollout: new text messages, read receipts, and Chat Realtime use Appwrite; Inbox reads merge Appwrite rows with legacy Supabase rows. Attachments still use the private Supabase `message-media` bucket.

1. Backfill old Supabase `messages` rows and their private media to Appwrite, preserving
   sender, recipient, conversation ID, creation time, read time, and attachment association.
2. Verify counts and sampled conversations per user pair against the dual-read Inbox.
3. Keep the compatibility reads and old Supabase rows during the rollback window.
4. Migrate attachments only after Appwrite bucket creation, per-file ACLs, secure download/open,
   and orphan cleanup are implemented and tested.
5. Only after a separate verified cutover may old Supabase Chat storage/policies be retired.
   Never drop the `messages` table based only on the Inbox screen: inspect all database-side
   dependencies and other clients first.

## Current integration prerequisites

The Appwrite auth, message, and receipt bridges are currently deployed as Supabase Edge Functions with JWT verification enabled. If they are redeployed, retain JWT verification and configure the Supabase secret `APPWRITE_API_KEY` server-side. Never put that key in Android source, the APK, or chat.

The server-side `APPWRITE_API_KEY` used by the auth, message, and receipt bridges must have only these required scopes:
- `users.write` — create user identities and issue custom login tokens
- `rows.read` — verify a message recipient before issuing a read receipt
- `rows.write` — create chat messages and read receipts

Do not add `rows.delete`, broad database/table/column write scopes, or place this key in Android. The tables have no table-wide client permissions; every message row is readable only by its sender and recipient, and every receipt row is readable only by its sender and reader. Schema provisioning is performed separately in Appwrite Console.
