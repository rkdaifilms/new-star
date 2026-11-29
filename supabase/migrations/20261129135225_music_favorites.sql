create table if not exists public.music_favorites (
  user_id uuid not null references auth.users(id) on delete cascade,
  provider text not null check (length(provider) between 1 and 80),
  provider_track_id text not null check (length(provider_track_id) between 1 and 200),
  title text not null check (length(title) between 1 and 240),
  creator text not null default '' check (length(creator) <= 180),
  preview_url text,
  source_url text,
  license_url text,
  license_id text not null default '' check (length(license_id) <= 40),
  created_at timestamptz not null default now(),
  primary key (user_id, provider, provider_track_id),
  constraint music_favorites_preview_https check (preview_url is null or preview_url ~ '^https://'),
  constraint music_favorites_source_https check (source_url is null or source_url ~ '^https://'),
  constraint music_favorites_license_https check (license_url is null or license_url ~ '^https://')
);

alter table public.music_favorites enable row level security;
revoke all on table public.music_favorites from anon;
grant select, insert, delete on table public.music_favorites to authenticated;

drop policy if exists "Users read own music favorites" on public.music_favorites;
create policy "Users read own music favorites"
  on public.music_favorites for select to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists "Users save own music favorites" on public.music_favorites;
create policy "Users save own music favorites"
  on public.music_favorites for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users remove own music favorites" on public.music_favorites;
create policy "Users remove own music favorites"
  on public.music_favorites for delete to authenticated
  using ((select auth.uid()) = user_id);

create index if not exists music_favorites_user_created_idx
  on public.music_favorites (user_id, created_at desc);
