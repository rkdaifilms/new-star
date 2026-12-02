# New Star Coin Order Creation API Contract

**Status:** design contract only; not implemented or deployed.  
**Environment inspected:** read-only Supabase schema inspection on 2026-12-02.  
**Scope:** future native Coin purchase order creation. No checkout, charge, wallet credit, withdrawal, or provider call is enabled.

## Existing schema verified

### `public.coin_packages`
- `id` UUID primary key
- `code`, `coins`, `bonus_coins`
- `amount_minor` (positive integer in currency minor units)
- `currency` (3-character currency code)
- `country_code` (nullable)
- `channel` constrained to `web`, `android`, or `ios`
- `active` defaults to false
- Unique key: `(code, currency, channel)`

### `public.payment_orders`
- `id` UUID primary key; `user_id` references `auth.users`
- `package_id` references `coin_packages`
- `provider` currently allows `esewa`, `khalti`, `google_play`, `apple_iap`, `other`
- `product_type` includes `coin_package`
- `amount_minor`, `currency`, `coins`, `bonus_coins`
- `status` includes `pending`, `paid`, `failed`, `cancelled`, `refunded`, `review`
- `idempotency_key` is unique
- `provider_payload` defaults to an empty JSON object

The live catalogue and order tables were empty at inspection time. The USD package seed remains in draft PR #33 and is not live.

## Proposed endpoint

`POST /functions/v1/coin-order-create`

- Supabase Edge Function with JWT verification enabled.
- Require an authenticated Supabase user; derive `user_id` only from the verified JWT subject.
- Accept only `package_id` and a client-generated idempotency key. Do not accept price, currency, coin count, bonus count, owner ID, payment status, or provider reference from the client.
- Validate that the package exists, is active, has `channel = 'android'`, and is an allowed product for this purchase flow.
- Read amount, currency, coins and bonus coins from the package row on the server.
- Derive the provider from a server-side allowlist/configuration. Never trust a provider selected by an untrusted client.
- Create or return the same pending order for a repeated idempotency key belonging to the same authenticated user and same package. Reject reuse of that key for a different user/package.
- Persist no card, bank, wallet PIN, OTP, provider secret, or other payment credentials in the order.
- Return only the order ID, status, amount, currency, and package coin summary. Never return service-role credentials.

## Provider gate

At present no provider checkout adapter or verified merchant configuration exists. Therefore the endpoint must remain **disabled/unavailable** and return a stable `503 PAYMENT_PROVIDER_NOT_CONFIGURED` response until a separately reviewed provider adapter and approved merchant setup exist. It must not create a charge, redirect URL, QR payment, or payment intent in this state.

eSewa, Khalti, and Payoneer Checkout are separate provider products. Payoneer Checkout is not currently in the database provider allowlist; adding it requires a reviewed schema migration and verified product eligibility. Payoneer Mass Payouts is not a Coin purchase checkout product.

## Completion and wallet-credit boundary

- Android must never call `complete_coin_purchase` directly.
- A client redirect/callback is not proof of payment.
- Only an authenticated server-to-server provider verification or verified webhook may establish payment success.
- The server must verify order ownership, provider event authenticity, provider reference, amount, currency, and final provider status before calling the existing service-role-only completion function.
- Persist provider event IDs and enforce replay/idempotency protection.
- Never credit Coins twice; the existing completion function is the atomic wallet-credit boundary.
- Refunds/chargebacks require a separately designed reversal ledger flow; do not silently edit historical ledger rows.

## Required tests before implementation

1. Missing/invalid JWT is rejected.
2. A user cannot create an order for another user's identity.
3. Unknown, inactive, wrong-channel, or unsupported package is rejected.
4. Client-supplied price/coin/provider fields are ignored or rejected.
5. Same user + same package + same idempotency key returns the same order.
6. Same key with a different user or package is rejected.
7. Disabled provider returns 503 and creates no order/charge.
8. Invalid signature, wrong amount/currency, unknown order, duplicate event, replay, cancellation, refund, and mismatched owner never credit Coins.
9. Successful verified event credits once and only once.

## Release controls

- Keep checkout and wallet purchase UI disabled until the endpoint, provider adapter, webhook verification, refund handling, and sandbox tests are reviewed.
- Do not deploy this design document as a function; it is not executable code.
- Do not apply migrations or enable provider routes as part of this contract.
- Merchant onboarding, eligibility, KYC and real transfers must be handled by an authorized adult/legal business representative.
- This work does not modify Android upload/publish, video storage, live streaming, or payout execution.
