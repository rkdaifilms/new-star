-- Defer fingerprint scanning until after the initial Short Feed cohort.
-- Upload/publish is no longer gated by a one-time synchronous scan session.
create or replace function public.enforce_video_copyright_scan_session()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  v_track public.licensed_music_tracks%rowtype;
  v_existing_user_id text;
begin
  if tg_op = 'UPDATE'
     and new.video_url is not distinct from old.video_url
     and new.video_provider is not distinct from old.video_provider
     and new.provider_video_id is not distinct from old.provider_video_id
     and new.licensed_music_track_id is not distinct from old.licensed_music_track_id then
    return new;
  end if;

  if auth.uid() is null or auth.uid()::text is distinct from new.user_id then
    raise exception 'Authenticated video owner required';
  end if;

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

  -- Keep the independent licensed-catalog rights check. Only the media
  -- fingerprint scan is deferred; selected music must still be licensed.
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

  -- A new upload begins unflagged. A post-distribution worker updates only
  -- this video's status and monetization exclusion if a reference match exists.
  if tg_op = 'INSERT' then
    new.music_copyright_status := 'clear';
    new.music_copyright_strike := false;
    new.creator_monetization_excluded := false;
    new.copyright_scan_id := null;
  end if;
  return new;
end;
$$;
revoke all on function public.enforce_video_copyright_scan_session() from public, anon, authenticated;
