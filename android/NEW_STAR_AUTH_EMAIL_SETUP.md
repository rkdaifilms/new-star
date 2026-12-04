# New Star — Supabase Auth Email Setup

This checklist is required before public creator signup and password recovery can be considered production-ready.

## 1. Keep email confirmation enabled

In Supabase Dashboard, open **Authentication → Sign In / Providers → Email** and keep email confirmations enabled. Do not disable confirmation to bypass the built-in email limit; that would allow an unverified address to be treated as confirmed.

## 2. Configure a transactional email provider

1. Choose a transactional email provider that supports SMTP (for example, a provider such as Amazon SES or SendGrid).
2. Verify a sending domain that New Star is authorized to use.
3. Publish the provider's required SPF and DKIM DNS records; configure DMARC as appropriate.
4. In **Authentication → Emails → SMTP Settings**, enable custom SMTP and enter the provider's SMTP host, port, username, password, and sender address.
5. Keep SMTP credentials only in the Supabase Dashboard/provider secret store. Never put them in Android source, Git, or chat.

The provider's plan, sender-domain reputation, and sending policy determine actual throughput and deliverability. Custom SMTP does not mean unlimited sending.

## 3. Configure six-digit OTP templates

In **Authentication → Emails → Templates**, configure both the confirmation and recovery templates to display the OTP token, not only a confirmation URL.

Example confirmation email body:

```html
<h2>Verify your New Star email</h2>
<p>Your New Star verification code is:</p>
<p style="font-size: 28px; font-weight: bold;">{{ .Token }}</p>
<p>This code is valid for a limited time. Do not share it with anyone.</p>
```

Use the same token-based approach for the **Reset Password** template, with wording that clearly identifies it as a password-reset code. Keep the configured OTP expiry reasonable (for example, five to ten minutes if supported by the project's security policy).

## 4. Review Supabase Auth rate limits

Open **Authentication → Rate Limits** after custom SMTP is enabled.

- Supabase documents a default custom-SMTP email limit of 30 new users per hour. Increase it only to a value supported by the email provider and the project's plan.
- The email OTP endpoint has its own aggregate limit (documented default: 360 OTP requests per hour) and a per-address resend cooldown (documented default: 60 seconds). Review these separately.
- Signup and recovery request cooldowns also apply. Do not remove abuse protection simply to increase throughput.
- For a large launch, coordinate a capacity increase with both Supabase and the email provider in advance.

Limits and dashboard labels can change; verify the current values in the live project before launch.

## 5. Validate before release

Use a staging project and test:

- New email + password signup → confirmation OTP arrives → OTP verifies → password login succeeds.
- Wrong, expired, and already-used OTPs are rejected.
- Resend cooldown and rate-limit messages are understandable.
- Forgot Password → recovery OTP arrives → OTP verifies → new password saves → new password login succeeds.
- Unknown email recovery requests do not reveal whether an account exists.
- Delivery is checked in provider logs, including bounces, spam complaints, throttling, and retry behavior.

Run a staged load test with provider-approved test recipients before increasing production limits. Do not send bulk test email to real users.

## 6. New Star Android implementation notes

The native Android client calls Supabase Auth endpoints for signup, resend, OTP verification, password recovery, password sign-in, and password update. The email templates and SMTP transport are server-side Supabase settings; they cannot be safely configured by embedding provider credentials in the APK.

The app must never ask a creator to share their password or OTP with support staff.