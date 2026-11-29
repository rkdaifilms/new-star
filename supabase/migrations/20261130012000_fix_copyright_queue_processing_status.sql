create or replace function public.enqueue_cloudflare_copyright_media_scan()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public, private
as $$
begin
  if new.video_provider = 'cloudflare'
     and new.provider_video_id is not null
     and length(trim(new.provider_video_id)) > 0 then
    insert into private.copyright_media_scan_jobs(
      video_id, user_id, stream_video_id, original_visibility, status
    ) values (
      new.id, new.user_id, new.provider_video_id,
      new.visibility, 'pending'
    )
    on conflict (video_id) do nothing;
    -- processing_status remains a valid enum value; the queue state carries
    -- the copyright hold, while visibility is forced private.
    update public.videos
       set visibility = 'private',
           processing_status = 'processing'
     where id = new.id;
  end if;
  return new;
end;
$$;
revoke all on function public.enqueue_cloudflare_copyright_media_scan() from public, anon, authenticated;