-- Exercise only the disposable CI database. Never run this fixture against production.
-- Proves existing schema USAGE is preserved while new table grants stay isolated.
do $
begin
    if not has_schema_privilege('anon', 'private', 'usage')
       or not has_schema_privilege('authenticated', 'private', 'usage') then
        raise exception 'Migration unexpectedly removed existing private schema USAGE';
    end if;
end
$;

-- Proves service_role can use the private schema and perform only intended writes.
set role service_role;

insert into private.country_currency_reference (
    country_code, currency_code, currency_name, reference_status
) values (
    'NP', 'NPR', 'Nepalese Rupee', 'needs_review'
);

insert into private.country_payout_provider_routes (
    country_code, provider, provider_product, payout_method, settlement_currency
) values (
    'NP', 'esewa', 'merchant_api', 'bank_transfer', 'NPR'
);

update private.country_currency_reference
   set currency_name = 'Nepalese Rupee (test)'
 where country_code = 'NP' and currency_code = 'NPR';

update private.country_payout_provider_routes
   set verification_notes = 'synthetic CI privilege test'
 where country_code = 'NP' and provider = 'esewa';

do $$
begin
    if not exists (
        select 1 from private.country_currency_reference
         where country_code = 'NP' and currency_code = 'NPR'
           and currency_name = 'Nepalese Rupee (test)'
    ) then
        raise exception 'service_role could not read/update currency reference';
    end if;

    if not exists (
        select 1 from private.country_payout_provider_routes
         where country_code = 'NP' and provider = 'esewa'
           and verification_notes = 'synthetic CI privilege test'
           and enabled = false and availability_status = 'not_verified'
    ) then
        raise exception 'service_role could not read/update disabled payout route';
    end if;
end
$$;

reset role;
