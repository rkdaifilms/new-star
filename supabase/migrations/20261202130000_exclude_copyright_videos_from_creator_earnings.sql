-- Prevent copyright-flagged videos from contributing creator gifts or monetization views.
-- This migration does not alter video upload, storage, publish, or playback flows.

create or replace function private.is_video_copyright_monetization_blocked(p_video_id text)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.videos v
    where v.id::text = p_video_id
      and (
        coalesce(v.music_copyright_strike, false)
        or coalesce(v.creator_monetization_excluded, false)
        or coalesce(v.music_copyright_status, 'clear') in ('quarantined', 'needs_replacement')
        or coalesce(v.copyright_scan_status, '') = 'match_found'
      )
  );
$$;

revoke all on function private.is_video_copyright_monetization_blocked(text) from public, anon, authenticated;
grant execute on function private.is_video_copyright_monetization_blocked(text) to service_role;

create or replace function private.guard_copyright_video_monetization_rows()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_video_id text;
begin
  v_video_id := to_jsonb(new)->>'video_id';
  if v_video_id is null or v_video_id = '' then
    return new;
  end if;

  if private.is_video_copyright_monetization_blocked(v_video_id) then
    if tg_table_schema = 'public' and tg_table_name = 'creator_gift_earnings' then
      raise exception 'Gifts are disabled for this copyright-flagged video.';
    elsif tg_table_schema = 'private' and tg_table_name = 'video_view_dedupe' then
      -- Keep the dedupe row so the normal public view counter still works,
      -- but make it ineligible for short-view monetization aggregation.
      new.video_type := 'copyright_excluded';
      return new;
    elsif tg_table_schema = 'private'
      and tg_table_name = 'video_engagement_events'
      and to_jsonb(new)->>'event_type' = 'watch' then
      -- Watch events feed engagement scoring; do not record watch-credit signals
      -- for copyright-excluded videos. Likes/comments/completions remain untouched.
      return null;
    end if;
    -- Suppress only creator watch-time credit. Playback and watch sessions continue.
    return null;
  end if;

  return new;
end;
$$;

revoke all on function private.guard_copyright_video_monetization_rows() from public, anon, authenticated;

drop trigger if exists guard_copyright_video_gift_earnings on public.creator_gift_earnings;
create trigger guard_copyright_video_gift_earnings
before insert or update of video_id on public.creator_gift_earnings
for each row execute function private.guard_copyright_video_monetization_rows();

drop trigger if exists guard_copyright_video_watch_daily on private.creator_watch_daily;
create trigger guard_copyright_video_watch_daily
before insert or update on private.creator_watch_daily
for each row execute function private.guard_copyright_video_monetization_rows();

drop trigger if exists guard_copyright_video_watch_engagement on private.video_engagement_events;
create trigger guard_copyright_video_watch_engagement
before insert on private.video_engagement_events
for each row execute function private.guard_copyright_video_monetization_rows();

alter table private.video_view_dedupe
  drop constraint if exists video_view_dedupe_video_type_check;
alter table private.video_view_dedupe
  add constraint video_view_dedupe_video_type_check
  check (video_type in ('short', 'long', 'copyright_excluded'));

drop trigger if exists guard_copyright_video_view_dedupe on private.video_view_dedupe;
create trigger guard_copyright_video_view_dedupe
before insert or update on private.video_view_dedupe
for each row execute function private.guard_copyright_video_monetization_rows();

-- Remove only historical monetization counters tied to videos already flagged.
delete from private.creator_watch_daily d
using public.videos v
where v.id = d.video_id
  and (
    coalesce(v.music_copyright_strike, false)
    or coalesce(v.creator_monetization_excluded, false)
    or coalesce(v.music_copyright_status, 'clear') in ('quarantined', 'needs_replacement')
    or coalesce(v.copyright_scan_status, '') = 'match_found'
  );

update private.video_view_dedupe d
set video_type = 'copyright_excluded'
from public.videos v
where v.id = d.video_id
  and (
    coalesce(v.music_copyright_strike, false)
    or coalesce(v.creator_monetization_excluded, false)
    or coalesce(v.music_copyright_status, 'clear') in ('quarantined', 'needs_replacement')
    or coalesce(v.copyright_scan_status, '') = 'match_found'
  );
