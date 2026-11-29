create table if not exists public.app_runtime_config (
  id smallint primary key default 1 check (id = 1),
  config jsonb not null default '{}'::jsonb,
  config_version bigint not null default 1 check (config_version > 0),
  updated_at timestamptz not null default now(),
  updated_by uuid null
);

alter table public.app_runtime_config enable row level security;
alter table public.app_runtime_config force row level security;

drop policy if exists app_runtime_config_public_read on public.app_runtime_config;
create policy app_runtime_config_public_read
  on public.app_runtime_config
  for select
  to anon, authenticated
  using (true);

revoke all on public.app_runtime_config from public, anon, authenticated;
grant select on public.app_runtime_config to anon, authenticated;

insert into public.app_runtime_config (id, config, config_version)
values (
  1,
  '{"announcement_enabled":false,"announcement_text":"","feed_autoplay":true,"live_enabled":true,"upload_enabled":true,"creator_ai_enabled":true}'::jsonb,
  1
)
on conflict (id) do nothing;
