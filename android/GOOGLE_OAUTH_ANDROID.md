# New Star Google OAuth configuration

## Verified Android signing identity

- Android application ID / package: `com.newstar.live`
- Verified CI installable APK SHA-1: `E5:61:55:A1:A3:FA:31:E2:57:41:27:EA:17:90:4A:A9:52:83:B6:06`
- Verified CI installable APK SHA-256: `F1:2D:2F:3E:6B:D6:08:89:78:CE:7B:6D:B8:9F:75:68:E0:95:57:FB:F4:08:07:92:88:8C:EB:8A:9F:28:C1:78`

These fingerprints were read from the actual APK produced by GitHub Actions run 2089 on 2026-12-06. The workflow also extracted the certificate from the signing keystore and verified that the APK's SHA-1 exactly matched it. For this CI APK, register package `com.newstar.live` with the SHA-1 above in the Google Auth Platform's Android OAuth client. Do not use the older F2 fingerprint from run 2079 for this CI-signed APK. A locally built APK signed with a different debug key, or a release APK signed with a different key, has a different fingerprint and needs its own matching Android OAuth client.

## Current OAuth client IDs

- Web OAuth Client ID (used as Credential Manager \`serverClientId\`): \`547321351758-rf4artjlkrq6t258h352uktf3bch44dk.apps.googleusercontent.com\`
- Android OAuth Client ID (registered for package + debug SHA-1): \`547321351758-dcu9jevcs9hgr1s97flv52dpv2fgj1d2.apps.googleusercontent.com\`

The Android client ID is not passed as \`serverClientId\`. Keep the Web client ID first and the Android client ID second in Supabase's Google provider allowed Client IDs.

## Supabase Auth provider

The repository's \`supabase/config.toml\` records both current client IDs in the required order for local Supabase CLI configuration. The Google client secret is intentionally read from \`SUPABASE_AUTH_EXTERNAL_GOOGLE_CLIENT_SECRET\` and is not stored in Git. The native Credential Manager flow requests an ID token for the Web client ID and passes the raw nonce to Supabase for SHA-256 nonce verification.

The hosted Supabase Dashboard settings are separate from this local file. The connected Supabase integration can inspect project health and Auth logs, but it does not expose the hosted Google-provider client-ID list for reading or updating. Confirm that Authentication → Sign In / Providers → Google contains the same two IDs, Web first, Android second, and that the Google Cloud Android OAuth client is configured with the exact package and SHA-1 above.
