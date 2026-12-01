# New Star — AdMob compliance implementation plan

Status: **SDK dependencies and UMP consent flow added on the feature branch; production ad serving is still disabled and unverified.** This document is an engineering checklist, not a Google approval or compliance certificate.

## Non-negotiable traffic rules

- Never block, cap, or invalidate users solely because they share a public IP address, Wi-Fi router, household, school, office, hostel, carrier NAT, or VPN.
- Keep video-view accounting separate from ad-request, ad-impression, and ad-click accounting. A video view is not an ad impression and must never be converted into one.
- Do not reward, request, prompt, or pressure users to click ads. Never place ads where taps can be mistaken for feed controls, navigation, Like, Comment, Share, Follow, or playback controls.
- Never generate ad impressions or clicks from bots, scripts, automated playback, hidden views, forced refreshes, or repeated reload loops.
- Do not let creators, staff, developers, testers, or family members click live production ads. Use Google's test ads/test devices during development.
- Do not promise a payment for every video view or every ad request. Revenue is based on Google's finalized eligible ad activity and is subject to invalid-traffic adjustments.

## Implementation status (2026-12-02)

- Added Google Mobile Ads Next-Gen Android SDK `1.7.0` and UMP SDK `4.0.0` dependencies.
- Added an app-ID manifest placeholder with Google's documented sample App ID as the development default. A real publisher App ID must be supplied through the `ADMOB_APP_ID` Gradle property or environment variable before production.
- Added UMP consent-information refresh on every app launch, required consent-form presentation, and a visible `Ad privacy` entry point only when UMP says it is required.
- Updated the privacy-policy advertising disclosure.
- No banner/native/interstitial/rewarded ad placements or production ad requests are enabled yet. The app does not initialize the ads SDK or load ads until real publisher configuration and age/privacy review are complete.
- Android compilation and emulator verification are pending CI; adding dependencies is not proof of a successful build.

## Required Android implementation before production ads

1. Register the real Android app in the publisher's AdMob account and obtain the AdMob App ID and the required ad-unit IDs.
2. Add the Google Mobile Ads SDK and Google's User Messaging Platform (UMP) SDK.
3. On every app launch, refresh UMP consent information, display any required privacy message, and request ads only when UMP reports canRequestAds().
4. If UMP reports that a privacy-options entry point is required, expose a visible, usable privacy-options control in the app and wire it to the UMP privacy form.
5. Configure the privacy messages and regional consent requirements in the publisher's AdMob/Privacy & messaging account. Keep the public privacy policy accurate about advertising SDKs, device identifiers, data processing, and user choices.
6. Use Google's official test ad units/test devices until the app is configured and reviewed. Never ship sample IDs or test ad units as production configuration.
7. Keep ad placements separate from video controls and do not insert ads in ways that cause accidental clicks. Use only supported ad formats and their required presentation rules.
8. Ensure user-generated content moderation and report handling are active. Ads must not be placed against content that violates publisher restrictions.
9. Monitor AdMob Policy Center, estimated versus finalized earnings, ad serving limits, and invalid-traffic notices. Preserve app-side diagnostic events without storing ad-click manipulation data or trying to override Google's decisions.
10. Keep the app usable when ads are unavailable, consent is not granted, or an ad request fails. Never repeatedly retry in a tight loop.

## Shared Wi-Fi / multiple real users

A shared public IP is not proof of fraud. Different authenticated users on the same network must be allowed to use New Star normally. IP/network data may be used only as a weak, privacy-disclosed risk signal alongside independent evidence; it must not be the sole reason to block views, accounts, or ad requests.

## Reporting and audit separation

Record only operational diagnostics needed for reliability and policy monitoring, such as app version, ad format/placement identifier, request outcome/error category, consent state where permitted, and timestamp. Do not record ad clicks as a creator-reward event. Do not manufacture impression counts. Google's SDK/reporting remains the source of truth for billable ad impressions, clicks, invalid-traffic adjustments, and finalized revenue.

## Credentials and launch gate

- No production AdMob App ID or ad-unit IDs were supplied to the project at the time of this implementation.
- Do not enable production ad requests until the real IDs, UMP messages, privacy-options entry point, policy review, and test-device verification are complete.
- Keep all publisher account credentials private; never place service-account secrets or publisher credentials in the Android app or public repository.

## Official Google references

- AdMob invalid traffic: https://support.google.com/admob/answer/3342054
- Android UMP setup and consent flow: https://developers.google.com/admob/android/privacy
- Android Mobile Ads SDK setup: https://developers.google.com/admob/android/quick-start
- Ad serving limits: https://support.google.com/admob/answer/9493252

## Creator-facing monetization rules (New Star policy v1)

The Android Creator Monetization Hub now includes a persistent **Creator Monetization Rules** entry. It explains genuine audience requirements, invalid traffic and ad-click restrictions, original-content/copyright responsibilities, advertiser suitability, sponsorship disclosure, revenue uncertainty, enforcement, and the review/appeal route. Google policy links are included, and the UI explicitly says New Star's summary is not a replacement for Google's official policies or an approval guarantee.

The policy version is `newstar-creator-monetization-2026-12-v1`; a private acceptance table is prepared with RLS. However, New Star currently has no trusted 18+ age/identity verification provider wired into the app or database. For that reason, the UI is deliberately **read-only**: creators can always open and read the rules, but acceptance writes are disabled and the database grants no client insert/update permission. Do not treat a profile age, checkbox, or self-declaration as age verification. Do not enable acceptance or monetization application until a trusted verification flow and server-side acceptance RPC have been implemented and reviewed.

**Deployment gate:** the two new Supabase migrations are applied to the connected New Star project. This policy screen does not replace server-side monetization eligibility, moderation, enforcement, Google AdMob account configuration, or legal review. Existing server feature-access RPCs remain authoritative for unlocking monetization features.

## Trusted 18+ creator verification

The Creator Monetization Hub now has a third-party hosted age-verification entry point. New Star stores provider/session references and the final pass/fail state only; it does not store the identity document, selfie, date of birth, or extracted identity data. The provider webhook signature is checked before the account is marked approved.

Monetization policy acceptance and application submission are now server-gated on a trusted provider approval, verified email or phone, and the current policy version. A user-entered date of birth or client-side checkbox cannot unlock monetization.

Implementation and setup details: `docs/CREATOR_AGE_VERIFICATION.md`.

**External setup still required:** the connected Supabase project currently has none of the `YOTI_AGE_API_KEY` / `YOTI_AGE_SDK_ID` secrets configured. Until the adult platform owner/guardian completes provider onboarding and adds them as Edge Function secrets, starting a provider session remains safely disabled. Do not ask creators to send identity documents or provider credentials to New Star support/chat.
