-- Measurable, staged distribution for both Standard LIVE and Gaming LIVE.
-- This migration is intentionally additive; it is not applied to the database by this commit.

create table if not exists public.live_discovery_events (
  id uuid primary key,
  room_id uuid not null references public.live_rooms(id) on delete cascade,
  viewer_id uuid not null references auth.users(id) on delete cascade,
  event_type text not null check (event_type in (
    'impression', 'enter', 'return', 'watch', 'like', 'comment', 'share', 'follow', 'hide', 'report'
  )),
  watch_seconds integer not null default 0 check (watch_seconds between 0 and 30),
  created_at timestamptz not null default now()
);

create unique index if not exists live_discovery_one_impression_per_viewer
  on public.live_discovery_events(room_id, viewer_id)
  where event_type = 'impression';

create index if not exists live_discovery_events_room_type_created
  on public.live_discovery_events(room_id, event_type, created_at desc);

create index if not exists live_discovery_events_room_viewer_type_created
  on public.live_discovery_events(room_id, viewer_id, event_type, created_at desc);

alter table public.live_discovery_events enable row level security;
revoke all on public.live_discovery_events from anon, authenticated;

create or replace function public.record_live_discovery_event(
  p_event_id uuid,
  p_room_id uuid,
  p_event_type text,
  p_watch_seconds integer default 0
) returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_user_id uuid := auth.uid();
begin
  if v_user_id is null then
    raise exception 'Authentication required';
  end if;
  if p_event_id is null or p_room_id is null
     or p_event_type is null
     or p_event_type not in ('impression','enter','watch','like','comment','share','follow','hide','report')
     or coalesce(p_watch_seconds, 0) < 0 or coalesce(p_watch_seconds, 0) > 30
     or (p_event_type <> 'watch' and coalesce(p_watch_seconds, 0) <> 0) then
    raise exception 'Invalid LIVE discovery event';
  end if;

  if not exists (
    select 1 from public.live_rooms r
    where r.id = p_room_id and r.is_live = true
      and coalesce(r.visibility, 'public') = 'public'
      and r.creator_id <> v_user_id::text
  ) then
    raise exception 'LIVE room is not available for discovery';
  end if;

  if p_event_type = 'enter' then
    if exists (
      select 1 from public.live_discovery_events recent_visit
      where recent_visit.room_id = p_room_id
        and recent_visit.viewer_id = v_user_id
        and recent_visit.event_type in ('enter', 'return')
        and recent_visit.created_at > now() - interval '60 seconds'
    ) then
      return true;
    elsif exists (
      select 1 from public.live_discovery_events previous_visit
      where previous_visit.room_id = p_room_id
        and previous_visit.viewer_id = v_user_id
        and previous_visit.event_type in ('enter', 'return')
    ) then
      p_event_type := 'return';
    end if;
  end if;

  if p_event_type = 'watch' and exists (
    select 1 from public.live_discovery_events recent
    where recent.room_id = p_room_id
      and recent.viewer_id = v_user_id
      and recent.event_type = 'watch'
      and recent.created_at > now() - interval '10 seconds'
  ) then
    return true;
  end if;

  insert into public.live_discovery_events(id, room_id, viewer_id, event_type, watch_seconds)
  values (p_event_id, p_room_id, v_user_id, p_event_type, coalesce(p_watch_seconds, 0))
  on conflict do nothing;

  return true;
end;
$$;

revoke all on function public.record_live_discovery_event(uuid, uuid, text, integer) from public, anon;
grant execute on function public.record_live_discovery_event(uuid, uuid, text, integer) to authenticated;

create or replace function public.get_live_discovery_rooms(p_limit integer default 50)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  with event_metrics as (
    select
      e.room_id,
      count(*) filter (where e.event_type = 'impression')::integer as impressions,
      count(distinct e.viewer_id) filter (where e.event_type in ('like','comment','share','follow'))::integer as positive_viewers,
      count(distinct e.viewer_id) filter (where e.event_type = 'return')::integer as returning_viewers,
      count(distinct e.viewer_id) filter (where e.event_type in ('hide','report'))::integer as negative_viewers,
      coalesce((
        select avg(viewer_watch.total_seconds)::numeric
        from (
          select sum(w.watch_seconds)::numeric as total_seconds
          from public.live_discovery_events w
          where w.room_id = e.room_id and w.event_type = 'watch'
          group by w.viewer_id
        ) viewer_watch
      ), 0) as avg_watch_seconds
    from public.live_discovery_events e
    group by e.room_id
  ),
  eligible as (
    select
      r.*,
      coalesce(m.impressions, 0) as impression_count,
      coalesce(m.positive_viewers, 0) as positive_viewers,
      coalesce(m.returning_viewers, 0) as returning_viewers,
      coalesce(m.negative_viewers, 0) as negative_viewers,
      coalesce(m.avg_watch_seconds, 0) as avg_watch_seconds,
      case
        when coalesce(m.impressions, 0) < 200 then 200
        when coalesce(m.impressions, 0) < 500
          and m.avg_watch_seconds >= 20
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.05
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.01
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.02 then 500
        when coalesce(m.impressions, 0) < 1000
          and m.avg_watch_seconds >= 25
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.07
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.02
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.015 then 1000
        when coalesce(m.impressions, 0) < 2000
          and m.avg_watch_seconds >= 30
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.08
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.025
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.01 then 2000
        when coalesce(m.impressions, 0) < 5000
          and m.avg_watch_seconds >= 35
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.09
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.03
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.01 then 5000
        when coalesce(m.impressions, 0) < 10000
          and m.avg_watch_seconds >= 40
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.10
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.04
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.008 then 10000
        when coalesce(m.impressions, 0) < 20000
          and m.avg_watch_seconds >= 45
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.10
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.045
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.005 then 20000
        when coalesce(m.impressions, 0) < 50000
          and m.avg_watch_seconds >= 50
          and m.positive_viewers::numeric / greatest(m.impressions, 1) >= 0.12
          and m.returning_viewers::numeric / greatest(m.impressions, 1) >= 0.05
          and m.negative_viewers::numeric / greatest(m.impressions, 1) < 0.005 then 50000
        else coalesce(m.impressions, 0)
      end as distribution_cap
    from public.live_rooms r
    left join event_metrics m on m.room_id = r.id
    where r.is_live = true
      and coalesce(r.visibility, 'public') = 'public'
      and r.creator_id <> auth.uid()::text
  )
  select jsonb_build_object('rooms', coalesce(jsonb_agg(to_jsonb(selected) - array['impression_count','positive_viewers','returning_viewers','negative_viewers','avg_watch_seconds','distribution_cap','score']::text[] order by selected.score desc, selected.started_at desc), '[]'::jsonb))
  from (
    select e.*, (e.avg_watch_seconds * 1.0)
      + (e.positive_viewers::numeric / greatest(e.impression_count, 1) * 100.0)
      - (e.negative_viewers::numeric / greatest(e.impression_count, 1) * 250.0) as score
    from eligible e
    where e.impression_count < e.distribution_cap
      and not exists (
        select 1 from public.live_discovery_events seen
        where seen.room_id = e.id
          and seen.viewer_id = auth.uid()
          and seen.event_type = 'impression'
      )
    order by score desc, e.started_at desc
    limit greatest(1, least(coalesce(p_limit, 50), 50))
  ) selected;
$$;

revoke all on function public.get_live_discovery_rooms(integer) from public, anon;
grant execute on function public.get_live_discovery_rooms(integer) to authenticated;
