create schema if not exists private;

create table if not exists private.copyright_media_scan_jobs (
  id uuid primary key default gen_random_uuid(),
  video_id uuid not null unique references public.videos(id) on delete cascade,
  user_id text not null,
  stream_video_id text not null,
  original_visibility text not null check (original_visibility in ('public','unlisted','private')),
  status text not null default 'pending'
    check (status in ('pending','scanning','passed','match_found','inconclusive','failed')),
  provider text not null default 'acrcloud',
  provider_event_id text,
  result jsonb not null default '{}'::jsonb,
  attempts integer not null default 0 check (attempts >= 0),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  completed_at timestamptz
);

create index if not exists copyright_media_scan_jobs_pending_idx
  on private.copyright_media_scan_jobs(status, created_at)
  where status in ('pending','scanning','inconclusive','failed');

alter table private.copyright_media_scan_jobs enable row level security;
revoke all on private.copyright_media_scan_jobs from public, anon, authenticated;

create or replace function public.enqueue_cloudflare_copyright_media_scan()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public, private
as $$
begin
  if new.video_provider = 'cloudflare'
     and new.provider_video_id is not null
     and length(trim(new.provider_video_id)) > 0 then
    insert into private.copyright_media_scan_jobs(
      video_id, user_id, stream_video_id, original_visibility, status
    ) values (
      new.id, new.user_id, new.provider_video_id,
      new.visibility, 'pending'
    )
    on conflict (video_id) do nothing;

    -- Do not expose a new Cloudflare upload until a trusted server-side
    -- worker has extracted and fingerprinted the final processed media.
    update public.videos
       set visibility = 'private',
           processing_status = 'copyright_review'
     where id = new.id;
  end if;
  return new;
end;
$$;

revoke all on function public.enqueue_cloudflare_copyright_media_scan() from public, anon, authenticated;
drop trigger if exists videos_enqueue_cloudflare_copyright_scan on public.videos;
create trigger videos_enqueue_cloudflare_copyright_scan
after insert on public.videos
for each row execute function public.enqueue_cloudflare_copyright_media_scan();