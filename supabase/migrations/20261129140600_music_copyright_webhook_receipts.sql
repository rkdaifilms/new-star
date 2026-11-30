create table if not exists private.music_copyright_webhook_events (
  id uuid primary key default gen_random_uuid(),
  provider text not null,
  external_event_id text not null,
  track_id uuid references public.licensed_music_tracks(id) on delete set null,
  claim_id uuid references private.music_copyright_claims(id) on delete set null,
  processing_status text not null default 'received' check (processing_status in ('received','processed','failed')),
  failure_reason text,
  received_at timestamptz not null default now(),
  processed_at timestamptz,
  unique(provider,external_event_id)
);
alter table private.music_copyright_webhook_events enable row level security;
revoke all on private.music_copyright_webhook_events from public,anon,authenticated;
grant all on private.music_copyright_webhook_events to service_role;
create index if not exists music_copyright_webhook_events_status_idx
  on private.music_copyright_webhook_events(processing_status,received_at desc);
