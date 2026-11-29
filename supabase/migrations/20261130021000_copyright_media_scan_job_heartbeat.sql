create or replace function private.heartbeat_copyright_media_scan_job(p_job_id uuid)
returns boolean
language plpgsql
security definer
set search_path = pg_catalog, public, private
as $$
begin
  update private.copyright_media_scan_jobs
     set updated_at = now()
   where id = p_job_id
     and status = 'scanning'
     and attempts <= 5;
  return found;
end;
$$;
revoke all on function private.heartbeat_copyright_media_scan_job(uuid) from public, anon, authenticated;
grant execute on function private.heartbeat_copyright_media_scan_job(uuid) to service_role;
