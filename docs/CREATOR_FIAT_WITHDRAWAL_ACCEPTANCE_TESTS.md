# New Star Creator Cash Ledger and Withdrawal Acceptance Tests

**Status:** future implementation test specification only. These tests are not executable against the current schema because the fiat cash ledger and payout workflow do not exist yet.

**Safety boundary:** use synthetic users, synthetic amounts, and a disposable local/staging database. Do not connect a live merchant account, initiate a real transfer, or use real identity/bank data. An authorized adult/legal business representative must handle any future provider onboarding and real-money operations.

## Preconditions before implementation testing

- A reviewed migration defines a private, append-only fiat ledger with integer minor-unit amounts and explicit ISO 4217 currency.
- A separate withdrawal request and immutable withdrawal-event model exists.
- Client roles have no direct write privileges on ledger, reservation, withdrawal-state, or provider-event tables.
- Server endpoints authenticate the creator and derive all balances, currencies, limits, and route eligibility from trusted database state.
- Provider execution is disabled in test mode; test adapters return deterministic synthetic outcomes.

## Ledger invariants

| Case | Synthetic operation | Expected result |
|---|---|---|
| L-01 | Append one eligible earning | One immutable ledger row; balance projection increases by exact minor units. |
| L-02 | Replay the same idempotency key and payload | No second row and no second balance increase. |
| L-03 | Reuse an idempotency key with a different payload | Reject as an idempotency conflict; preserve original row. |
| L-04 | Append a reversal referencing an earning | Add a compensating row; original earning remains unchanged. |
| L-05 | Attempt UPDATE or DELETE as an app user | Database denies the operation. |
| L-06 | Submit zero, negative, fractional, overflow, or floating-point amount | Reject before ledger insertion; amounts are integer minor units only. |
| L-07 | Submit an unknown or malformed currency code | Reject; never infer a currency from country or provider brand. |
| L-08 | Attempt to use Coin balance or gift-Coins as fiat earnings | Reject; no automatic Coin-to-cash conversion. |

## Withdrawal invariants

| Case | Synthetic operation | Expected result |
|---|---|---|
| W-01 | Request less than or equal to eligible settled fiat balance | Create one pending request and reserve funds atomically. |
| W-02 | Request more than eligible settled balance | Reject without creating a reservation. |
| W-03 | Submit two concurrent requests against the same available balance | At most one succeeds for the overlapping funds; no negative available balance. |
| W-04 | Request a currency different from the verified route currency | Reject; no implicit FX conversion. |
| W-05 | Request a route that is disabled, unverified, or unsupported | Reject; do not fall back to another provider automatically. |
| W-06 | Creator attempts to set status to approved, processing, or paid | Reject; state transitions are server-authorized only. |
| W-07 | Reject or cancel a request before processing | Release reservation exactly once. |
| W-08 | Replay the release operation | No second release and no balance inflation. |
| W-09 | Attempt cancellation after processing has begun | Apply the documented server policy; never silently release funds while a transfer may be in flight. |
| W-10 | Mark a request paid without an independently verified provider result | Reject. |
| W-11 | Replay the same provider event | Deduplicate by provider event ID; no duplicate paid transition. |
| W-12 | Deliver an invalid signature, stale event, or mismatched amount/currency | Reject and retain an auditable failure record without changing funds. |

## Cross-system separation tests

- Purchased Coin balance changes only through the existing trusted Coin purchase completion path.
- Gift earnings remain a Coin-denominated creator record and do not appear in fiat cash totals.
- Fiat creator earnings are credited only from a separately approved, reconciled revenue source.
- A copyright-restricted video or other excluded revenue source cannot create eligible fiat earnings.
- A provider outage or timeout leaves the withdrawal in a retry-safe state; repeated requests cannot cause duplicate transfers.
- Android client callbacks cannot create ledger entries, approve withdrawals, or mark payouts paid.
- Logs and error messages contain no provider secrets, access tokens, bank credentials, full account numbers, or identity-document contents.

## Release gates

1. Migration review and least-privilege/RLS review pass.
2. Unit tests cover integer arithmetic, currency matching, state transitions, and idempotency.
3. Database integration tests cover concurrent reservation and exactly-once release.
4. Synthetic provider adapter tests cover success, rejection, timeout, duplicate events, invalid signatures, and reconciliation mismatch.
5. Independent review confirms no client-side path can credit fiat or mark a payout paid.
6. Only after all gates pass may an authorized adult/legal business representative assess provider onboarding separately. Passing software tests does not establish provider eligibility or authorize real transfers.

## Current implementation status

None of the fiat ledger, withdrawal workflow, provider webhook, or payout execution components described above exists in this PR. This document adds test expectations only. It does not create database objects, deploy functions, configure providers, or move money. The existing Coin order endpoint remains deliberately disabled and returns `503 PAYMENT_PROVIDER_NOT_CONFIGURED` after session validation.
