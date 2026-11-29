alter table public.licensed_music_tracks
  add column if not exists license_id text not null default '',
  add column if not exists license_version text not null default '',
  add column if not exists license_url text,
  add column if not exists source_url text,
  add column if not exists attribution_text text not null default '',
  add column if not exists content_id_status text not null default 'unknown',
  add column if not exists content_id_evidence_url text;

alter table public.licensed_music_tracks
  drop constraint if exists licensed_music_tracks_content_id_status_check;
alter table public.licensed_music_tracks
  add constraint licensed_music_tracks_content_id_status_check
  check (content_id_status in ('unknown','not_registered','verified_clear','registered','claim_reported'));

alter table private.music_catalog_rights_reviews
  add column if not exists license_id text not null default '',
  add column if not exists license_version text not null default '',
  add column if not exists attribution_text text not null default '',
  add column if not exists commercial_use_allowed boolean not null default false,
  add column if not exists modification_allowed boolean not null default false,
  add column if not exists content_id_status text not null default 'unknown',
  add column if not exists content_id_evidence_url text;

alter table private.music_catalog_rights_reviews
  drop constraint if exists music_catalog_rights_reviews_content_id_status_check;
alter table private.music_catalog_rights_reviews
  add constraint music_catalog_rights_reviews_content_id_status_check
  check (content_id_status in ('unknown','not_registered','verified_clear','registered','claim_reported'));

create table if not exists private.music_catalog_rights_review_events (
  id uuid primary key default gen_random_uuid(),
  review_id uuid references private.music_catalog_rights_reviews(id) on delete set null,
  track_id uuid references public.licensed_music_tracks(id) on delete set null,
  actor_id uuid references auth.users(id) on delete set null,
  event_type text not null check (event_type in ('submitted','approved','rejected','suspended','restored')),
  reason text not null default '',
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists music_catalog_rights_events_track_idx
  on private.music_catalog_rights_review_events(track_id, created_at desc);
create index if not exists music_catalog_rights_events_review_idx
  on private.music_catalog_rights_review_events(review_id, created_at desc);
alter table private.music_catalog_rights_review_events enable row level security;
revoke all on table private.music_catalog_rights_review_events from public, anon, authenticated;
grant all on table private.music_catalog_rights_review_events to service_role;
