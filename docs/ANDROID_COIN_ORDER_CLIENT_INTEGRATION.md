# Android Coin Order Client Integration Contract

**Status:** documentation only; no purchase client call is enabled.
**Related endpoint:** `POST /functions/v1/coin-order-create`
**Current server behavior:** authenticated requests return `503 PAYMENT_PROVIDER_NOT_CONFIGURED`. The function does not insert an order, contact a provider, or credit Coins.

## Existing native transport

The Android app already has `NativeSupabase.invokeFunction(functionName, body, session)` in `NativeSupabase.kt`. It sends the current session access token as a Bearer token and decodes a JSON response.

When a separately reviewed server implementation is eventually available, the only permitted client payload is:

```json
{
  "package_id": "<server-published package UUID>",
  "idempotency_key": "<fresh client-generated opaque key>"
}
```

The client must not send or choose `user_id`, price, currency, coin quantity, bonus quantity, payment status, provider reference, or provider credentials. The server derives the authenticated user from the verified JWT and reads package pricing and coin quantities from the database.

## Required client behavior before enabling purchases

1. Keep the Wallet purchase control disabled while the server returns `PAYMENT_PROVIDER_NOT_CONFIGURED`.
2. Do not add a direct insert into `payment_orders` from Android.
3. Do not call `complete_coin_purchase` from Android. It is a service-role-only server completion boundary.
4. Never credit or display newly purchased Coins based on a client callback, redirect, deep link, or local optimistic update.
5. Treat a timeout as an unknown outcome; retry only with the same idempotency key after a server contract supports idempotent order creation.
6. Display only a server-returned order summary. Refresh the Coin balance from the verified wallet ledger after independently verified server-side completion.
7. Handle 401 as an expired/invalid session, 503 as purchases unavailable, and other non-2xx responses as a failed request. Do not silently retry with a new key.
8. Do not log access tokens, payment credentials, or full provider payloads.

## Server prerequisites before client activation

- A reviewed order-creation implementation that validates the Android package and derives all price/coin values server-side.
- An approved provider adapter and separately verified merchant eligibility.
- Server-to-server payment verification or authenticated provider webhooks, amount/currency/order ownership checks, and replay protection.
- Atomic, idempotent wallet credit through the existing server-only completion function.
- Refund/reversal behavior and sandbox acceptance tests.
- A separately reviewed UI change before enabling any purchase action.

## Explicit non-goals

This document does not enable checkout, create orders, configure merchant accounts, store payment credentials, initiate real-money activity, change wallet balances, or implement creator cash payouts. Merchant onboarding and any real-money account decisions must be handled by an authorized adult/legal business representative.
