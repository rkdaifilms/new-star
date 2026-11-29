-- Bind every worker operation to the exact claim attempt.
-- A worker whose lease was reclaimed must not refresh or complete the newer worker's job.
drop function if exists private.heartbeat_copyright_media_scan_job(uuid);
create or replace function private.heartbeat_copyright_media_scan_job(
  p_job_id uuid,
  p_attempt integer
)
returns boolean
language plpgsql
security definer
set search_path = pg_catalog, private
as $$
declare
  v_updated integer;
begin
  if p_attempt < 1 then
    return false;
  end if;
  update private.copyright_media_scan_jobs
     set updated_at = now()
   where id = p_job_id
     and status = 'scanning'
     and attempts = p_attempt;
  get diagnostics v_updated = row_count;
  return v_updated = 1;
end;
$$;
revoke all on function private.heartbeat_copyright_media_scan_job(uuid, integer)
  from public, anon, authenticated;
grant execute on function private.heartbeat_copyright_media_scan_job(uuid, integer)
  to service_role;

drop function if exists private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb);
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
     set visibility = case when p_status='passed' then v_job.original_visibility else 'private' end,
         processing_status = case when p_status='passed' then 'published' else 'processing' end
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
    'video_private',p_status<>'passed');
end;
$$;
revoke all on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer)
  from public, anon, authenticated;
grant execute on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb,integer)
  to service_role;
