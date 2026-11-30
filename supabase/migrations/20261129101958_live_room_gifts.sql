create table if not exists public.live_room_gifts (
  id uuid primary key default gen_random_uuid(),
  request_id uuid not null unique,
  room_id uuid not null references public.live_rooms(id) on delete cascade,
  sender_id uuid not null references auth.users(id) on delete cascade,
  creator_id uuid not null references auth.users(id) on delete cascade,
  gift_name text not null,
  coins integer not null check (coins > 0),
  created_at timestamptz not null default now()
);

create index if not exists live_room_gifts_room_created_idx
  on public.live_room_gifts(room_id, created_at desc);
create index if not exists live_room_gifts_creator_created_idx
  on public.live_room_gifts(creator_id, created_at desc);

alter table public.live_room_gifts enable row level security;
revoke all on table public.live_room_gifts from anon, authenticated;
grant all on table public.live_room_gifts to service_role;

create table if not exists private.platform_live_coin_ledger (
  id uuid primary key default gen_random_uuid(),
  request_id uuid not null unique,
  sender_id uuid not null,
  creator_id uuid not null,
  room_id uuid not null,
  gross_coins integer not null check (gross_coins > 0),
  platform_fee_coins integer not null check (platform_fee_coins >= 0),
  creator_net_coins integer not null check (creator_net_coins >= 0),
  commission_basis_points integer not null check (commission_basis_points between 0 and 10000),
  created_at timestamptz not null default now()
);

create or replace function public.send_live_room_gift_secure(
  p_sender_id uuid,
  p_room_id uuid,
  p_gift_name text,
  p_coins integer,
  p_request_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_room record;
  v_creator_id uuid;
  v_wallet_id uuid;
  v_balance integer;
  v_expected_coins integer;
  v_fee integer;
  v_net integer;
  v_basis_points integer;
  v_rule_code text;
  v_followers bigint := 0;
  v_watch_seconds bigint := 0;
  v_short_views bigint := 0;
  v_age_verified boolean := false;
  v_contact_verified boolean := false;
  v_approved boolean := false;
  v_private boolean := false;
  v_recent_gifts bigint := 0;
begin
  if p_sender_id is null or p_room_id is null or p_request_id is null then
    raise exception 'Invalid LIVE gift request.';
  end if;

  v_expected_coins := case p_gift_name
    when 'Rose' then 1 when 'Coffee' then 5 when 'Heart' then 10
    when 'Glasses' then 20 when 'TikTok' then 50 when 'Car' then 100
    when 'Ring' then 200 when 'Yacht' then 500 when 'Lion' then 1000
    when 'Diamond' then 1500 when 'Crown' then 2000 when 'Jet' then 3000
    when 'Castle' then 5000 when 'Dragon' then 10000 when 'Galaxy' then 20000
    when 'Universe' then 50000 else null end;
  if v_expected_coins is null or p_coins <> v_expected_coins then
    raise exception 'Gift name or coin price is invalid.';
  end if;

  perform pg_advisory_xact_lock(hashtext(p_request_id::text));
  if exists (select 1 from public.live_room_gifts where request_id = p_request_id) then
    select coin_balance into v_balance from public.user_wallets
      where user_id = p_sender_id::text limit 1;
    return jsonb_build_object('success', true, 'duplicate', true,
      'remaining_coins', coalesce(v_balance, 0));
  end if;

  select id, creator_id, room_type into v_room
  from public.live_rooms
  where id = p_room_id and is_live = true
  for update;
  if not found then raise exception 'Active LIVE room not found.'; end if;

  v_creator_id := v_room.creator_id::uuid;
  if v_creator_id = p_sender_id then
    raise exception 'You cannot send a gift to your own LIVE room.';
  end if;

  select count(distinct f.follower_id)::bigint into v_followers
  from public.followers f
  join auth.users u on u.id::text = f.follower_id
  where f.following_id = v_creator_id::text and f.follower_id <> v_creator_id::text;

  select coalesce(sum(d.watched_seconds), 0)::bigint into v_watch_seconds
  from private.creator_watch_daily d
  join public.videos v on v.id = d.video_id
  where d.creator_id = v_creator_id
    and d.watch_date >= ((now() at time zone 'utc')::date - 59)
    and d.watch_date <= (now() at time zone 'utc')::date
    and v.duration_seconds > 60 and v.duration_seconds <= 600
    and coalesce(v.video_type, 'long') = 'long'
    and coalesce(v.processing_status, 'published') = 'published'
    and coalesce(v.visibility, 'public') = 'public'
    and coalesce(v.audience_type, 'all') = 'all';

  select count(*)::bigint into v_short_views
  from private.video_view_dedupe d
  join public.videos v on v.id = d.video_id
  where d.creator_id = v_creator_id
    and d.view_date >= ((now() at time zone 'utc')::date - 59)
    and d.view_date <= (now() at time zone 'utc')::date
    and d.video_type = 'short'
    and v.duration_seconds between 1 and 60
    and coalesce(v.video_type, 'short') = 'short'
    and coalesce(v.processing_status, 'published') = 'published'
    and coalesce(v.visibility, 'public') = 'public'
    and coalesce(v.audience_type, 'all') = 'all';

  select coalesce(bool_or(status = 'approved'), false) into v_age_verified
  from private.creator_age_verifications where creator_id = v_creator_id;

  select (email_confirmed_at is not null or phone_confirmed_at is not null)
    into v_contact_verified from auth.users where id = v_creator_id;
  v_contact_verified := coalesce(v_contact_verified, false);

  select exists (
    select 1 from public.creator_monetization_applications
    where creator_id = v_creator_id and status = 'approved'
  ) into v_approved;

  if not (v_followers >= 5000 and v_watch_seconds >= 3600000
      and v_short_views >= 300000 and v_age_verified
      and v_contact_verified and v_approved) then
    raise exception 'Creator is not eligible for LIVE gifts yet.';
  end if;

  select coalesce(is_private, false) into v_private
  from public.profiles where user_id = v_creator_id::text limit 1;
  if coalesce(v_private, false) and not exists (
    select 1 from public.followers
    where follower_id = p_sender_id::text and following_id = v_creator_id::text
  ) then
    raise exception 'Follow approval is required before gifting this creator.';
  end if;

  v_rule_code := case when v_room.room_type = 'gaming'
    then 'gaming_stream_gifts' else 'live_gifts' end;
  select basis_points into v_basis_points from private.commission_rules
    where rule_code = v_rule_code and status = 'active'
    order by updated_at desc limit 1;
  if v_basis_points is null or v_basis_points < 0 or v_basis_points > 10000 then
    raise exception 'LIVE gift commission is not configured or enabled.';
  end if;

  select count(*)::bigint into v_recent_gifts
  from public.live_room_gifts
  where sender_id = p_sender_id and room_id = p_room_id
    and created_at >= now() - interval '1 minute';
  if v_recent_gifts >= 20 then
    raise exception 'LIVE gift rate limit reached. Please wait a minute.';
  end if;

  select id, coin_balance into v_wallet_id, v_balance
  from public.user_wallets where user_id = p_sender_id::text
  limit 1 for update;
  if v_wallet_id is null then raise exception 'Wallet not found.'; end if;
  if coalesce(v_balance, 0) < p_coins then raise exception 'Insufficient coins.'; end if;

  update public.user_wallets set coin_balance = coin_balance - p_coins
  where id = v_wallet_id and coin_balance >= p_coins
  returning coin_balance into v_balance;
  if not found then raise exception 'Coin deduction failed.'; end if;

  insert into public.wallet_ledger(user_id, entry_type, coin_delta, source_id, idempotency_key)
  values (p_sender_id, 'gift_spend', -p_coins, p_request_id::text,
    'live-gift:' || p_request_id::text);

  v_fee := floor((p_coins::numeric * v_basis_points) / 10000)::integer;
  v_net := p_coins - v_fee;

  insert into public.live_room_gifts(request_id, room_id, sender_id, creator_id, gift_name, coins)
  values (p_request_id, p_room_id, p_sender_id, v_creator_id, p_gift_name, p_coins);

  insert into private.platform_live_coin_ledger(
    request_id, sender_id, creator_id, room_id, gross_coins,
    platform_fee_coins, creator_net_coins, commission_basis_points
  ) values (
    p_request_id, p_sender_id, v_creator_id, p_room_id, p_coins,
    v_fee, v_net, v_basis_points
  );

  return jsonb_build_object(
    'success', true, 'duplicate', false, 'remaining_coins', v_balance,
    'gift_name', p_gift_name, 'coins_deducted', p_coins,
    'platform_fee_coins', v_fee, 'creator_net_coins', v_net,
    'commission_basis_points', v_basis_points
  );
end;
$function$;

revoke all on function public.send_live_room_gift_secure(uuid, uuid, text, integer, uuid) from public;
revoke all on function public.send_live_room_gift_secure(uuid, uuid, text, integer, uuid) from anon;
revoke all on function public.send_live_room_gift_secure(uuid, uuid, text, integer, uuid) from authenticated;
grant execute on function public.send_live_room_gift_secure(uuid, uuid, text, integer, uuid) to service_role;
