-- Exercise only the disposable CI database. Never run this fixture against production.
-- Proves existing schema USAGE is preserved while new table grants stay isolated.
do $block$
begin
    if not has_schema_privilege('anon', 'private', 'usage')
       or not has_schema_privilege('authenticated', 'private', 'usage') then
        raise exception 'Migration unexpectedly removed existing private schema USAGE';
    end if;
end
$block$;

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


-- Check constraints reject malformed route metadata and invalid amount bounds.
do $block$
begin
    begin
        insert into private.country_payout_provider_routes (
            country_code, provider, provider_product, payout_method, settlement_currency
        ) values ('NP', 'ESEWA', 'merchant_api', 'bank_transfer', 'NPR');
        raise exception 'Uppercase provider unexpectedly passed validation';
    exception when check_violation then
        null;
    end;

    begin
        insert into private.country_payout_provider_routes (
            country_code, provider, provider_product, payout_method,
            settlement_currency, minimum_amount_minor, maximum_amount_minor
        ) values ('NP', 'esewa', 'merchant_api', 'bank_transfer', 'NPR', 500, 100);
        raise exception 'Inverted amount range unexpectedly passed validation';
    exception when check_violation then
        null;
    end;

    begin
        insert into private.country_payout_provider_routes (
            country_code, provider, provider_product, payout_method, settlement_currency
        ) values ('NP', 'esewa', 'merchant_api', 'bank_transfer', 'US1');
        raise exception 'Malformed settlement currency unexpectedly passed validation';
    exception when check_violation then
        null;
    end;

    begin
        insert into private.country_currency_reference (
            country_code, currency_code, currency_name, minor_unit
        ) values ('NP', 'XYZ', 'Synthetic invalid currency', 5);
        raise exception 'Out-of-range ISO minor unit unexpectedly passed validation';
    exception when check_violation then
        null;
    end;

    begin
        insert into private.country_currency_reference (
            country_code, currency_code, currency_name
        ) values ('XX', 'XXX', 'Unknown country');
        raise exception 'Unknown country unexpectedly passed foreign-key validation';
    exception when foreign_key_violation then
        null;
    end;

    begin
        insert into private.country_payout_provider_routes (
            country_code, provider, provider_product, payout_method, settlement_currency
        ) values ('NP', 'esewa', 'merchant_api', 'bank_transfer', 'NPR');
        raise exception 'Duplicate route unexpectedly passed unique validation';
    exception when unique_violation then
        null;
    end;
end
$block$;


-- The API client role must be unable to read or mutate either internal table.
set role anon;
do $block$
begin
    begin
        perform 1 from private.country_currency_reference;
        raise exception 'anon unexpectedly read country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;
    begin
        insert into private.country_currency_reference (country_code, currency_code, currency_name)
        values ('US', 'USD', 'Synthetic access-denial probe');
        raise exception 'anon unexpectedly inserted country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;
    begin
        update private.country_currency_reference set currency_name = 'unauthorized'
         where country_code = 'NP' and currency_code = 'NPR';
        raise exception 'anon unexpectedly updated country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;
    begin
        delete from private.country_currency_reference
         where country_code = 'NP' and currency_code = 'NPR';
        raise exception 'anon unexpectedly deleted country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;

    begin
        perform 1 from private.country_payout_provider_routes;
        raise exception 'anon unexpectedly read country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
    begin
        insert into private.country_payout_provider_routes (
            country_code, provider, provider_product, payout_method, settlement_currency
        ) values ('US', 'test-provider', 'test_product', 'bank_transfer', 'USD');
        raise exception 'anon unexpectedly inserted country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
    begin
        update private.country_payout_provider_routes set verification_notes = 'unauthorized'
         where country_code = 'NP' and provider = 'esewa';
        raise exception 'anon unexpectedly updated country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
    begin
        delete from private.country_payout_provider_routes
         where country_code = 'NP' and provider = 'esewa';
        raise exception 'anon unexpectedly deleted country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
end
$block$;
reset role;


-- The API client role must be unable to read or mutate either internal table.
set role authenticated;
do $block$
begin
    begin
        perform 1 from private.country_currency_reference;
        raise exception 'authenticated unexpectedly read country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;
    begin
        insert into private.country_currency_reference (country_code, currency_code, currency_name)
        values ('US', 'USD', 'Synthetic access-denial probe');
        raise exception 'authenticated unexpectedly inserted country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;
    begin
        update private.country_currency_reference set currency_name = 'unauthorized'
         where country_code = 'NP' and currency_code = 'NPR';
        raise exception 'authenticated unexpectedly updated country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;
    begin
        delete from private.country_currency_reference
         where country_code = 'NP' and currency_code = 'NPR';
        raise exception 'authenticated unexpectedly deleted country_currency_reference';
    exception when insufficient_privilege then
        null;
    end;

    begin
        perform 1 from private.country_payout_provider_routes;
        raise exception 'authenticated unexpectedly read country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
    begin
        insert into private.country_payout_provider_routes (
            country_code, provider, provider_product, payout_method, settlement_currency
        ) values ('US', 'test-provider', 'test_product', 'bank_transfer', 'USD');
        raise exception 'authenticated unexpectedly inserted country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
    begin
        update private.country_payout_provider_routes set verification_notes = 'unauthorized'
         where country_code = 'NP' and provider = 'esewa';
        raise exception 'authenticated unexpectedly updated country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
    begin
        delete from private.country_payout_provider_routes
         where country_code = 'NP' and provider = 'esewa';
        raise exception 'authenticated unexpectedly deleted country_payout_provider_routes';
    exception when insufficient_privilege then
        null;
    end;
end
$block$;
reset role;

reset role;
