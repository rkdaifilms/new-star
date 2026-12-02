# New Star payout country readiness audit

Audit date: 2026-12-02  
Repository: `rkdaifilms/new-star`  
Supabase project: `uzsusgoetrkujmofxcmb`

## Scope and safety

This is a read-only readiness audit. It does not enable payments or payouts, change the live database, alter provider credentials, or modify video upload/publish code. All country routes remain disabled until provider coverage, legal eligibility, account onboarding, and server-side payment verification have been confirmed by an eligible business representative.

## Verified live database findings

### Country routes

- `private.country_payout_routes` contains 249 country/territory rows.
- 248 rows have a null currency; Nepal (`NP`) is the only sampled row with `NPR`.
- All 249 rows have `enabled = false` and `availability_status = 'not_verified'`.
- The table currently defaults `provider` to `payoneer`.
- A database CHECK constraint restricts `provider` to `payoneer` only.
- The primary key is `country_code`, so the current design permits only one payout-provider route per country.
- Allowed route statuses are `not_verified`, `available`, `unavailable`, `restricted`, and `needs_review`.

**Design consequence:** this schema cannot represent multiple country-specific payout providers (for example, a local bank rail plus an international provider) for the same country. A future multi-provider design needs a stable route identifier or a composite key such as country + provider + payout method, plus explicit uniqueness rules. Do not loosen the current CHECK constraint without first designing and testing the new route model.

### Provider onboarding

- `private.payout_provider_configs` contains one Payoneer configuration row.
- It is disabled, has `onboarding_status = 'not_connected'`, has no secret reference, and has no verification timestamp.
- The provider config constraint also currently permits only `payoneer`.

Provider availability must be verified separately for each product (collection/checkout vs. payouts), country, business entity, and recipient type. General brand coverage is not proof that a specific product can be used in a country.

### Coin purchases and creator earnings are separate

- `public.payment_orders.provider` currently permits `esewa`, `khalti`, `google_play`, `apple_iap`, and `other`; it does not permit `payoneer`.
- `public.creator_gift_earnings` records positive coin amounts and is unique by gift request. Its source types are `video` and `live_room`.
- Gift earnings therefore represent creator Coins, not a verified fiat cash balance.
- `public.wallet_ledger` is a coin ledger with `coin_delta`; it also has optional `amount_minor` and `currency` fields, but its current entry-type constraint is limited to coin-oriented entries (`coin_purchase`, `gift_spend`, `gift_earning`, `refund`, `adjustment`, `payout_hold`, `payout_release`).
- No ad-revenue ledger or payout RPC was found in the function-name audit.

Do not infer a cash amount from Coins without an explicitly approved conversion policy, currency, rounding rule, tax treatment, and auditable conversion snapshot. Purchased Coins and creator cash earnings must remain separate balances.

### Withdrawal request security and data model

- `public.withdrawal_requests` has amount, currency, country, payout method/provider, payout account reference, status, idempotency key, provider reference, processing timestamp, and failure reason fields.
- The only RLS policy found for this table is a SELECT policy scoped to the creator's own rows. No client INSERT or UPDATE policy was found.
- No payout/withdrawal RPC function was found in the current public/private function-name audit.

This is a useful read-only history table foundation, not an end-to-end payout implementation. Any future request creation and state transitions must be server-controlled, authenticated, ownership-checked, idempotent, and protected against duplicate withdrawals and balance races. Do not add broad client write policies.

## Recommended safe implementation sequence

1. **Currency reference data:** populate ISO 4217 currency codes from an authoritative maintained dataset, keeping currency reference separate from payout availability. A known currency does not mean a payout provider supports that country.
2. **Route model redesign:** support multiple provider/method routes per country; retain explicit verification status, evidence/source, verification date, and reviewer.
3. **Provider capability matrix:** verify each provider product separately for each country, business account type, recipient type, currency, minimum/maximum, fees, settlement time, and required onboarding.
4. **Creator cash ledger design:** keep fiat earnings separate from Coins. Use integer minor units, ISO currency, source event ID, immutable exchange-rate snapshot when applicable, pending/available/held/paid/reversed states, and unique idempotency keys.
5. **Server-only payout lifecycle:** eligibility and KYC checks, available-balance reservation, provider submission, signed webhook verification, idempotent status transitions, and release/reversal on failure.
6. **Sandbox validation first:** test duplicate events, retries, insufficient balance, concurrent requests, provider rejection, refunds, and webhook signature failures before any real-money activation.
7. **Native UI:** show only server-verified balances and country methods; keep unavailable methods visibly unavailable. Never expose provider secrets in the Android client.

## Current conclusion

Global payout is **not ready**. No country route is enabled or verified, and the only configured payout provider is not connected. The immediate blocker is not simply a missing API token: the current schema is single-provider-only and lacks the verified country/product capability data and a complete cash-ledger/payout lifecycle.

No live database changes were made during this audit.
