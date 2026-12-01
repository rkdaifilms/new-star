-- The database already has videos_enqueue_cloudflare_copyright_scan AFTER INSERT.
-- Remove the redundant trigger introduced during the native upload integration.
drop trigger if exists trg_enqueue_cloudflare_copyright_media_scan on public.videos;
