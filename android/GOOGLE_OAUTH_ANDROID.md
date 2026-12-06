# New Star Google OAuth configuration

## Verified Android signing identity

- Android application ID / package: \`com.newstar.live\`
- Verified debug APK SHA-1: \`50:4E:17:87:76:C8:39:F1:35:A5:33:12:A5:1E:F4:2D:4F:95:F8:E6\`
- Verified debug APK SHA-256: \`52:06:F2:88:77:DF:DF:FD:10:10:C2:07:EE:D3:A8:61:BF:92:6D:23:11:5D:61:24:3D:B7:A6:E5:2D:6E:0A:84\`

The values above were checked against the installable APK produced by GitHub Actions on 2026-12-06. Register the package and SHA-1 as the Android OAuth client in the Google Auth Platform. A release APK signed with a separate upload/release key will have a different SHA-1 and must be registered separately.

## Current OAuth client IDs

- Web OAuth Client ID (used as Credential Manager \`serverClientId\`): \`547321351758-rf4artjlkrq6t258h352uktf3bch44dk.apps.googleusercontent.com\`
- Android OAuth Client ID (registered for package + debug SHA-1): \`547321351758-dcu9jevcs9hgr1s97flv52dpv2fgj1d2.apps.googleusercontent.com\`

The Android client ID is not passed as \`serverClientId\`. Keep the Web client ID first and the Android client ID second in Supabase's Google provider allowed Client IDs.

## Supabase Auth provider

The repository's \`supabase/config.toml\` records both current client IDs in the required order for local Supabase CLI configuration. The Google client secret is intentionally read from \`SUPABASE_AUTH_EXTERNAL_GOOGLE_CLIENT_SECRET\` and is not stored in Git. The native Credential Manager flow requests an ID token for the Web client ID and passes the raw nonce to Supabase for SHA-256 nonce verification.

The hosted Supabase Dashboard settings are separate from this local file. The connected Supabase integration can inspect project health and Auth logs, but it does not expose the hosted Google-provider client-ID list for reading or updating. Confirm that Authentication → Sign In / Providers → Google contains the same two IDs, Web first, Android second, and that the Google Cloud Android OAuth client is configured with the exact package and SHA-1 above.
