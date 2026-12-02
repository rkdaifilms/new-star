-- New Star: extensible, disabled-by-default country payout routes.
-- This is additive: the legacy private.country_payout_routes table is untouched.
-- No provider is marked available and no country route is enabled by this migration.

create table if not exists private.country_payout_provider_routes (
    id uuid primary key default gen_random_uuid(),
    country_code character(2) not null
        references public.country_catalog(iso2) on update cascade on delete restrict,
    provider text not null
        check (provider = lower(provider) and provider ~ '^[a-z0-9][a-z0-9_-]{1,63}$'),
    provider_product text not null
        check (provider_product = lower(provider_product) and provider_product ~ '^[a-z0-9][a-z0-9_-]{1,63}$'),
    payout_method text not null
        check (payout_method = lower(payout_method) and payout_method ~ '^[a-z0-9][a-z0-9_-]{1,63}$'),
    settlement_currency character(3) not null
        check (settlement_currency ~ '^[A-Z]{3}$'),
    enabled boolean not null default false,
    availability_status text not null default 'not_verified'
        check (availability_status in ('not_verified', 'available', 'unavailable', 'restricted', 'needs_review')),
    evidence_url text,
    evidence_checked_at timestamptz,
    verification_notes text,
    minimum_amount_minor bigint
        check (minimum_amount_minor is null or minimum_amount_minor >= 0),
    maximum_amount_minor bigint
        check (maximum_amount_minor is null or maximum_amount_minor > 0),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint country_payout_provider_routes_amount_range_check
        check (
            minimum_amount_minor is null
            or maximum_amount_minor is null
            or minimum_amount_minor <= maximum_amount_minor
        ),
    constraint country_payout_provider_routes_unique_route
        unique (country_code, provider, provider_product, payout_method, settlement_currency)
);

create index if not exists country_payout_provider_routes_country_idx
    on private.country_payout_provider_routes (country_code);

create index if not exists country_payout_provider_routes_readiness_idx
    on private.country_payout_provider_routes (availability_status, enabled);

-- Preserve existing schema-wide grants: private may contain unrelated existing objects.
-- Restrict access to these new internal tables at the table privilege layer below.
grant usage on schema private to service_role;

alter table private.country_payout_provider_routes enable row level security;

-- Provider and country routing is internal configuration. Never expose it to app clients.
revoke all on table private.country_payout_provider_routes from public, anon, authenticated;
-- Start from no service-role table privileges, then grant only required operations.
revoke all on table private.country_payout_provider_routes from service_role;
grant select, insert, update on table private.country_payout_provider_routes to service_role;

comment on table private.country_payout_provider_routes is
    'Internal country/provider/product payout capability registry. Rows must remain disabled and not_verified until supported by current provider evidence and approved onboarding.';
comment on column private.country_payout_provider_routes.provider_product is
    'Specific provider product used for outbound creator payouts; do not infer support from general provider brand coverage.';
comment on column private.country_payout_provider_routes.evidence_url is
    'Public official provider documentation URL supporting this exact country/product/method/currency route; no credentials or private account details.';
