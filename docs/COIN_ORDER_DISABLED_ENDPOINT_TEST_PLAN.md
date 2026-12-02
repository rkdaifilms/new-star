# Disabled Coin Order Endpoint — Local Test Plan

This plan validates the deliberately disabled scaffold only. It does not enable checkout, create payment orders, contact a payment provider, or credit Coins.

## Safety boundary

- Do not deploy this function as a payment feature.
- Do not add service-role keys, merchant credentials, signing secrets, or private keys.
- Do not use real payment details or attempt a real charge.
- Keep Supabase Edge Function JWT verification enabled.
- The expected result for every authenticated request remains HTTP 503 with `PAYMENT_PROVIDER_NOT_CONFIGURED`.

## Static validation

Run from the repository root:

```sh
deno check supabase/functions/coin-order-create/index.ts
```

The repository CI workflow also type-checks this endpoint. A successful type-check proves TypeScript validity only; it does not prove runtime or provider integration.

## Local HTTP behavior checks

Only use a disposable local Supabase development environment. Do not run against production.

| Request | Expected result |
| --- | --- |
| `OPTIONS` | 204, with allowed headers and methods |
| `GET` | 405, `METHOD_NOT_ALLOWED` |
| `POST` without Authorization | 401, `AUTHENTICATION_REQUIRED` |
| `POST` with malformed/invalid bearer token | 401, `INVALID_SESSION` when local Auth is configured |
| `POST` with valid local test-user session | 503, `PAYMENT_PROVIDER_NOT_CONFIGURED` |

If the local Auth environment is not configured, the function should return 503 with `AUTH_SERVICE_NOT_CONFIGURED` after a bearer token is supplied.

## Non-effects to verify

For each request, confirm that:
- no row is inserted into `payment_orders`;
- no row is inserted into `wallet_ledger`;
- no Coin balance changes;
- no outbound provider request is made.

## Acceptance criteria

The endpoint remains a fail-closed placeholder until a separately reviewed implementation is authorized. Any future checkout implementation must derive price and Coin quantity from the server-side catalogue, use idempotent order creation, verify provider webhooks server-side, and only then call the existing server-only completion path.
