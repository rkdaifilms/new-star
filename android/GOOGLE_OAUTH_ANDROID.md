# New Star Google OAuth configuration

## Android OAuth client

- OAuth client name: New Star Android
- Android application ID / package: `com.newstar.live`
- Android OAuth client ID: `547321351758-ul4eo5ft3ul9t31qf3b6bht92at99l78.apps.googleusercontent.com`
- Debug APK SHA-1 currently verified: `F5:42:DE:AA:FE:AF:D8:18:59:03:98:EC:62:E1:1E:4D:14:44:17:62`

The SHA-1 above belongs to the previously built **debug APK**. If the APK is rebuilt with a different signing certificate, register that certificate's SHA-1 as another Android OAuth client fingerprint/client as appropriate. Do not assume this debug fingerprint is the release signing fingerprint.

## Client ID roles

- Android app's Credential Manager `serverClientId`: use the **Web** OAuth Client ID.
- Supabase Google provider allowed Client IDs: Web Client ID first, then Android Client ID, comma-separated.
- Never replace the Web Client ID in `GOOGLE_WEB_CLIENT_ID` with the Android Client ID.
- OAuth client IDs are identifiers, not client secrets. Do not commit any Google client secret, Supabase service-role key, or access token.

## Supabase Auth provider

The repository's `supabase/config.toml` records the Google provider's allowed Client IDs for local Supabase CLI configuration. The Google client secret is intentionally read from `SUPABASE_AUTH_EXTERNAL_GOOGLE_CLIENT_SECRET` and is not stored in Git.

For the hosted project, verify/update Authentication → Sign In / Providers → Google → Client IDs with the same comma-separated value (Web first, Android second). The connected Supabase integration used for this change does not expose hosted Auth-provider configuration writes, so committing this file does not itself update the live Dashboard setting.
