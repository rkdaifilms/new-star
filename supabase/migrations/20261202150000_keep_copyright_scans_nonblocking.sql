-- Copyright scanning is post-publish metadata work.
-- No upload, storage, video insert, publish, processing, visibility or playback flow is changed.

create or replace function public.enqueue_cloudflare_copyright_media_scan()
returns trigger language plpgsql security definer
set search_path = pg_catalog, public, private as $$
begin
  if new.video_provider = 'cloudflare'
     and new.provider_video_id is not null
     and length(trim(new.provider_video_id)) > 0 then
    insert into private.copyright_media_scan_jobs(
      video_id,user_id,stream_video_id,original_visibility,status
    ) values (new.id,new.user_id,new.provider_video_id,new.visibility,'pending')
    on conflict (video_id) do nothing;

    -- Scan metadata only. Do not hide or unpublish the video.
    update public.videos set copyright_scan_status='pending'
     where id=new.id and user_id=new.user_id
       and video_provider='cloudflare' and provider_video_id=new.provider_video_id;
  end if;
  return new;
end;
$$;

create or replace function private.claim_copyright_media_scan_jobs(p_limit integer default 5)
returns table(job_id uuid,video_id uuid,user_id text,stream_video_id text,attempt integer)
language plpgsql security definer
set search_path=pg_catalog,public,private as $$
begin
  if p_limit < 1 or p_limit > 10 then
    raise exception 'Batch size must be between 1 and 10';
  end if;

  update private.copyright_media_scan_jobs j
     set status='failed',
         result=coalesce(j.result,'{}'::jsonb)||jsonb_build_object(
           'worker_error','Maximum automatic scan attempts reached','failed_at',now()),
         completed_at=now(),updated_at=now()
   where j.status='scanning' and j.updated_at < now()-interval '20 minutes'
     and j.attempts >= 5;

  -- Exhausted scan status is metadata only; keep published videos visible.
  update public.videos v set copyright_scan_status='failed'
   where v.id in (select j.video_id from private.copyright_media_scan_jobs j
                   where j.status='failed' and j.attempts >= 5)
     and v.video_provider='cloudflare';

  return query
  with picked as (
    select j.id from private.copyright_media_scan_jobs j
     where j.attempts < 5
       and (j.status in ('pending','failed')
         or (j.status='scanning' and j.updated_at < now()-interval '20 minutes'))
     order by j.created_at for update skip locked limit p_limit
  ), claimed as (
    update private.copyright_media_scan_jobs j
       set status='scanning',attempts=j.attempts+1,updated_at=now()
      from picked p where j.id=p.id
      returning j.id,j.video_id,j.user_id,j.stream_video_id,j.attempts
  ), mark_scan_state as (
    update public.videos v set copyright_scan_status='scanning'
      from claimed c where v.id=c.video_id and v.user_id=c.user_id
        and v.video_provider='cloudflare' and v.provider_video_id=c.stream_video_id
      returning v.id
  )
  select c.id,c.video_id,c.user_id,c.stream_video_id,c.attempts from claimed c;
end;
$$;

create or replace function private.complete_copyright_media_scan_job(
  p_job_id uuid,p_video_id uuid,p_stream_video_id text,p_provider_event_id text,
  p_status text,p_attempt integer,p_result jsonb default '{}'::jsonb
)
returns jsonb language plpgsql security definer
set search_path=pg_catalog,public,private as $$
declare
  v_job private.copyright_media_scan_jobs%rowtype;
  v_now timestamptz:=now();
  v_visibility text;
  v_processing_status text;
begin
  if p_status not in ('passed','match_found','inconclusive','failed') then
    raise exception 'Invalid copyright scan result status';
  end if;
  if p_attempt is null or p_attempt < 1 or p_attempt > 5 then
    raise exception 'Invalid copyright scan attempt';
  end if;
  if length(coalesce(p_provider_event_id,'')) < 3 or length(p_provider_event_id)>180 then
    raise exception 'Invalid copyright scan event ID';
  end if;

  select * into v_job from private.copyright_media_scan_jobs
   where id=p_job_id for update;
  if not found or v_job.video_id is distinct from p_video_id
     or v_job.stream_video_id is distinct from p_stream_video_id then
    raise exception 'Copyright scan job or media identity mismatch';
  end if;

  if v_job.status <> 'scanning' or v_job.attempts <> p_attempt then
    if v_job.provider_event_id=p_provider_event_id
       and v_job.status=p_status and v_job.attempts=p_attempt then
      return jsonb_build_object('ok',true,'duplicate',true,'status',p_status);
    end if;
    raise exception 'Copyright scan job is not currently claimed by this attempt';
  end if;

  -- Update only copyright metadata. Publish state and playback fields are preserved.
  update public.videos
     set copyright_scan_status=p_status,
         creator_monetization_excluded=
           case when p_status='match_found' then true else creator_monetization_excluded end
   where id=p_video_id and user_id=v_job.user_id
     and video_provider='cloudflare' and provider_video_id=p_stream_video_id
  returning visibility,processing_status into v_visibility,v_processing_status;
  if not found then raise exception 'Matching Cloudflare video row was not found'; end if;

  update private.copyright_media_scan_jobs
     set status=p_status,provider_event_id=p_provider_event_id,
         result=coalesce(p_result,'{}'::jsonb),completed_at=v_now,updated_at=v_now
   where id=p_job_id and attempts=p_attempt;

  return jsonb_build_object(
    'ok',true,'duplicate',false,'status',p_status,
    'video_private',v_visibility='private',
    'processing_status',v_processing_status,
    'publish_state_changed',false,
    'monetization_excluded',p_status='match_found'
  );
end;
$$;

revoke all on function public.enqueue_cloudflare_copyright_media_scan() from public,anon,authenticated;
grant execute on function public.enqueue_cloudflare_copyright_media_scan() to service_role;
revoke all on function private.claim_copyright_media_scan_jobs(integer) from public,anon,authenticated;
grant execute on function private.claim_copyright_media_scan_jobs(integer) to service_role;
revoke all on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,integer,jsonb) from public,anon,authenticated;
grant execute on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,integer,jsonb) to service_role;
