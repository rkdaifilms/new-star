-- app_runtime_config already exists in this project (id boolean, version bigint, config jsonb).
-- Public clients can read the single active row; all writes go through the owner-verified Edge Function.
alter table public.app_runtime_config enable row level security;
alter table public.app_runtime_config force row level security;
drop policy if exists "Public can read active runtime config" on public.app_runtime_config;
create policy "Public can read active runtime config"
  on public.app_runtime_config for select to anon, authenticated using (id = true);
revoke insert, update, delete, truncate, references, trigger on public.app_runtime_config from anon, authenticated;
grant select on public.app_runtime_config to anon, authenticated;
