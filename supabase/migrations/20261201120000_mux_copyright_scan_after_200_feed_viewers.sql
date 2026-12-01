-- Defer media fingerprint scanning until 200 distinct feed viewers have actually seen a video.
-- Queue rows are unique per video; upload and playback remain independent from scan completion.

alter table private.copyright_media_scan_jobs
  add column if not exists media_provider text not null default 'cloudflare';

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid='private.copyright_media_scan_jobs'::regclass
      and conname='copyright_media_scan_jobs_media_provider_check'
  ) then
    alter table private.copyright_media_scan_jobs
      add constraint copyright_media_scan_jobs_media_provider_check
      check (media_provider in ('cloudflare','mux'));
  end if;
end $$;

-- The old Cloudflare insert trigger queued immediately and hid the video.
-- Both actions now happen only after the initial 200 distinct feed viewers.
drop trigger if exists videos_enqueue_cloudflare_copyright_scan on public.videos;

create or replace function private.enqueue_video_copyright_scan_after_initial_cohort()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_video public.videos%rowtype;
  v_viewers bigint;
  v_provider text;
begin
  if new.surface not in ('short_feed','long_feed') then return new; end if;

  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext(new.video_id::text));

  select * into v_video
    from public.videos
   where id=new.video_id
   for update;
  if not found
     or v_video.video_provider not in ('cloudflare','mux')
     or nullif(btrim(coalesce(v_video.provider_video_id,'')),'') is null
     or coalesce(v_video.processing_status,'published') <> 'published'
     or coalesce(v_video.visibility,'public') not in ('public','unlisted')
     or coalesce(v_video.audience_type,'all') <> 'all' then
    return new;
  end if;

  -- Explicit upload format wins over duration. New Star Shorts may be up to 3 minutes.
  if v_video.video_type not in ('short','long','square')
     and v_video.duration_seconds is not null
     and v_video.duration_seconds > 180 then
    return new;
  end if;

  select count(distinct viewer_id) into v_viewers
    from private.video_feed_impressions
   where video_id=new.video_id
     and surface in ('short_feed','long_feed');

  if v_viewers < 200 then return new; end if;

  v_provider := v_video.video_provider;
  insert into private.copyright_media_scan_jobs(
    video_id,user_id,stream_video_id,original_visibility,status,media_provider
  ) values (
    v_video.id,v_video.user_id,v_video.provider_video_id,v_video.visibility,'pending',v_provider
  )
  on conflict (video_id) do nothing;

  if found then
    update public.videos
       set creator_monetization_excluded=true
     where id=v_video.id;
  end if;

  return new;
end;
$function$;

revoke all on function private.enqueue_video_copyright_scan_after_initial_cohort()
  from public,anon,authenticated;

drop trigger if exists video_enqueue_copyright_after_initial_cohort on private.video_feed_impressions;
create trigger video_enqueue_copyright_after_initial_cohort
after insert on private.video_feed_impressions
for each row execute function private.enqueue_video_copyright_scan_after_initial_cohort();

-- Correct the upload/feed classification mismatch: explicit Short/Long metadata wins.
create or replace function public.record_video_feed_impression(p_video_id uuid, p_surface text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_viewer uuid := auth.uid();
  v_creator text;
  v_type text;
  v_stage integer := 0;
  v_target bigint := 0;
  v_status text := 'active';
  v_reached_at timestamptz;
  v_inserted integer := 0;
  v_evaluation jsonb;
begin
  if v_viewer is null then
    return jsonb_build_object('recorded',false,'reason','login_required');
  end if;
  if p_video_id is null or p_surface not in ('short_feed','long_feed','search') then
    raise exception 'Invalid feed impression';
  end if;

  select v.user_id,
    case
      when v.video_type='short' then 'short'
      when v.video_type='long' then 'long'
      when v.video_type='square' then case when coalesce(v.duration_seconds,0)<=180 then 'short' else 'long' end
      when v.duration_seconds is not null then case when v.duration_seconds<=180 and v.height>=v.width then 'short' else 'long' end
      else case when v.height is not null and v.width is not null and v.height>=v.width then 'short' else 'long' end
    end
  into v_creator,v_type
  from public.videos v
  where v.id=p_video_id
    and coalesce(v.processing_status,'published')='published'
    and coalesce(v.visibility,'public')='public'
    and coalesce(v.audience_type,'all')='all'
    and (
      (not exists(select 1 from public.profiles p where p.user_id=v.user_id and p.is_private=true)
       and not exists(select 1 from public.creator_public_profiles cp where cp.user_id=v.user_id and cp.is_private=true))
      or exists(select 1 from public.followers f where f.follower_id=v_viewer::text and f.following_id=v.user_id)
    );

  if not found then
    return jsonb_build_object('recorded',false,'reason','video_unavailable');
  end if;
  if v_creator=v_viewer::text then
    return jsonb_build_object('recorded',false,'reason','owner_view');
  end if;
  if (p_surface='short_feed' and v_type<>'short')
     or (p_surface='long_feed' and v_type<>'long') then
    raise exception 'Feed surface does not match video type';
  end if;

  if p_surface='short_feed' then
    insert into private.video_distribution_state(video_id,video_type)
    values(p_video_id,'short')
    on conflict(video_id) do nothing;

    select stage_number,stage_target,status,stage_reached_at
      into v_stage,v_target,v_status,v_reached_at
    from private.video_distribution_state
    where video_id=p_video_id
    for update;

    if v_status<>'active' then
      return jsonb_build_object('recorded',false,'reason','distribution_paused','stage',v_stage);
    end if;
    if v_reached_at is not null then
      v_evaluation:=private.evaluate_video_distribution(p_video_id);
      select stage_number,stage_target,status,stage_reached_at
        into v_stage,v_target,v_status,v_reached_at
      from private.video_distribution_state where video_id=p_video_id;
      if v_status<>'active' or v_reached_at is not null then
        return jsonb_build_object('recorded',false,'reason','stage_review_pending','stage',v_stage);
      end if;
    end if;
  end if;

  insert into private.video_feed_impressions(video_id,viewer_id,surface,stage_number)
  values(p_video_id,v_viewer,p_surface,case when p_surface='short_feed' then v_stage else 0 end)
  on conflict(video_id,viewer_id,surface) do nothing;
  get diagnostics v_inserted = row_count;

  if v_inserted=1 and p_surface='short_feed' then
    v_evaluation:=private.evaluate_video_distribution(p_video_id);
    select stage_number,stage_target,status into v_stage,v_target,v_status
    from private.video_distribution_state where video_id=p_video_id;
  end if;

  return jsonb_build_object(
    'recorded',v_inserted=1,'surface',p_surface,
    'stage',case when p_surface='short_feed' then v_stage else 0 end,
    'stage_target',case when p_surface='short_feed' then v_target else 0 end,
    'stage_status',case when p_surface='short_feed' then v_status else 'not_gated' end,
    'evaluation',v_evaluation
  );
end;
$function$;

revoke all on function public.record_video_feed_impression(uuid,text) from public,anon;
grant execute on function public.record_video_feed_impression(uuid,text) to authenticated;

-- Return media_provider to the trusted worker while preserving claim-attempt fencing.
drop function if exists private.claim_copyright_media_scan_jobs(integer);
create function private.claim_copyright_media_scan_jobs(p_limit integer default 5)
returns table(job_id uuid,video_id uuid,user_id text,stream_video_id text,attempt integer,media_provider text)
language plpgsql
security definer
set search_path = 'pg_catalog','public','private'
as $function$
begin
  if p_limit < 1 or p_limit > 10 then
    raise exception 'Batch size must be between 1 and 10';
  end if;

  update private.copyright_media_scan_jobs j
     set status='failed',
         result=coalesce(j.result,'{}'::jsonb) || jsonb_build_object(
           'worker_error','Maximum automatic scan attempts reached','failed_at',now()
         ),
         completed_at=now(),updated_at=now()
   where j.status='scanning'
     and j.updated_at < now() - interval '20 minutes'
     and j.attempts >= 5;

  return query
  with picked as (
    select j.id
      from private.copyright_media_scan_jobs j
     where j.attempts < 5
       and (
         j.status in ('pending','failed')
         or (j.status='scanning' and j.updated_at < now() - interval '20 minutes')
       )
     order by j.created_at
     for update skip locked
     limit p_limit
  ), claimed as (
    update private.copyright_media_scan_jobs j
       set status='scanning',attempts=j.attempts+1,updated_at=now()
      from picked p
     where j.id=p.id
     returning j.id,j.video_id,j.user_id,j.stream_video_id,j.attempts,j.media_provider
  )
  select c.id,c.video_id,c.user_id,c.stream_video_id,c.attempts,c.media_provider from claimed c;
end;
$function$;
revoke all on function private.claim_copyright_media_scan_jobs(integer) from public,anon,authenticated;
grant execute on function private.claim_copyright_media_scan_jobs(integer) to service_role;

-- A scan result changes only the matching video's monetization state; it never hides playback.
drop function if exists private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb);
drop function if exists private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer);
create function private.complete_copyright_media_scan_job(
  p_job_id uuid,p_video_id uuid,p_stream_video_id text,p_provider_event_id text,
  p_status text,p_result jsonb,p_attempt integer
)
returns jsonb
language plpgsql
security definer
set search_path = 'pg_catalog','public','private'
as $function$
declare
  v_job private.copyright_media_scan_jobs%rowtype;
  v_video public.videos%rowtype;
  v_now timestamptz := now();
begin
  if p_status not in ('passed','match_found','inconclusive','failed') then
    raise exception 'Invalid copyright scan result status';
  end if;
  if p_attempt < 1 or length(coalesce(p_provider_event_id,'')) < 3 or length(p_provider_event_id)>180 then
    raise exception 'Invalid copyright scan completion identity';
  end if;

  select * into v_job from private.copyright_media_scan_jobs where id=p_job_id for update;
  if not found or v_job.video_id is distinct from p_video_id
     or v_job.stream_video_id is distinct from p_stream_video_id then
    raise exception 'Copyright scan job or media identity mismatch';
  end if;

  if v_job.status<>'scanning' or v_job.attempts<>p_attempt then
    if v_job.provider_event_id=p_provider_event_id and v_job.status=p_status and v_job.attempts=p_attempt then
      return jsonb_build_object('ok',true,'duplicate',true,'status',p_status);
    end if;
    raise exception 'Copyright scan job is not currently claimed by this attempt';
  end if;

  select * into v_video from public.videos
   where id=p_video_id and user_id=v_job.user_id
     and video_provider=v_job.media_provider
     and provider_video_id=p_stream_video_id
   for update;
  if not found then raise exception 'Matching provider video row was not found'; end if;

  update public.videos
     set music_copyright_status = case
           when p_status='match_found' then 'quarantined'
           when p_status='passed' and music_copyright_claim_id is null then 'clear'
           else music_copyright_status end,
         creator_monetization_excluded = case
           when p_status<>'passed' then true
           when music_copyright_claim_id is not null
             or music_copyright_status in ('quarantined','needs_replacement') then true
           else false end
   where id=p_video_id and user_id=v_job.user_id
     and video_provider=v_job.media_provider and provider_video_id=p_stream_video_id;

  update private.copyright_media_scan_jobs
     set status=p_status,provider_event_id=p_provider_event_id,
         result=coalesce(p_result,'{}'::jsonb),completed_at=v_now,updated_at=v_now
   where id=p_job_id and attempts=p_attempt;

  return jsonb_build_object('ok',true,'duplicate',false,'status',p_status,
    'video_private',false,'monetization_excluded',(p_status<>'passed'));
end;
$function$;
revoke all on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer)
  from public,anon,authenticated;
grant execute on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer)
  to service_role;


-- Hold monetization on each new provider-hosted video until its own scan returns a no-match.
-- This is independent of the creator's account and does not affect playback.
create or replace function private.hold_video_monetization_until_copyright_scan()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
begin
  if new.video_provider in ('cloudflare','mux') then
    new.creator_monetization_excluded := true;
  end if;
  return new;
end;
$function$;

revoke all on function private.hold_video_monetization_until_copyright_scan()
  from public,anon,authenticated;

drop trigger if exists videos_hold_monetization_for_deferred_scan on public.videos;
create trigger videos_hold_monetization_for_deferred_scan
before insert on public.videos
for each row execute function private.hold_video_monetization_until_copyright_scan();

-- Backfill only videos that have not already completed an audited or background scan.
update public.videos v
   set creator_monetization_excluded=true
 where v.video_provider in ('cloudflare','mux')
   and v.copyright_scan_id is null
   and not exists (
     select 1 from private.copyright_media_scan_jobs j
     where j.video_id=v.id and j.status='passed'
   );

-- If a video already crossed the 200-viewer threshold before this migration,
-- enqueue it once now rather than waiting for a 201st impression.
insert into private.copyright_media_scan_jobs(
  video_id,user_id,stream_video_id,original_visibility,status,media_provider
)
select v.id,v.user_id,v.provider_video_id,v.visibility,'pending',v.video_provider
from public.videos v
where v.video_provider in ('cloudflare','mux')
  and nullif(btrim(coalesce(v.provider_video_id,'')),'') is not null
  and coalesce(v.processing_status,'published')='published'
  and coalesce(v.visibility,'public') in ('public','unlisted')
  and coalesce(v.audience_type,'all')='all'
  and (
    select count(distinct i.viewer_id)
    from private.video_feed_impressions i
    where i.video_id=v.id and i.surface in ('short_feed','long_feed')
  ) >= 200
on conflict(video_id) do nothing;
