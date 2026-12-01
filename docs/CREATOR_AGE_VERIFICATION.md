# New Star creator 18+ age verification

## Design

New Star uses a hosted third-party age-check flow. The app never asks the creator to upload an identity document to New Star storage and does not persist a selfie, document image, date of birth, document number, or extracted identity attributes.

The current adapter is Yoti Age Verification using an **OVER 18** session with the **document scan** method only, passive liveness, and automatic authenticity checks. New Star stores only:
- creator account ID
- provider name and method
- provider session/reference IDs
- expiry timestamp
- provider notification ID and sequence number
- final state (pending / approved / rejected) and verification timestamps

The provider's signed notification is verified with Yoti's published RSA-PSS/SHA-256 public key. Duplicate/out-of-order notifications are ignored. The authenticated status endpoint can also retrieve the provider result directly.

Official provider documentation:
- https://developers.yoti.com/age-verification
- https://developers.yoti.com/age-verification-api
- https://developers.yoti.com/age-verification/notifications
- https://developers.yoti.com/age-verification/results

Yoti documents global age-verification methods and states that its document scan supports identity documents from 200+ countries and territories. Confirm that the exact document types and onboarding terms for the countries New Star serves are enabled on the contracted account before production use.

## Supabase Edge Function secrets

An adult platform owner/guardian must complete the provider's business onboarding and add these secrets in Supabase Edge Function secrets. Never commit or paste credentials into GitHub or chat.

- `YOTI_AGE_API_KEY` — provider API token
- `YOTI_AGE_SDK_ID` — provider SDK ID
- `NEWSTAR_PUBLIC_APP_URL` — optional HTTPS callback base URL; defaults to `https://new-star-delta.vercel.app`

The deployed functions are:
- `creator-age-verification` — JWT required; starts a session or returns current status.
- `creator-age-verification-webhook` — public endpoint; accepts only notifications with a valid provider signature.

## Monetization enforcement

- `get_creator_monetization_progress()` reports `age_18_plus_verified` only when the private verification record is approved, has a verified timestamp, and uses the trusted provider method.
- `accept_creator_monetization_policy()` records the current terms only after trusted 18+ verification.
- `apply_for_creator_monetization()` independently checks trusted 18+ verification, verified email/phone, policy acceptance, and performance thresholds.
- The Android Creator Monetization Hub shows provider status and offers the hosted flow. Under-18 creators are not eligible and must not try to access adult monetization.

## Production gate

The Edge Functions are deployed, but provider secrets are not configured in the connected Supabase project yet. Until an adult owner/guardian completes provider onboarding and adds the secrets, session creation intentionally returns `AGE_PROVIDER_NOT_CONFIGURED`. No creator is marked verified by a profile date, checkbox, manual client request, or unsigned callback.

Before production launch:
1. Complete provider onboarding and confirm document coverage for target countries.
2. Add the secrets listed above in Supabase.
3. Run a provider sandbox test with an adult test participant and a negative/under-age test case; never use a minor's real identity document for development.
4. Verify pass, fail, duplicate webhook, expired session, provider outage, and retry cases.
5. Confirm legal/privacy notices and the provider's data-processing terms for all launch regions.
6. Build and test the Android app after PR #18 is reviewed and merged.

This integration is an age gate, not a guarantee of legal compliance or Google AdMob approval.
