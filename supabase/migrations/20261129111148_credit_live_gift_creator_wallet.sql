create or replace function private.record_live_gift_creator_earning()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_creator_username text;
begin
  if new.creator_net_coins > 0 then
    select coalesce(nullif(username, ''), 'New Star Creator')
      into v_creator_username
    from public.profiles
    where user_id = new.creator_id::text
    limit 1;
    v_creator_username := coalesce(v_creator_username, 'New Star Creator');

    insert into public.user_wallets(user_id, username, coin_balance)
    values (new.creator_id::text, v_creator_username, new.creator_net_coins)
    on conflict (user_id) do update
      set coin_balance = coalesce(public.user_wallets.coin_balance, 0) + excluded.coin_balance;

    insert into public.wallet_ledger(
      user_id, entry_type, coin_delta, source_id, idempotency_key
    ) values (
      new.creator_id, 'gift_earning', new.creator_net_coins,
      new.request_id::text, 'live-gift-earning:' || new.request_id::text
    );
  end if;

  insert into public.creator_gift_earnings(
    request_id, creator_id, sender_id, video_id, gift_name,
    coins, gross_coins, platform_fee_coins, source_type, live_room_id
  )
  select
    new.request_id, new.creator_id::text, new.sender_id::text, null,
    g.gift_name, new.creator_net_coins, new.gross_coins,
    new.platform_fee_coins, 'live_room', new.room_id
  from public.live_room_gifts g
  where g.request_id = new.request_id
    and new.creator_net_coins > 0
  on conflict (request_id) do nothing;

  return new;
end;
$function$;
