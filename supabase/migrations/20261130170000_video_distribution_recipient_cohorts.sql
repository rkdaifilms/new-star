-- Build real, unique recipient cohorts for staged short-video distribution.
-- "Active" means a confirmed account that signed in during the last 30 days.
-- No push notifications are sent; assigned videos are surfaced in the authenticated feed.

create table if not exists private.video_distribution_recipients (
  video_id uuid not null references public.videos(id) on delete cascade,
  stage_number integer not null check (stage_number > 0),
  recipient_id uuid not null references auth.users(id) on delete cascade,
  status text not null default 'pending' check (status in ('pending','delivered')),
  queued_at timestamptz not null default now(),
  delivered_at timestamptz,
  primary key (video_id, stage_number, recipient_id)
);

create index if not exists video_distribution_recipients_viewer_pending_idx
  on private.video_distribution_recipients(recipient_id, queued_at desc)
  where status = 'pending';

create index if not exists video_distribution_recipients_video_stage_idx
  on private.video_distribution_recipients(video_id, stage_number);

revoke all on private.video_distribution_recipients from anon, authenticated;

create or replace function private.enqueue_video_distribution_recipients(
  p_video_id uuid,
  p_stage_number integer,
  p_target bigint
)
returns bigint
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_creator text;
  v_existing bigint;
  v_impressions bigint;
  v_needed bigint;
  v_added bigint := 0;
begin
  if p_video_id is null or p_stage_number is null or p_stage_number < 1 or p_target is null or p_target < 1 then
    return 0;
  end if;

  -- Serialize concurrent refill attempts so they cannot assign more than the stage target.
  perform 1
  from private.video_distribution_state ds
  where ds.video_id = p_video_id
    and ds.stage_number = p_stage_number
    and ds.status = 'active'
    and ds.video_type = 'short'
    and ds.stage_reached_at is null
  for update;
  if not found then
    return 0;
  end if;

  select v.user_id
    into v_creator
  from public.videos v
  where v.id = p_video_id
    and coalesce(v.processing_status,'published') = 'published'
    and coalesce(v.visibility,'public') = 'public'
    and coalesce(v.audience_type,'all') = 'all'
    and (
      (v.video_type = 'short' or (v.video_type is null and v.height is not null and v.width is not null and v.height > v.width))
    )
    and not exists (
      select 1 from public.profiles p
      where p.user_id = v.user_id and p.is_private = true
    )
    and not exists (
      select 1 from public.creator_public_profiles cp
      where cp.user_id = v.user_id and cp.is_private = true
    );

  if not found or v_creator is null then
    return 0;
  end if;

  select count(*) into v_existing
  from private.video_distribution_recipients r
  where r.video_id = p_video_id and r.stage_number = p_stage_number;

  select count(*) into v_impressions
  from private.video_feed_impressions i
  where i.video_id = p_video_id
    and i.surface = 'short_feed'
    and i.stage_number = p_stage_number;

  v_needed := greatest(0, p_target - greatest(v_existing, v_impressions));
  if v_needed = 0 then
    return 0;
  end if;

  insert into private.video_distribution_recipients(video_id, stage_number, recipient_id)
  select p_video_id, p_stage_number, eligible.id
  from (
    select u.id
    from auth.users u
    join public.profiles p on p.user_id = u.id::text
    where u.email_confirmed_at is not null
      and u.last_sign_in_at >= now() - interval '30 days'
      and u.deleted_at is null
      and (u.banned_until is null or u.banned_until <= now())
      and coalesce(p.is_private, false) = false
      and u.id::text <> v_creator
      and not exists (
        select 1 from public.user_blocks b
        where (b.blocker_id = u.id and b.blocked_id::text = v_creator)
           or (b.blocked_id = u.id and b.blocker_id::text = v_creator)
      )
      and not exists (
        select 1 from private.video_feed_impressions i
        where i.video_id = p_video_id and i.viewer_id = u.id
      )
      and not exists (
        select 1 from private.video_distribution_recipients prior
        where prior.video_id = p_video_id and prior.recipient_id = u.id
      )
    order by md5(p_video_id::text || u.id::text)
    limit v_needed
  ) eligible
  on conflict (video_id, stage_number, recipient_id) do nothing;

  get diagnostics v_added = row_count;
  return v_added;
end;
$function$;

revoke all on function private.enqueue_video_distribution_recipients(uuid, integer, bigint) from public, anon, authenticated;

create or replace function private.on_video_distribution_stage_change()
returns trigger
language plpgsql
security definer
set search_path to ''
as $function$
begin
  if new.video_type = 'short' and new.status = 'active' then
    perform private.enqueue_video_distribution_recipients(new.video_id, new.stage_number, new.stage_target);
  end if;
  return new;
end;
$function$;

drop trigger if exists video_distribution_enqueue_stage on private.video_distribution_state;
create trigger video_distribution_enqueue_stage
after insert or update of stage_number on private.video_distribution_state
for each row execute function private.on_video_distribution_stage_change();

create or replace function private.initialize_video_distribution_on_publish()
returns trigger
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_is_short boolean;
begin
  v_is_short := (new.video_type = 'short' or (new.video_type is null and new.height is not null and new.width is not null and new.height > new.width));

  if v_is_short
     and coalesce(new.processing_status,'published') = 'published'
     and coalesce(new.visibility,'public') = 'public'
     and coalesce(new.audience_type,'all') = 'all'
     and not exists (
       select 1 from public.profiles p
       where p.user_id = new.user_id and p.is_private = true
     )
     and not exists (
       select 1 from public.creator_public_profiles cp
       where cp.user_id = new.user_id and cp.is_private = true
     ) then
    insert into private.video_distribution_state(video_id, video_type)
    values (new.id, 'short')
    on conflict (video_id) do nothing;
  end if;
  return new;
end;
$function$;

drop trigger if exists videos_initialize_distribution_on_publish on public.videos;
create trigger videos_initialize_distribution_on_publish
after insert or update of processing_status, visibility, audience_type, video_type, duration_seconds, width, height
on public.videos
for each row execute function private.initialize_video_distribution_on_publish();

create or replace function private.mark_video_distribution_recipient_delivered()
returns trigger
language plpgsql
security definer
set search_path to ''
as $function$
begin
  if new.surface = 'short_feed' then
    update private.video_distribution_recipients
    set status = 'delivered', delivered_at = coalesce(delivered_at, new.shown_at)
    where video_id = new.video_id
      and stage_number = new.stage_number
      and recipient_id = new.viewer_id
      and status = 'pending';
  end if;
  return new;
end;
$function$;

drop trigger if exists video_distribution_mark_delivered on private.video_feed_impressions;
create trigger video_distribution_mark_delivered
after insert on private.video_feed_impressions
for each row execute function private.mark_video_distribution_recipient_delivered();

create or replace function public.get_video_distribution_cohort_feed(
  p_limit integer default 20,
  p_video_type text default null,
  p_category text default null
)
returns table(
  id uuid,
  video_url text,
  caption text,
  category text,
  username text,
  likes_count integer,
  views_count integer,
  created_at timestamptz,
  user_id text,
  affiliate_link text,
  audience_type text,
  duration_seconds integer,
  width integer,
  height integer,
  thumbnail_url text,
  video_type text,
  score numeric
)
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_viewer uuid := auth.uid();
  v_state record;
begin
  if v_viewer is null then
    return;
  end if;

  -- Refill incomplete cohorts when recently active users return to the app.
  for v_state in
    select ds.video_id, ds.stage_number, ds.stage_target
    from private.video_distribution_state ds
    join public.videos v on v.id = ds.video_id
    where ds.video_type = 'short'
      and ds.status = 'active'
      and coalesce(v.processing_status,'published') = 'published'
      and coalesce(v.visibility,'public') = 'public'
      and coalesce(v.audience_type,'all') = 'all'
    order by v.created_at desc
    limit 100
  loop
    perform private.enqueue_video_distribution_recipients(
      v_state.video_id, v_state.stage_number, v_state.stage_target
    );
  end loop;

  return query
  select
    v.id, v.video_url, v.caption, v.category, v.username,
    coalesce(v.likes_count,0)::integer, coalesce(v.views_count,0)::integer,
    v.created_at, v.user_id, v.affiliate_link, v.audience_type,
    v.duration_seconds, v.width, v.height, v.thumbnail_url,
    'short'::text, 1000::numeric
  from private.video_distribution_recipients r
  join private.video_distribution_state ds
    on ds.video_id = r.video_id and ds.stage_number = r.stage_number
  join public.videos v on v.id = r.video_id
  where r.recipient_id = v_viewer
    and r.status = 'pending'
    and ds.status = 'active'
    and ds.video_type = 'short'
    and ds.stage_reached_at is null
    and coalesce(v.processing_status,'published') = 'published'
    and coalesce(v.visibility,'public') = 'public'
    and coalesce(v.audience_type,'all') = 'all'
    and not exists (
      select 1 from public.profiles creator_profile
      where creator_profile.user_id = v.user_id and creator_profile.is_private = true
    )
    and not exists (
      select 1 from public.creator_public_profiles creator_public
      where creator_public.user_id = v.user_id and creator_public.is_private = true
    )
    and exists (
      select 1 from auth.users viewer_account
      join public.profiles viewer_profile on viewer_profile.user_id = viewer_account.id::text
      where viewer_account.id = v_viewer
        and viewer_account.email_confirmed_at is not null
        and viewer_account.deleted_at is null
        and (viewer_account.banned_until is null or viewer_account.banned_until <= now())
        and viewer_account.last_sign_in_at >= now() - interval '30 days'
        and viewer_profile.is_private = false
    )
    and (p_video_type is null or p_video_type = 'short')
    and (nullif(btrim(coalesce(p_category,'')),'') is null
         or lower(coalesce(v.category,'')) like '%' || lower(btrim(p_category)) || '%')
    and not exists (
      select 1 from private.video_feed_impressions seen
      where seen.video_id = v.id and seen.viewer_id = v_viewer
    )
    and not exists (
      select 1 from public.user_blocks b
      where (b.blocker_id = v_viewer and b.blocked_id::text = v.user_id)
         or (b.blocked_id = v_viewer and b.blocker_id::text = v.user_id)
    )
  order by r.queued_at, v.created_at desc
  limit greatest(1, least(coalesce(p_limit,20),50));
end;
$function$;

revoke all on function public.get_video_distribution_cohort_feed(integer, text, text) from public, anon;
grant execute on function public.get_video_distribution_cohort_feed(integer, text, text) to authenticated;

-- Initialize staged state for public Shorts that existed before this migration.
insert into private.video_distribution_state(video_id, video_type)
select v.id, 'short'
from public.videos v
where coalesce(v.processing_status,'published') = 'published'
  and coalesce(v.visibility,'public') = 'public'
  and coalesce(v.audience_type,'all') = 'all'
  and (
    (v.video_type = 'short' or (v.video_type is null and v.height is not null and v.width is not null and v.height > v.width))
  )
  and not exists (select 1 from public.profiles p where p.user_id = v.user_id and p.is_private = true)
  and not exists (select 1 from public.creator_public_profiles cp where cp.user_id = v.user_id and cp.is_private = true)
on conflict (video_id) do nothing;

-- Prevent clients from manufacturing stage impressions for users outside the assigned cohort.
-- Existing impressions remain idempotent; a new impression requires a pending recipient assignment.
create or replace function private.require_assigned_video_distribution_recipient()
returns trigger
language plpgsql
security definer
set search_path to ''
as $function$
begin
  if new.surface <> 'short_feed' then
    return new;
  end if;

  if exists (
    select 1 from private.video_feed_impressions existing
    where existing.video_id = new.video_id
      and existing.viewer_id = new.viewer_id
      and existing.surface = new.surface
  ) then
    return new;
  end if;

  if not exists (
    select 1
    from private.video_distribution_recipients r
    join private.video_distribution_state ds
      on ds.video_id = r.video_id and ds.stage_number = r.stage_number
    join public.videos v on v.id = r.video_id
    where r.video_id = new.video_id
      and r.stage_number = new.stage_number
      and r.recipient_id = new.viewer_id
      and r.status = 'pending'
      and ds.status = 'active'
      and ds.stage_reached_at is null
      and coalesce(v.processing_status,'published') = 'published'
      and coalesce(v.visibility,'public') = 'public'
      and coalesce(v.audience_type,'all') = 'all'
      and not exists (
        select 1 from public.user_blocks b
        where (b.blocker_id = new.viewer_id and b.blocked_id::text = v.user_id)
           or (b.blocked_id = new.viewer_id and b.blocker_id::text = v.user_id)
      )
  ) then
    raise exception 'Short video is not assigned to this viewer cohort';
  end if;

  return new;
end;
$function$;

drop trigger if exists video_distribution_require_assignment on private.video_feed_impressions;
create trigger video_distribution_require_assignment
before insert on private.video_feed_impressions
for each row execute function private.require_assigned_video_distribution_recipient();
