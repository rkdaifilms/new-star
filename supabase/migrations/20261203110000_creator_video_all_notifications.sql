create table if not exists public.creator_notification_subscriptions (
  viewer_id text not null,
  creator_id text not null,
  notification_level text not null default 'all'
    check (notification_level = 'all'),
  created_at timestamptz not null default now(),
  constraint creator_notification_subscriptions_pkey
    primary key (viewer_id, creator_id),
  constraint creator_notification_subscriptions_not_self
    check (viewer_id <> creator_id)
);

alter table public.creator_notification_subscriptions enable row level security;

grant select, insert, delete on public.creator_notification_subscriptions to authenticated;

drop policy if exists "View own creator notification subscriptions"
  on public.creator_notification_subscriptions;
create policy "View own creator notification subscriptions"
  on public.creator_notification_subscriptions
  for select to authenticated
  using (viewer_id = (select auth.uid()::text));

drop policy if exists "Create own creator notification subscriptions"
  on public.creator_notification_subscriptions;
create policy "Create own creator notification subscriptions"
  on public.creator_notification_subscriptions
  for insert to authenticated
  with check (
    viewer_id = (select auth.uid()::text)
    and viewer_id <> creator_id
  );

drop policy if exists "Delete own creator notification subscriptions"
  on public.creator_notification_subscriptions;
create policy "Delete own creator notification subscriptions"
  on public.creator_notification_subscriptions
  for delete to authenticated
  using (viewer_id = (select auth.uid()::text));

create index if not exists creator_notification_subscriptions_creator_idx
  on public.creator_notification_subscriptions (creator_id);

create or replace function public.notify_creator_all_subscribers_of_video()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
begin
  if new.user_id is null
     or coalesce(new.visibility, 'public') <> 'public'
     or coalesce(new.processing_status, 'published') <> 'published' then
    return new;
  end if;

  if tg_op = 'UPDATE'
     and coalesce(old.visibility, 'public') = 'public'
     and coalesce(old.processing_status, 'published') = 'published' then
    return new;
  end if;

  insert into public.notifications (user_id, actor_id, type, message, is_read)
  select
    subscription.viewer_id,
    new.user_id,
    'new_video',
    'नया वीडियो पोस्ट किया: ' || coalesce(nullif(left(new.caption, 120), ''), 'New video'),
    false
  from public.creator_notification_subscriptions subscription
  where subscription.creator_id = new.user_id
    and subscription.viewer_id <> new.user_id;

  return new;
end;
$$;

drop trigger if exists notify_creator_all_subscribers_on_video_publish
  on public.videos;
create trigger notify_creator_all_subscribers_on_video_publish
  after insert or update of processing_status, visibility
  on public.videos
  for each row
  execute function public.notify_creator_all_subscribers_of_video();

notify pgrst, 'reload schema';
