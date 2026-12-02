-- New Star: separate ISO currency reference data from payout availability.
-- This table is reference metadata only. It does not enable payment collection or payouts.

create table if not exists private.country_currency_reference (
    country_code character(2) not null
        references public.country_catalog(iso2) on update cascade on delete restrict,
    currency_code character(3) not null
        check (currency_code ~ '^[A-Z]{3}$'),
    currency_name text not null
        check (length(trim(currency_name)) between 1 and 100),
    iso_numeric_code character(3)
        check (iso_numeric_code is null or iso_numeric_code ~ '^[0-9]{3}$'),
    minor_unit smallint
        check (minor_unit is null or minor_unit between 0 and 4),
    reference_status text not null default 'needs_review'
        check (reference_status in ('current', 'historical', 'needs_review')),
    effective_from date,
    effective_to date,
    source_name text not null default 'SIX ISO 4217 List One',
    source_url text not null default 'https://www.six-group.com/en/products-services/financial-information/market-reference-data/data-standards.html',
    source_published_at date,
    verified_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    primary key (country_code, currency_code),
    constraint country_currency_reference_effective_range_check
        check (effective_to is null or effective_from is null or effective_to >= effective_from)
);

create index if not exists country_currency_reference_currency_idx
    on private.country_currency_reference (currency_code, reference_status);

-- Preserve existing schema-wide grants: private may contain unrelated existing objects.
-- Restrict access to this new internal table at the table privilege layer below.
grant usage on schema private to service_role;

alter table private.country_currency_reference enable row level security;
revoke all on table private.country_currency_reference from public, anon, authenticated;
-- Start from no service-role table privileges, then grant only required operations.
revoke all on table private.country_currency_reference from service_role;
grant select, insert, update on table private.country_currency_reference to service_role;

comment on table private.country_currency_reference is
    'Reference mapping of ISO country/territory codes to ISO 4217 currencies. This is not a payment or payout availability table; a current currency does not imply provider support.';
comment on column private.country_currency_reference.minor_unit is
    'ISO 4217 minor unit from the current official SIX List One; do not assume every currency uses two decimal places.';
