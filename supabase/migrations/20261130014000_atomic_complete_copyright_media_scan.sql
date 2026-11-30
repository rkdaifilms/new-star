create or replace function private.complete_copyright_media_scan_job(
  p_job_id uuid,
  p_video_id uuid,
  p_stream_video_id text,
  p_provider_event_id text,
  p_status text,
  p_result jsonb default '{}'::jsonb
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
  if length(coalesce(p_provider_event_id,'')) < 3 or length(p_provider_event_id) > 180 then
    raise exception 'Invalid copyright scan event ID';
  end if;

  select * into v_job from private.copyright_media_scan_jobs
   where id=p_job_id for update;
  if not found or v_job.video_id is distinct from p_video_id
     or v_job.stream_video_id is distinct from p_stream_video_id then
    raise exception 'Copyright scan job or media identity mismatch';
  end if;

  if v_job.status <> 'scanning' then
    if v_job.provider_event_id=p_provider_event_id and v_job.status=p_status then
      return jsonb_build_object('ok',true,'duplicate',true,'status',p_status);
    end if;
    raise exception 'Copyright scan job is not currently claimed';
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
   where id=p_job_id;

  return jsonb_build_object('ok',true,'duplicate',false,'status',p_status,
    'video_private',p_status<>'passed');
end;
$$;
revoke all on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb) from public, anon, authenticated;
grant execute on function private.complete_copyright_media_scan_job(uuid,uuid,text,text,text,jsonb) to service_role;