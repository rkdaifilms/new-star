-- Bind heartbeat refreshes to the exact claimed attempt.
-- The worker already sends p_attempt; the original one-argument RPC did not accept it.
create or replace function private.heartbeat_copyright_media_scan_job(
  p_job_id uuid,
  p_attempt integer
)
returns boolean
language plpgsql
security definer
set search_path = pg_catalog, public, private
as $$
begin
  if p_attempt is null or p_attempt < 1 or p_attempt > 5 then
    return false;
  end if;

  update private.copyright_media_scan_jobs
     set updated_at = now()
   where id = p_job_id
     and status = 'scanning'
     and attempts = p_attempt;

  return found;
end;
$$;

revoke all on function private.heartbeat_copyright_media_scan_job(uuid, integer)
  from public, anon, authenticated;
grant execute on function private.heartbeat_copyright_media_scan_job(uuid, integer)
  to service_role;
