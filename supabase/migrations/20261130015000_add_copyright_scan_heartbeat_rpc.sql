-- Keep active copyright scan leases alive while the trusted worker processes media.
-- Only currently scanning jobs can be refreshed; terminal jobs are never reopened.
create or replace function private.heartbeat_copyright_media_scan_job(p_job_id uuid)
returns boolean
language plpgsql
security definer
set search_path = pg_catalog, private
as $$
declare
  v_updated integer;
begin
  update private.copyright_media_scan_jobs
     set updated_at = now()
   where id = p_job_id
     and status = 'scanning';

  get diagnostics v_updated = row_count;
  return v_updated = 1;
end;
$$;

revoke all on function private.heartbeat_copyright_media_scan_job(uuid)
  from public, anon, authenticated;
grant execute on function private.heartbeat_copyright_media_scan_job(uuid)
  to service_role;
