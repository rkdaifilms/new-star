# New Star music copyright webhook bridge

## What this endpoint does

`POST /functions/v1/music-copyright-webhook` accepts a **trusted server-to-server event** from an approved provider adapter. It verifies an HMAC-SHA256 signature, rejects stale timestamps, matches the provider's track ID to a catalog entry, records a unique provider event receipt, and invokes the existing quarantine transaction.

A successfully processed notice:
- Revokes and disables the affected catalog track.
- Removes it from the approved music search/browse RPCs and saved music.
- Makes videos linked to that exact catalog track private pending audio replacement.
- Records the claim and audit event and notifies affected creators and the developer owner.

The endpoint does not fetch or trust arbitrary third-party claim URLs as proof. The evidence URL and claim data must be obtained by the trusted adapter from the provider's authenticated notice.

## Required server-side configuration

Set these Supabase Edge Function secrets outside source control:

- `MUSIC_COPYRIGHT_WEBHOOK_SECRET`: a high-entropy random shared secret known only to the adapter and this Edge Function.
- `MUSIC_COPYRIGHT_WEBHOOK_PROVIDERS`: comma-separated provider identifiers accepted by the adapter, matching `licensed_music_tracks.provider` (for example, `openverse` only if an actual signed provider adapter is configured).

Do not place either value in Android, web clients, GitHub source, logs, or user-visible configuration. The function is deployed with `verify_jwt=false` because it authenticates the provider adapter with its own HMAC signature instead of a user JWT.

## Request authentication

The adapter sends:

- `x-newstar-timestamp`: Unix timestamp in seconds (10 digits).
- `x-newstar-signature`: lowercase or uppercase hex HMAC-SHA256.

The signature is calculated over the exact raw request body:

```text
hex(HMAC_SHA256(secret, timestamp + "." + rawBody))
```

The timestamp must be within five minutes of server time. Send the original body bytes without reformatting after signing.

## JSON payload

```json
{
  "provider": "provider-id",
  "external_event_id": "provider-unique-event-id",
  "provider_track_id": "provider-track-id",
  "claim_reference": "provider-claim-or-notice-id",
  "claim_type": "rights_holder_notice",
  "evidence_url": "https://provider.example/verified/claim/123",
  "details": "Short verified notice summary"
}
```

Allowed `claim_type` values: `rights_holder_notice`, `platform_claim`, `license_conflict`, `other`.

## Adapter requirements before enabling a provider

1. Register the webhook URL with the provider using its official developer/rights-management portal.
2. Verify the provider's own signature, certificate, or authenticated delivery at the adapter boundary.
3. Resolve the notice to a real provider track ID and an authenticated evidence page.
4. Transform the provider event into the payload above and sign it with the New Star bridge secret.
5. Retry 5xx/temporary failures with the same `external_event_id`; duplicate successful deliveries are idempotent.
6. Keep a delivery audit log without storing secrets or unnecessary personal data.

Do not add a provider to `MUSIC_COPYRIGHT_WEBHOOK_PROVIDERS` until its official notification integration and adapter have been tested end-to-end. Merely setting a provider name does not create a connection to that provider.

## Current boundary

The New Star endpoint and quarantine workflow are implemented. Provider-specific webhook registration, authentication adapters, credentials, and live end-to-end delivery tests are separate integrations and are not claimed to be active by this endpoint alone. If a music source has no official claim notification API, keep manual evidence reporting and periodic rights review; do not invent a webhook feed.
