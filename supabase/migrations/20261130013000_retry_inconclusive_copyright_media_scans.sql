create or replace function private.claim_copyright_media_scan_jobs(p_limit integer default 5)
returns table(job_id uuid, video_id uuid, user_id text, stream_video_id text, attempt integer)
language plpgsql
security definer
set search_path = pg_catalog, public, private
as $$
begin
  if p_limit < 1 or p_limit > 10 then
    raise exception 'Batch size must be between 1 and 10';
  end if;
  return query
  with picked as (
    select j.id
      from private.copyright_media_scan_jobs j
     where (j.status in ('pending','failed','inconclusive') and j.attempts < 5)
        or (j.status = 'scanning' and j.updated_at < now() - interval '20 minutes' and j.attempts < 5)
     order by j.created_at
     for update skip locked
     limit p_limit
  ), claimed as (
    update private.copyright_media_scan_jobs j
       set status='scanning', attempts=j.attempts+1, updated_at=now()
      from picked p
     where j.id=p.id
     returning j.id,j.video_id,j.user_id,j.stream_video_id,j.attempts
  )
  select c.id,c.video_id,c.user_id,c.stream_video_id,c.attempts from claimed c;
end;
$$;
revoke all on function private.claim_copyright_media_scan_jobs(integer) from public, anon, authenticated;
grant execute on function private.claim_copyright_media_scan_jobs(integer) to service_role;