-- Persist creator-facing metadata for both standard LIVE and Gaming LIVE.
alter table public.live_rooms
  add column if not exists room_description text not null default '',
  add column if not exists hashtags text not null default '',
  add column if not exists affiliate_url text,
  add column if not exists location_name text,
  add column if not exists visibility text not null default 'public',
  add column if not exists capture_width integer not null default 1920,
  add column if not exists capture_height integer not null default 1080;

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'live_rooms_visibility_check') then
    alter table public.live_rooms add constraint live_rooms_visibility_check
      check (visibility in ('public', 'private'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'live_rooms_capture_resolution_check') then
    alter table public.live_rooms add constraint live_rooms_capture_resolution_check
      check ((capture_width = 1280 and capture_height = 720) or
             (capture_width = 1920 and capture_height = 1080));
  end if;
end $$;

create index if not exists live_rooms_public_active_started_idx
  on public.live_rooms (started_at desc)
  where is_live = true and visibility = 'public';

-- Apply a restrictive guard as well as a permissive policy so an older broad
-- SELECT policy cannot expose private room metadata through PostgREST.
create or replace function public.can_view_live_room(
  p_room_id uuid,
  p_creator_id text,
  p_visibility text
) returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select
    coalesce(p_visibility, 'public') = 'public'
    or p_creator_id = auth.uid()::text
    or exists (
      select 1
      from public.live_room_participants participant
      where participant.room_id = p_room_id
        and participant.user_id = auth.uid()::text
        and participant.status = 'admitted'
    );
$$;

revoke all on function public.can_view_live_room(uuid, text, text) from public;
grant execute on function public.can_view_live_room(uuid, uuid, text) to anon, authenticated;

alter table public.live_rooms enable row level security;

drop policy if exists live_rooms_visibility_select on public.live_rooms;
create policy live_rooms_visibility_select
  on public.live_rooms
  as permissive
  for select
  to anon, authenticated
  using (public.can_view_live_room(id, creator_id, visibility));

drop policy if exists live_rooms_visibility_guard on public.live_rooms;
create policy live_rooms_visibility_guard
  on public.live_rooms
  as restrictive
  for select
  to anon, authenticated
  using (public.can_view_live_room(id, creator_id, visibility));
