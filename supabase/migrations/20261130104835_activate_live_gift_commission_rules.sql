-- Activate the configured 50/50 LIVE and Gaming LIVE gift commission rules.
-- Secure gift RPCs continue to enforce wallet balance, room ownership,
-- self-gifting prevention, private-profile follow approval, idempotency and rate limits.
update private.commission_rules
   set status = 'active', updated_at = now()
 where rule_code in ('live_gifts','gaming_stream_gifts')
   and basis_points = 5000
   and status <> 'active';

do $$
begin
  if not exists (
    select 1 from private.commission_rules
     where rule_code='live_gifts' and basis_points=5000 and status='active'
  ) or not exists (
    select 1 from private.commission_rules
     where rule_code='gaming_stream_gifts' and basis_points=5000 and status='active'
  ) then
    raise exception 'Both 50/50 LIVE gift commission rules must be configured and active';
  end if;
end $$;
