create or replace function public.enforce_video_music_rights_before_write()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  v_track public.licensed_music_tracks%rowtype;
begin
  if new.licensed_music_track_id is null then
    return new;
  end if;

  select * into v_track
  from public.licensed_music_tracks
  where id = new.licensed_music_track_id
  for share;

  if not found then
    raise exception 'Licensed music track does not exist';
  end if;

  if v_track.is_active is distinct from true
     or v_track.copyright_quarantined is distinct from false
     or v_track.license_status is distinct from 'approved'
     or v_track.catalog_distribution_allowed is distinct from true
     or v_track.video_synchronization_allowed is distinct from true
     or v_track.content_id_status is distinct from 'verified_clear'
     or coalesce(v_track.license_id, '') not in ('cc0','pdm','by')
     or (v_track.license_expires_at is not null and v_track.license_expires_at <= now())
     or coalesce(cardinality(v_track.territory_codes), 0) = 0 then
    raise exception 'Music rights are not verified for video synchronization';
  end if;

  new.music_copyright_status := 'clear';
  new.music_copyright_claim_id := null;
  return new;
end;
$$;

drop trigger if exists videos_enforce_music_rights_before_write on public.videos;
create trigger videos_enforce_music_rights_before_write
before insert or update of licensed_music_track_id on public.videos
for each row
execute function public.enforce_video_music_rights_before_write();

create or replace function public.private_videos_when_music_rights_revoke()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
begin
  if new.is_active is distinct from true
     or new.copyright_quarantined is distinct from false
     or new.license_status is distinct from 'approved'
     or new.catalog_distribution_allowed is distinct from true
     or new.video_synchronization_allowed is distinct from true
     or new.content_id_status is distinct from 'verified_clear'
     or coalesce(new.license_id, '') not in ('cc0','pdm','by')
     or (new.license_expires_at is not null and new.license_expires_at <= now())
     or coalesce(cardinality(new.territory_codes), 0) = 0 then
    update public.videos
       set visibility = 'private',
           music_copyright_status = 'needs_replacement'
     where licensed_music_track_id = new.id
       and visibility <> 'private';
  end if;
  return new;
end;
$$;

drop trigger if exists licensed_music_revoke_linked_videos on public.licensed_music_tracks;
create trigger licensed_music_revoke_linked_videos
after update of is_active, copyright_quarantined, license_status,
  catalog_distribution_allowed, video_synchronization_allowed,
  content_id_status, license_id, license_expires_at, territory_codes
on public.licensed_music_tracks
for each row
execute function public.private_videos_when_music_rights_revoke();

revoke all on function public.enforce_video_music_rights_before_write() from public, anon, authenticated;
revoke all on function public.private_videos_when_music_rights_revoke() from public, anon, authenticated;