alter table public.music_favorites add column if not exists preview_url text;
alter table public.music_favorites drop constraint if exists music_favorites_preview_https;
alter table public.music_favorites add constraint music_favorites_preview_https
  check (preview_url is null or preview_url ~ '^https://');
