-- New Star payout reference readiness checks.
-- Read-only preflight: run AFTER the two additive schema migrations in staging.
-- This script never inserts, updates, deletes, enables, or disables any row.

do $$
declare
    currency_rls boolean;
    route_rls boolean;
begin
    if to_regclass('private.country_currency_reference') is null then
        raise exception 'Missing private.country_currency_reference; apply the schema migration first';
    end if;
    if to_regclass('private.country_payout_provider_routes') is null then
        raise exception 'Missing private.country_payout_provider_routes; apply the schema migration first';
    end if;

    select c.relrowsecurity into currency_rls
      from pg_class c where c.oid = 'private.country_currency_reference'::regclass;
    select c.relrowsecurity into route_rls
      from pg_class c where c.oid = 'private.country_payout_provider_routes'::regclass;

    if not coalesce(currency_rls, false) then
        raise exception 'RLS is not enabled on private.country_currency_reference';
    end if;
    if not coalesce(route_rls, false) then
        raise exception 'RLS is not enabled on private.country_payout_provider_routes';
    end if;

    if not has_schema_privilege('service_role', 'private', 'usage') then
        raise exception 'service_role is missing USAGE on private schema';
    end if;
    if has_schema_privilege('service_role', 'private', 'create') then
        raise exception 'service_role unexpectedly has CREATE on private schema';
    end if;
    if has_schema_privilege('anon', 'private', 'usage')
       or has_schema_privilege('authenticated', 'private', 'usage') then
        raise exception 'API client roles unexpectedly have USAGE on private schema';
    end if;

    if has_table_privilege('anon', 'private.country_currency_reference', 'select')
       or has_table_privilege('anon', 'private.country_currency_reference', 'insert')
       or has_table_privilege('anon', 'private.country_currency_reference', 'update')
       or has_table_privilege('anon', 'private.country_currency_reference', 'delete')
       or has_table_privilege('authenticated', 'private.country_currency_reference', 'select')
       or has_table_privilege('authenticated', 'private.country_currency_reference', 'insert')
       or has_table_privilege('authenticated', 'private.country_currency_reference', 'update')
       or has_table_privilege('authenticated', 'private.country_currency_reference', 'delete') then
        raise exception 'Client role privileges unexpectedly granted on country_currency_reference';
    end if;

    if has_table_privilege('anon', 'private.country_payout_provider_routes', 'select')
       or has_table_privilege('anon', 'private.country_payout_provider_routes', 'insert')
       or has_table_privilege('anon', 'private.country_payout_provider_routes', 'update')
       or has_table_privilege('anon', 'private.country_payout_provider_routes', 'delete')
       or has_table_privilege('authenticated', 'private.country_payout_provider_routes', 'select')
       or has_table_privilege('authenticated', 'private.country_payout_provider_routes', 'insert')
       or has_table_privilege('authenticated', 'private.country_payout_provider_routes', 'update')
       or has_table_privilege('authenticated', 'private.country_payout_provider_routes', 'delete') then
        raise exception 'Client role privileges unexpectedly granted on country_payout_provider_routes';
    end if;

    if has_table_privilege('service_role', 'private.country_currency_reference', 'delete')
       or has_table_privilege('service_role', 'private.country_currency_reference', 'truncate')
       or has_table_privilege('service_role', 'private.country_currency_reference', 'references')
       or has_table_privilege('service_role', 'private.country_currency_reference', 'trigger')
       or has_table_privilege('service_role', 'private.country_payout_provider_routes', 'delete')
       or has_table_privilege('service_role', 'private.country_payout_provider_routes', 'truncate')
       or has_table_privilege('service_role', 'private.country_payout_provider_routes', 'references')
       or has_table_privilege('service_role', 'private.country_payout_provider_routes', 'trigger') then
        raise exception 'service_role has an unexpected destructive or administrative privilege on payout reference tables';
    end if;

    if not has_table_privilege('service_role', 'private.country_currency_reference', 'select')
       or not has_table_privilege('service_role', 'private.country_currency_reference', 'insert')
       or not has_table_privilege('service_role', 'private.country_currency_reference', 'update')
       or not has_table_privilege('service_role', 'private.country_payout_provider_routes', 'select')
       or not has_table_privilege('service_role', 'private.country_payout_provider_routes', 'insert')
       or not has_table_privilege('service_role', 'private.country_payout_provider_routes', 'update') then
        raise exception 'service_role is missing required privileges on payout reference tables';
    end if;

    if exists (
        select 1
          from private.country_currency_reference c
          left join public.country_catalog country on country.iso2 = c.country_code
         where country.iso2 is null
    ) then
        raise exception 'Currency reference contains a country_code absent from public.country_catalog';
    end if;

    if exists (
        select 1
          from private.country_currency_reference
         where reference_status = 'current'
           and (verified_at is null or source_published_at is null)
    ) then
        raise exception 'A current currency mapping lacks verification or source publication date';
    end if;

    if exists (
        select 1
          from private.country_payout_provider_routes
         where enabled
           and (
               availability_status <> 'available'
               or evidence_url is null
               or evidence_checked_at is null
           )
    ) then
        raise exception 'An enabled payout route is not marked available with dated evidence';
    end if;
end
$$;

-- Human-readable, non-mutating inventory for reviewer sign-off.
select
    (select count(*) from public.country_catalog) as country_catalog_rows,
    (select count(*) from private.country_currency_reference) as currency_reference_rows,
    (select count(*) from private.country_currency_reference where reference_status = 'current') as current_currency_rows,
    (select count(*) from private.country_payout_provider_routes) as payout_route_rows,
    (select count(*) from private.country_payout_provider_routes where enabled) as enabled_payout_route_rows;
