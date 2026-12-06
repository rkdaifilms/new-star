# New Star Google OAuth configuration

## Verified Android signing identity

- Android application ID / package: \`com.newstar.live\`
- Verified debug APK SHA-1: \`F2:4F:3F:02:02:4E:F3:0D:F5:27:0E:62:AF:B3:47:A8:6F:D0:4A:F4\`
- Verified debug APK SHA-256: \`40:C6:58:68:DE:23:68:4E:60:A1:F4:89:F0:53:C8:75:8E:E4:3A:72:5B:2B:80:D0:C5:19:C3:B7:A6:07:FE:0A\`

The values above were read from the verified installable APK produced by GitHub Actions run 2079 on 2026-12-06. The workflow created and cached this debug keystore during that run; subsequent builds on this branch should restore the same cached key. Register the package and SHA-1 as the Android OAuth client in the Google Auth Platform. A release APK signed with a separate upload/release key will have a different SHA-1 and must be registered separately.

## Current OAuth client IDs

- Web OAuth Client ID (used as Credential Manager \`serverClientId\`): \`547321351758-rf4artjlkrq6t258h352uktf3bch44dk.apps.googleusercontent.com\`
- Android OAuth Client ID (registered for package + debug SHA-1): \`547321351758-dcu9jevcs9hgr1s97flv52dpv2fgj1d2.apps.googleusercontent.com\`

The Android client ID is not passed as \`serverClientId\`. Keep the Web client ID first and the Android client ID second in Supabase's Google provider allowed Client IDs.

## Supabase Auth provider

The repository's \`supabase/config.toml\` records both current client IDs in the required order for local Supabase CLI configuration. The Google client secret is intentionally read from \`SUPABASE_AUTH_EXTERNAL_GOOGLE_CLIENT_SECRET\` and is not stored in Git. The native Credential Manager flow requests an ID token for the Web client ID and passes the raw nonce to Supabase for SHA-256 nonce verification.

The hosted Supabase Dashboard settings are separate from this local file. The connected Supabase integration can inspect project health and Auth logs, but it does not expose the hosted Google-provider client-ID list for reading or updating. Confirm that Authentication → Sign In / Providers → Google contains the same two IDs, Web first, Android second, and that the Google Cloud Android OAuth client is configured with the exact package and SHA-1 above.
