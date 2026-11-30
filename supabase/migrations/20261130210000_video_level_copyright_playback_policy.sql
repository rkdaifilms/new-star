-- Video-level copyright labels: fingerprint matches remain playable; signed rights-holder policy can allow, mute, or block.
-- A formal copyright strike is attached to the video, never automatically to the whole creator account.
alter table public.videos
  add column if not exists music_copyright_playback_policy text not null default 'review',
  add column if not exists music_copyright_strike boolean not null default false,
  add column if not exists creator_monetization_excluded boolean not null default false;

do $$ begin
  if not exists (
    select 1 from pg_constraint
    where conrelid='public.videos'::regclass
      and conname='videos_music_copyright_playback_policy_check'
  ) then
    alter table public.videos
      add constraint videos_music_copyright_playback_policy_check
      check (music_copyright_playback_policy in ('review','allow','mute','block'));
  end if;
end $$;

alter table private.music_copyright_claims
  add column if not exists playback_policy text not null default 'review',
  add column if not exists verified_rights_holder boolean not null default false;

-- Visibility is restored transactionally by process_signed_music_copyright_claim after
-- the legacy quarantine RPC has recorded the claim and revoked the catalog track.
-- A revoked catalog track no longer forces an allowed video private.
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
       set visibility = case when music_copyright_playback_policy in ('allow','mute') then visibility else 'private' end,
           music_copyright_status = case when music_copyright_playback_policy in ('allow','mute') then 'quarantined' else 'needs_replacement' end,
           creator_monetization_excluded = true
     where licensed_music_track_id = new.id;
  end if;
  return new;
end;
$$;

-- Exclude affected videos from both long-form watch-hour and short-view eligibility calculations.
do $$
declare
  v_def text;
  v_old text := 'AND coalesce(v.audience_type,''all'')=''all''';
  v_new text := 'and coalesce(v.audience_type,''all'')=''all'' and coalesce(v.creator_monetization_excluded,false)=false';
  v_count integer;
begin
  select pg_get_functiondef('public.get_creator_monetization_progress()'::regprocedure) into v_def;
  v_count := (length(v_def) - length(replace(v_def, v_old, ''))) / length(v_old);
  if v_count in (2, 4) then
    execute replace(v_def, v_old, v_new);
  elsif v_count = 0 and position(v_new in v_def) > 0 then
    null;
  else
    raise exception 'Unexpected creator monetization query; refusing unsafe eligibility migration';
  end if;
end $$;

create index if not exists videos_creator_monetization_excluded_idx
  on public.videos(creator_monetization_excluded, user_id)
  where creator_monetization_excluded = true;



-- Preserve a fingerprint-review label when the selected licensed track is also
-- validated on INSERT. Both BEFORE triggers run for new videos; the licensed
-- track trigger must not erase the copyright scan's video-level result.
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

  if new.music_copyright_status is distinct from 'quarantined' then
    new.music_copyright_status := 'clear';
  end if;
  new.music_copyright_claim_id := null;
  return new;
end;
$$;
revoke all on function public.enforce_video_music_rights_before_write() from public, anon, authenticated;

-- Process the provider claim and playback policy in one database transaction.
create or replace function public.process_signed_music_copyright_claim(
  p_track_id uuid,p_claim_reference text,p_claim_type text,p_evidence_url text,
  p_details text,p_reported_by uuid,p_playback_policy text,p_verified_rights_holder boolean
)
returns jsonb language plpgsql security definer set search_path=pg_catalog,public,private as $$
declare
  v_track public.licensed_music_tracks%rowtype;
  v_result jsonb;
  v_claim_id uuid;
  v_previous_visibility jsonb;
begin
  if p_playback_policy is null or p_playback_policy not in ('allow','mute','block') then
    raise exception 'Unsupported signed playback policy';
  end if;
  if p_track_id is null or p_claim_reference is null or p_claim_type is null
     or p_evidence_url is null or p_reported_by is null then
    raise exception 'Signed copyright claim is missing required identity or evidence fields';
  end if;
  if p_playback_policy='allow'
     and (p_claim_type <> 'rights_holder_notice' or p_verified_rights_holder is distinct from true) then
    raise exception 'Playback allow requires a verified rights-holder notice';
  end if;
  select * into v_track from public.licensed_music_tracks where id=p_track_id for update;
  if not found then raise exception 'Licensed music track not found'; end if;

  -- Snapshot each linked video's visibility before the legacy quarantine RPC.
  -- It is restored only for signed allow/mute policy, inside this same transaction.
  select coalesce(jsonb_object_agg(id::text, visibility), '{}'::jsonb)
    into v_previous_visibility
    from public.videos where licensed_music_track_id=p_track_id;
  update public.videos set music_copyright_playback_policy=p_playback_policy
   where licensed_music_track_id=p_track_id;
  v_result := public.quarantine_licensed_music_track(
    p_track_id,p_claim_reference,p_claim_type,p_evidence_url,p_details,p_reported_by
  );
  v_claim_id := nullif(v_result->>'claim_id','')::uuid;
  if v_claim_id is null then raise exception 'Copyright claim transaction returned no claim ID'; end if;
  update private.music_copyright_claims
     set playback_policy=p_playback_policy,verified_rights_holder=(p_verified_rights_holder is true)
   where id=v_claim_id;
  update public.videos v
     set visibility = case
           when p_playback_policy in ('allow','mute')
             then coalesce(v_previous_visibility->>v.id::text, v.visibility)
           else 'private'
         end,
         music_copyright_status = case
           when p_playback_policy in ('allow','mute') then 'quarantined'
           else 'needs_replacement'
         end,
         music_copyright_strike=music_copyright_strike or
           (p_verified_rights_holder is true and p_claim_type='rights_holder_notice'),
         creator_monetization_excluded=true
   where v.licensed_music_track_id=p_track_id;
  return v_result || jsonb_build_object('playback_policy',p_playback_policy,
    'verified_rights_holder',(p_verified_rights_holder is true));
end;
$$;
revoke all on function public.process_signed_music_copyright_claim(uuid,text,text,text,text,uuid,text,boolean) from public,anon,authenticated;
grant execute on function public.process_signed_music_copyright_claim(uuid,text,text,text,text,uuid,text,boolean) to service_role;


-- A fingerprint match is a video-level review label, not an automatic takedown.
-- The creator's rights attestation is still required. Publish with playback and
-- exclude the matched video from monetization until a trusted claim sets mute/block.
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
     or v_scan.scan_status not in ('no_match','match_found')
     or v_scan.publish_allowed is distinct from true
     or v_scan.hold_upload is distinct from false
     or v_scan.matched is distinct from (v_scan.scan_status = 'match_found')
     or v_scan.expires_at <= now()
     or v_scan.consumed_at is not null then
    raise exception 'Copyright scan is missing, expired, already used, or requires review';
  end if;

  if v_scan.scan_status = 'match_found' then
    new.music_copyright_status := 'quarantined';
    new.music_copyright_playback_policy := 'review';
    new.music_copyright_strike := false;
    new.creator_monetization_excluded := true;
  else
    new.music_copyright_status := 'clear';
    new.music_copyright_playback_policy := 'review';
    new.music_copyright_strike := false;
    new.creator_monetization_excluded := false;
  end if;

  update public.music_copyright_scan_sessions
     set consumed_at = now(), video_id = new.id
   where id = v_scan.id;
  return new;
end;
$$;
revoke all on function public.enforce_video_copyright_scan_session() from public, anon, authenticated;

-- Cloudflare background scans follow the same policy as the synchronous scanner:
-- "passed" is an initial no-match result; "match_found" publishes with a badge,
-- while inconclusive/failed jobs remain private. ACRCloud matches never create strikes.
create or replace function private.complete_copyright_media_scan_job(
  p_job_id uuid,
  p_video_id uuid,
  p_stream_video_id text,
  p_provider_event_id text,
  p_status text,
  p_result jsonb,
  p_attempt integer
)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, private
as $$
declare
  v_job private.copyright_media_scan_jobs%rowtype;
  v_now timestamptz := now();
begin
  if p_status not in ('passed','match_found','inconclusive','failed') then
    raise exception 'Invalid copyright scan result status';
  end if;
  if p_attempt < 1 then
    raise exception 'Invalid copyright scan attempt';
  end if;
  if length(coalesce(p_provider_event_id,'')) < 3 or length(p_provider_event_id) > 180 then
    raise exception 'Invalid copyright scan event ID';
  end if;

  select * into v_job from private.copyright_media_scan_jobs
   where id=p_job_id for update;
  if not found or v_job.video_id is distinct from p_video_id
     or v_job.stream_video_id is distinct from p_stream_video_id then
    raise exception 'Copyright scan job or media identity mismatch';
  end if;

  if v_job.status <> 'scanning' or v_job.attempts <> p_attempt then
    if v_job.provider_event_id=p_provider_event_id and v_job.status=p_status
       and v_job.attempts=p_attempt then
      return jsonb_build_object('ok',true,'duplicate',true,'status',p_status);
    end if;
    raise exception 'Copyright scan job is not currently claimed by this attempt';
  end if;

  update public.videos
     set visibility = case when p_status in ('passed','match_found') then v_job.original_visibility else 'private' end,
         processing_status = case when p_status in ('passed','match_found') then 'published' else 'processing' end,
         music_copyright_status = case when p_status='match_found' then 'quarantined' else 'clear' end,
         music_copyright_playback_policy = 'review',
         music_copyright_strike = false,
         creator_monetization_excluded = (p_status='match_found')
   where id=p_video_id and user_id=v_job.user_id
     and video_provider='cloudflare' and provider_video_id=p_stream_video_id;
  if not found then
    raise exception 'Matching Cloudflare video row was not found';
  end if;

  update private.copyright_media_scan_jobs
     set status=p_status, provider_event_id=p_provider_event_id,
         result=coalesce(p_result,'{}'::jsonb), completed_at=v_now, updated_at=v_now
   where id=p_job_id and attempts=p_attempt;

  return jsonb_build_object('ok',true,'duplicate',false,'status',p_status,
    'video_private',p_status not in ('passed','match_found'),
    'playback_policy','review',
    'monetization_excluded',(p_status='match_found'));
end;
$$;
revoke all on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer)
  from public, anon, authenticated;
grant execute on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer)
  to service_role;
