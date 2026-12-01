-- Versioned, auditable acceptance of New Star's creator monetization terms.
-- Acceptance is per authenticated creator and per policy version; older versions
-- remain available for audit when the terms are updated.

create table if not exists public.creator_monetization_policy_acceptances (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    policy_version text not null check (length(policy_version) between 1 and 120),
    accepted_at timestamptz not null default now(),
    created_at timestamptz not null default now(),
    unique (user_id, policy_version)
);

alter table public.creator_monetization_policy_acceptances enable row level security;

drop policy if exists "Creators read own monetization policy acceptances"
    on public.creator_monetization_policy_acceptances;
create policy "Creators read own monetization policy acceptances"
    on public.creator_monetization_policy_acceptances
    for select to authenticated
    using (auth.uid() = user_id);

drop policy if exists "Creators insert own monetization policy acceptances"
    on public.creator_monetization_policy_acceptances;
create policy "Creators insert own monetization policy acceptances"
    on public.creator_monetization_policy_acceptances
    for insert to authenticated
    with check (auth.uid() = user_id);

drop policy if exists "Creators update own monetization policy acceptances"
    on public.creator_monetization_policy_acceptances;
create policy "Creators update own monetization policy acceptances"
    on public.creator_monetization_policy_acceptances
    for update to authenticated
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

grant select, insert, update
    on public.creator_monetization_policy_acceptances to authenticated;

comment on table public.creator_monetization_policy_acceptances is
    'Versioned record of creator acceptance of New Star monetization terms. Does not replace Google publisher policies or server-side monetization eligibility checks.';
