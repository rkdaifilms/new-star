alter table public.creator_gift_earnings
  alter column video_id drop not null;

alter table public.creator_gift_earnings
  add column if not exists source_type text not null default 'video',
  add column if not exists live_room_id uuid references public.live_rooms(id) on delete set null;

do $migration$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.creator_gift_earnings'::regclass
      and conname = 'creator_gift_earnings_source_type_check'
  ) then
    alter table public.creator_gift_earnings
      add constraint creator_gift_earnings_source_type_check
      check (source_type in ('video', 'live_room')) not valid;
  end if;
end;
$migration$;

alter table public.creator_gift_earnings
  validate constraint creator_gift_earnings_source_type_check;

create index if not exists creator_gift_earnings_live_room_idx
  on public.creator_gift_earnings(live_room_id, created_at desc)
  where live_room_id is not null;

create or replace function private.record_live_gift_creator_earning()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
begin
  if new.creator_net_coins > 0 then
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
    on conflict (request_id) do nothing;
  end if;
  return new;
end;
$function$;

revoke all on function private.record_live_gift_creator_earning() from public;
revoke all on function private.record_live_gift_creator_earning() from anon;
revoke all on function private.record_live_gift_creator_earning() from authenticated;
