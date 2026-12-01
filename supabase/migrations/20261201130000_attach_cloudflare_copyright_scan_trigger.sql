-- Attach the existing Cloudflare copyright scan enqueue function to new and
-- provider-identity-updated video rows. The trigger forces the video private
-- until the signed worker completes the fingerprint review.
drop trigger if exists trg_enqueue_cloudflare_copyright_media_scan on public.videos;

create trigger trg_enqueue_cloudflare_copyright_media_scan
after insert or update of video_provider, provider_video_id
on public.videos
for each row
execute function public.enqueue_cloudflare_copyright_media_scan();
