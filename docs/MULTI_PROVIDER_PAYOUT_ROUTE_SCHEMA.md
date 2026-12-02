# Multi-provider payout route schema proposal

This proposal is additive and does not change the legacy route table or activate any payment provider.

## 1. Country currency reference

`private.country_currency_reference` stores reference-only mappings from the existing `public.country_catalog(iso2)` entries to ISO 4217 currency codes. It includes:
- Alphabetic currency code and name
- Numeric code preserved as three characters (leading zeros matter)
- ISO minor-unit precision (not every currency uses two decimal places)
- Current/historical/review status and optional effective dates
- Source publication and verification metadata

This is deliberately separate from payout routes. A country's currency is not proof that a provider can collect or pay out in that country. The migration creates the schema only; it does not seed country mappings. The official ISO 4217 maintenance agency is SIX, which publishes current and historical lists and updates them when codes change: https://www.six-group.com/en/products-services/financial-information/market-reference-data/data-standards.html

## 2. Multi-provider payout routes

`private.country_payout_provider_routes` models a distinct country + provider + provider product + payout method + settlement currency route. This avoids the legacy single-provider-per-country primary-key limitation and Payoneer-only provider constraint.

Every new row defaults to:
- `enabled = false`
- `availability_status = 'not_verified'`

No country/provider rows are seeded. Only a route supported by current official provider documentation and approved business onboarding should be considered for review.

## 3. Security

Both tables are in the non-public `private` schema. RLS is enabled, all table privileges are revoked from `public`, `anon`, and `authenticated`, and only `service_role` receives table privileges. No secrets, bank details, recipient account details, or KYC data are stored. No client write policy or payout RPC is created.

## 4. Review before applying

1. Confirm the deployed PostgreSQL version supports the migration syntax.
2. Review the `public.country_catalog(iso2)` foreign key against the target environment.
3. Populate currency mappings only from the official current SIX ISO 4217 list, with explicit source/version metadata and a review of country/territory name matching.
4. Review whether the provider's exact payout product, recipient type, settlement currency, country, and business account are eligible.
5. Confirm provider terms, business onboarding, fees, limits, settlement times, and local requirements with the provider and an eligible adult/legal business representative.
6. Apply only in a non-production environment first; test the schema and data before separately approving production migration.

These migrations are not payment integrations. They do not create coin checkout, a cash ledger, a withdrawal request flow, provider webhooks, or transfers. They do not enable any country route.
