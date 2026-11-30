create table if not exists public.music_copyright_scan_sessions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  provider text not null default 'acrcloud',
  scan_status text not null check (scan_status in ('no_match','match_found','no_audio_track','unavailable','inconclusive','provider_error','scan_error')),
  publish_allowed boolean not null default false,
  hold_upload boolean not null default true,
  matched boolean not null default false,
  matches jsonb not null default '[]'::jsonb,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '24 hours'),
  consumed_at timestamptz,
  video_id uuid
);
create index if not exists music_copyright_scan_sessions_user_created_idx
  on public.music_copyright_scan_sessions(user_id, created_at desc);
alter table public.music_copyright_scan_sessions alter column expires_at set default (now() + interval '24 hours');
alter table public.music_copyright_scan_sessions enable row level security;
revoke all on public.music_copyright_scan_sessions from public, anon, authenticated;
grant all on public.music_copyright_scan_sessions to service_role;

alter table public.videos
  add column if not exists copyright_scan_id uuid
  references public.music_copyright_scan_sessions(id) on delete set null;

create or replace function public.enforce_video_copyright_scan_session()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  v_scan public.music_copyright_scan_sessions%rowtype;
  v_track public.licensed_music_tracks%rowtype;
  v_existing_user_id text;
begin
  -- Metadata-only edits do not need another fingerprint scan. Any change to
  -- the underlying media identity or attached catalog track does.
  if tg_op = 'UPDATE'
     and new.video_url is not distinct from old.video_url
     and new.video_provider is not distinct from old.video_provider
     and new.provider_video_id is not distinct from old.provider_video_id
     and new.licensed_music_track_id is not distinct from old.licensed_music_track_id then
    return new;
  end if;

  if auth.uid() is null or auth.uid()::text is distinct from new.user_id then
    raise exception 'Authenticated video owner required for copyright scan';
  end if;

  -- Cloudflare TUS finalization is retried after process death. A duplicate
  -- ON CONFLICT DO NOTHING insert must not consume the one-time scan again.
  if new.video_provider = 'cloudflare' and new.provider_video_id is not null then
    select user_id into v_existing_user_id
      from public.videos
     where video_provider = 'cloudflare'
       and provider_video_id = new.provider_video_id
     limit 1;
    if found then
      if v_existing_user_id is distinct from new.user_id then
        raise exception 'Cloudflare video ID is already owned by another account';
      end if;
      return new;
    end if;
  end if;

  if new.licensed_music_track_id is not null then
    select * into v_track
      from public.licensed_music_tracks
     where id = new.licensed_music_track_id
     for share;
    if not found
       or v_track.is_active is distinct from true
       or v_track.license_status <> 'approved'
       or v_track.copyright_quarantined is distinct from false
       or v_track.catalog_distribution_allowed is distinct from true
       or v_track.video_synchronization_allowed is distinct from true
       or (v_track.license_expires_at is not null and v_track.license_expires_at <= now()) then
      raise exception 'Selected catalog music is not approved for video synchronization';
    end if;
  end if;

  if new.copyright_scan_id is null then
    raise exception 'Copyright scan is required before publishing this video';
  end if;

  select * into v_scan from public.music_copyright_scan_sessions
   where id = new.copyright_scan_id for update;
  if not found
     or v_scan.user_id is distinct from auth.uid()
     or v_scan.scan_status <> 'no_match'
     or v_scan.publish_allowed is distinct from true
     or v_scan.hold_upload is distinct from false
     or v_scan.matched is distinct from false
     or v_scan.expires_at <= now()
     or v_scan.consumed_at is not null then
    raise exception 'Copyright scan is missing, expired, already used, or requires review';
  end if;

  update public.music_copyright_scan_sessions
     set consumed_at = now(), video_id = new.id
   where id = v_scan.id;
  return new;
end;
$$;
revoke all on function public.enforce_video_copyright_scan_session() from public, anon, authenticated;

drop trigger if exists videos_enforce_copyright_scan_session on public.videos;
create trigger videos_enforce_copyright_scan_session
before insert or update of video_url, video_provider, provider_video_id, licensed_music_track_id on public.videos
for each row execute function public.enforce_video_copyright_scan_session();
