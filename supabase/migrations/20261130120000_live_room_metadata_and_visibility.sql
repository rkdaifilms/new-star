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
