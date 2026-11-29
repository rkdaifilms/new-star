create table if not exists public.support_tickets (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  category text not null check (category in ('account','login','upload','playback','profile','live','payments','privacy','bug','safety','other')),
  subject text not null check (char_length(subject) between 4 and 140),
  description text not null check (char_length(description) between 10 and 4000),
  status text not null default 'open' check (status in ('open','in_progress','waiting_for_user','resolved','closed')),
  priority text not null default 'normal' check (priority in ('low','normal','high','urgent')),
  assigned_to uuid references auth.users(id),
  resolution text check (resolution is null or char_length(resolution)<=2000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  resolved_at timestamptz
);
create index if not exists support_tickets_user_created_idx on public.support_tickets(user_id,created_at desc);
create index if not exists support_tickets_status_created_idx on public.support_tickets(status,priority,created_at);
alter table public.support_tickets enable row level security;
drop policy if exists support_tickets_read_own on public.support_tickets;
create policy support_tickets_read_own on public.support_tickets for select to authenticated using (user_id=(select auth.uid()));
revoke all on public.support_tickets from anon, authenticated;
grant select on public.support_tickets to authenticated;
grant all on public.support_tickets to service_role;
