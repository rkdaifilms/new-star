create or replace function public.get_video_copyright_scan_jobs(p_video_ids uuid[])
returns table(video_id uuid, status text, original_visibility text)
language sql
stable
security definer
set search_path = pg_catalog, public, private
as $$
  select j.video_id, j.status, j.original_visibility
  from private.copyright_media_scan_jobs as j
  where j.video_id = any(coalesce(p_video_ids, array[]::uuid[]));
$$;

revoke all on function public.get_video_copyright_scan_jobs(uuid[]) from public, anon, authenticated;
grant execute on function public.get_video_copyright_scan_jobs(uuid[]) to service_role;
