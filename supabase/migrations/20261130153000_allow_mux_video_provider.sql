alter table public.videos
  drop constraint if exists videos_video_provider_check;

alter table public.videos
  add constraint videos_video_provider_check
  check (video_provider = any (array['supabase'::text, 'cloudflare'::text, 'mux'::text]));

comment on constraint videos_video_provider_check on public.videos
  is 'Supported video storage providers: Supabase, Cloudflare Stream, and Mux Video.';
