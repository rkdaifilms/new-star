# Multi-provider payout route schema proposal

This migration is additive and intentionally does not change the existing legacy route table or activate any payout provider.

## New table

`private.country_payout_provider_routes` models a distinct country + provider + provider product + payout method + settlement currency route. This avoids the old single-provider-per-country primary-key limitation and the old CHECK constraint that only permits Payoneer.

Every new row defaults to:
- `enabled = false`
- `availability_status = 'not_verified'`

The schema requires an explicit three-letter settlement currency for a route row. It does not populate any routes or infer provider availability from country coverage. Only a route supported by current official documentation and approved provider onboarding should be considered for review.

## Security

- Table is in the non-public `private` schema.
- RLS is enabled.
- All table privileges are revoked from `public`, `anon`, and `authenticated`.
- Only `service_role` receives table privileges.
- No API secrets, bank details, recipient account details, or KYC data are stored in this table.
- No client insert/update policy or payout RPC is created.

## Review before applying

1. Confirm the deployed PostgreSQL version supports the migration's standard constraints and RLS syntax.
2. Review the `public.country_catalog(iso2)` foreign key against the target environment.
3. Review whether the provider's exact payout product, recipient type, settlement currency, country, and business account are eligible.
4. Confirm provider terms, business onboarding, fees, limits, settlement times, and local legal requirements with the provider and an eligible adult/legal business representative.
5. Apply only in a non-production environment first, test the schema, then separately approve production migration.

This migration is not a payment integration. It does not create a checkout, cash ledger, withdrawal request flow, provider webhook, or transfer. It does not enable any country route.
