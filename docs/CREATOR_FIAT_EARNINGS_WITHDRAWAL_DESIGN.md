# New Star Fiat Creator Earnings and Withdrawal Design

**Status:** design only; not an implementation or authorization to pay creators.  
**Scope:** future server-side accounting model. No merchant onboarding, KYC, provider credentials, checkout, bank transfer, or Upload/Publish work.

## Keep balances separate

New Star must maintain three distinct concepts:

1. **Coins wallet:** purchased/spendable platform Coins.
2. **Gift earnings in Coins:** creator-side record of gift Coins. This is not fiat cash and is not withdrawable by itself.
3. **Fiat creator earnings:** a future ledger denominated in an explicit ISO 4217 currency. It must be credited only from a separately approved and reconciled revenue source.

Never infer a fiat amount from the Coin balance or the gift-Coins ledger. Do not show a cash balance until the fiat ledger exists and has been reconciled.

## Proposed append-only ledger

A future private/server-owned `creator_cash_ledger` should use immutable entries rather than a mutable balance as the source of truth.

Required conceptual fields:

- immutable ledger entry ID;
- creator user ID;
- signed integer amount in the currency's minor units;
- ISO 4217 currency code;
- entry type (earning, reversal, adjustment, hold, release);
- source type and source ID;
- globally unique idempotency key;
- related reversal/adjustment entry where applicable;
- created-at timestamp and server-side actor/audit metadata.

Amounts must use integer minor units, never floating-point arithmetic. Currency must be explicit on every entry. Reversals should append compensating entries; do not rewrite or delete historical earnings.

## Proposed withdrawal state machine

A future withdrawal request should move only through server-authorized transitions:

`requested → under_review → approved → processing → paid`

Alternative terminal or hold states:

- `rejected` — request not approved;
- `canceled` — canceled before processing;
- `failed` — provider reports a terminal failure;
- `on_hold` — manual/compliance review required.

Every transition must record actor, timestamp, reason code, and an immutable event ID. A client must never be able to mark a request approved, processing, or paid.

## Required server-side invariants

- A withdrawal can reference only the authenticated creator's eligible, settled fiat earnings.
- The requested currency must match the selected, verified payout route; no implicit FX conversion.
- Amounts are positive integer minor units and checked against server-side minimum/maximum limits.
- Funds are reserved atomically when a request is accepted, preventing concurrent double-spend.
- Rejection or cancellation releases the reservation exactly once.
- A payout execution uses a stable idempotency key and provider reference; retries must not duplicate transfers.
- A request is marked paid only after an independently verified provider result, never from an Android callback.
- Provider webhooks require signature/authenticity verification, replay protection, event deduplication, and reconciliation.
- Client roles receive no direct INSERT/UPDATE/DELETE access to ledger or payout state tables; expose narrowly scoped server endpoints only.
- Audit logs must not contain bank credentials, secrets, full account numbers, or identity-document contents.

## Country and provider readiness

A country/currency reference is not proof that a provider supports creator payouts there. A route remains unavailable until an authorized adult/legal business representative has independently confirmed the provider's product eligibility, country coverage, required compliance steps, settlement currency, fees, limits, and contract terms.

Payoneer Checkout (incoming customer payments) and Payoneer Mass Payouts (outgoing creator payouts) are different products and must be modeled independently. eSewa merchant collection and any eSewa disbursement capability must also be verified separately.

## Not implemented

This document creates no tables, RPCs, Edge Functions, provider configuration, KYC flow, cash balance, withdrawal submission, or transfer. The existing Coin purchase scaffold remains disabled and returns `503 PAYMENT_PROVIDER_NOT_CONFIGURED`. No live Supabase change is authorized by this design.
