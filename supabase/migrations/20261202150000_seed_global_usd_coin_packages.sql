-- New Star global USD coin catalogue.
-- Pricing baseline: 100 coins = USD $1.00 (USD minor units are cents).
-- This publishes catalogue entries only. It does NOT enable checkout or credit wallets.
-- A payment provider must be approved/configured and verified server-side before purchases can be enabled.

insert into public.coin_packages (
  code,
  coins,
  bonus_coins,
  amount_minor,
  currency,
  country_code,
  channel,
  active
)
values
  ('global_usd_100',    100,     0,   100, 'USD', null, 'android', true),
  ('global_usd_500',    500,     0,   500, 'USD', null, 'android', true),
  ('global_usd_1000',  1000,     0,  1000, 'USD', null, 'android', true),
  ('global_usd_5000',  5000,     0,  5000, 'USD', null, 'android', true),
  ('global_usd_10000',10000,     0, 10000, 'USD', null, 'android', true),
  ('global_usd_20000',20000,     0, 20000, 'USD', null, 'android', true)
on conflict (code, currency, channel)
do update set
  coins = excluded.coins,
  bonus_coins = excluded.bonus_coins,
  amount_minor = excluded.amount_minor,
  country_code = excluded.country_code,
  active = excluded.active;
