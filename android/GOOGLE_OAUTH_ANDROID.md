# New Star Google OAuth configuration

## Android OAuth client

- Android application ID / package: `com.newstar.live`
- Latest CI APK SHA-1 observed: `2A:17:CE:70:FB:CC:3E:AB:A8:38:04:DC:EA:1D:77:0B:B8:DB:8D:C2` (not yet confirmed stable across repeat builds; do not register until repeat-build verification succeeds).

After repeat-build verification succeeds, register the verified package and fingerprint in the Google Auth Platform as an Android OAuth client. The Android client ID itself is intentionally not hard-coded here; use the current Android OAuth client ID from the project's protected `GOOGLE_ANDROID_CLIENT_ID` GitHub Actions secret. Do not reuse the previously deleted Android client ID. A release APK signed with a separate upload/release key will have a different SHA-1 and must be registered separately.

## Client ID roles

- Android Credential Manager `serverClientId`: use the **Web** OAuth Client ID (`GOOGLE_WEB_CLIENT_ID`).
- Google Android OAuth client: package `com.newstar.live` plus the stable debug SHA-1 above.
- Supabase Google provider allowed Client IDs: Web Client ID first; add the current Android Client ID as a second comma-separated value when available.
- Never replace the Web Client ID in `GOOGLE_WEB_CLIENT_ID` with the Android Client ID.
- OAuth client IDs are identifiers, not client secrets. Do not commit any Google client secret, Supabase service-role key, or access token.

## Supabase Auth provider

The repository's `supabase/config.toml` records the Web OAuth Client ID for local Supabase CLI configuration. The Google client secret is intentionally read from `SUPABASE_AUTH_EXTERNAL_GOOGLE_CLIENT_SECRET` and is not stored in Git. The current native Credential Manager flow requests an ID token for the Web client ID and passes the raw nonce to Supabase for SHA-256 nonce verification.

For the hosted project, verify Authentication → Sign In / Providers → Google → Client IDs. Keep the Web Client ID first and add the current Android Client ID only if it is the newly created client. The connected Supabase integration can inspect project health but does not expose hosted Auth-provider configuration writes, so committing this file does not itself update the live Dashboard setting.
