create or replace function private.record_live_gift_creator_earning()
returns trigger language plpgsql security definer set search_path='' as $function$
begin
  insert into public.creator_gift_earnings(
    request_id,creator_id,sender_id,video_id,gift_name,coins,gross_coins,
    platform_fee_coins,source_type,live_room_id
  )
  select new.request_id,new.creator_id::text,new.sender_id::text,null,
    g.gift_name,new.creator_net_coins,new.gross_coins,new.platform_fee_coins,
    'live_room',new.room_id
  from public.live_room_gifts g
  where g.request_id=new.request_id and new.creator_net_coins>0
  on conflict(request_id) do nothing;
  return new;
end;$function$;
revoke all on function private.record_live_gift_creator_earning() from public,anon,authenticated;
