-- Disposable PostgreSQL fixture for payout-reference migration CI.
-- This creates only synthetic roles and country rows in the CI service database.
do $$
begin
    if not exists (select 1 from pg_roles where rolname = 'anon') then
        create role anon nologin;
    end if;
    if not exists (select 1 from pg_roles where rolname = 'authenticated') then
        create role authenticated nologin;
    end if;
    if not exists (select 1 from pg_roles where rolname = 'service_role') then
        create role service_role nologin bypassrls;
    end if;
end
$$;

create schema private authorization postgres;

create table public.country_catalog (
    iso2 character(2) primary key
);

insert into public.country_catalog (iso2) values ('NP'), ('US');
grant usage on schema public to anon, authenticated, service_role;
grant select on public.country_catalog to service_role;
