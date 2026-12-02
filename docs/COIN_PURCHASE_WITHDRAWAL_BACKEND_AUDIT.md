# New Star Coin Purchase and Creator Withdrawal Backend Audit

**Audit date:** 2026-12-02  
**Environment:** read-only inspection of the linked Supabase project.  
**Scope:** wallet, coin packages, payment orders, withdrawal requests, RLS, grants, and the existing coin-credit function.  
**Explicit exclusions:** no live payment, payout, transfer, provider onboarding, credential handling, or Upload/Publish changes.

## Live data snapshot

The following tables currently contain zero rows:

| Table | Rows |
|---|---:|
| `public.coin_packages` | 0 |
| `public.payment_orders` | 0 |
| `public.wallet_ledger` | 0 |
| `public.creator_gift_earnings` | 0 |
| `public.withdrawal_requests` | 0 |

The global USD coin catalogue migration exists in draft PR #33 but has not been merged or applied. Therefore the empty live package catalogue is expected at this point.

## Existing database controls

- RLS is enabled on `coin_packages`, `payment_orders`, `wallet_ledger`, and `withdrawal_requests`.
- `coin_packages` has a public SELECT policy; clients cannot insert or update package rows.
- `payment_orders` and `wallet_ledger` expose only owner-scoped SELECT policies; authenticated clients have no INSERT or UPDATE table privileges.
- `withdrawal_requests` has an owner-scoped SELECT policy. Although the authenticated role has table-level INSERT privilege, there is no INSERT RLS policy, so the policy layer does not authorize client-created requests. There is no authenticated UPDATE privilege.
- The service role has the expected server-side table privileges. It must never be shipped in the Android app.

## Coin credit function

`public.complete_coin_purchase(uuid,text,bigint,text)` exists and is SECURITY DEFINER with an empty search_path. Its verified execution privileges are:

| Role | EXECUTE |
|---|---|
| anon | No |
| authenticated | No |
| service_role | Yes |

The function locks the order, accepts only pending/review orders, requires a non-empty provider reference, checks server-supplied verified amount and currency against the order, uses a unique ledger idempotency key before wallet mutation, credits the coin balance, and marks the order paid. A duplicate paid order returns a duplicate result without crediting again.

This function is a completion primitive, not a checkout integration. Only a trusted server process may call it after independently verifying a provider payment. Never call it directly from the Android client or trust a client callback as proof of payment.

## Current gaps

1. No payment-order creation endpoint or RPC was found for the native app.
2. No eSewa or Payoneer Checkout integration/webhook has been configured or verified.
3. The payment provider CHECK currently permits `esewa`, `khalti`, `google_play`, `apple_iap`, and `other`; it does not yet name a Payoneer Checkout product. Payoneer Checkout and Payoneer Mass Payouts must remain separate products.
4. No fiat creator-earnings ledger or payout execution RPC was found.
5. `creator_gift_earnings` is a gift-coin ledger, not a withdrawable cash balance. It must not be converted into cash without a separate, audited cash-earnings source and reconciliation.
6. No verified country/provider availability has been seeded. The ISO 4217 country-currency reference is informational and does not establish provider support.

## Safe implementation sequence

1. Keep the current coin balance and creator gift Coins separate from fiat cash earnings.
2. Add a server-only, idempotent order-creation endpoint that derives price and coin amount from an active server catalogue row; never accept client-supplied price or coin totals.
3. Add provider adapters only after the appropriate legal business representative has completed provider onboarding and verified product eligibility.
4. Verify payments server-to-server or through authenticated webhooks, persist provider event IDs for replay protection, then call the existing server-only coin completion function.
5. Design a separate fiat cash ledger and withdrawal state machine before adding any withdrawal request or transfer execution. Enforce ownership, limits, review/hold states, and idempotency on the server.
6. Test sandbox scenarios: duplicate callbacks, wrong amount/currency, unknown order, replayed event, canceled/failed payment, and mismatched owner.
7. Only after review and approval should migrations be applied and real provider routes be enabled.

## Change record

This audit is documentation only. No Supabase writes or migrations were executed. No merchant account, provider credential, checkout, webhook, cash ledger, payout route, or transfer was activated. No Android source, Upload, or Publish code was changed.
