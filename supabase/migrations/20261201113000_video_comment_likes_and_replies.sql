-- Native video comment reactions and one-level replies.
alter table public.video_comments
  add column if not exists parent_comment_id uuid
  references public.video_comments(id) on delete cascade;

create index if not exists video_comments_parent_created_idx
  on public.video_comments(parent_comment_id, created_at);

create table if not exists public.video_comment_likes (
  id uuid primary key default gen_random_uuid(),
  comment_id uuid not null references public.video_comments(id) on delete cascade,
  user_id text not null,
  created_at timestamptz not null default now(),
  constraint video_comment_likes_comment_user_key unique (comment_id, user_id)
);

create index if not exists video_comment_likes_comment_idx
  on public.video_comment_likes(comment_id, created_at desc);

alter table public.video_comment_likes enable row level security;

drop policy if exists video_comment_likes_read_visible on public.video_comment_likes;
create policy video_comment_likes_read_visible
  on public.video_comment_likes for select to authenticated
  using (
    exists (
      select 1
      from public.video_comments c
      where c.id = video_comment_likes.comment_id
    )
  );

drop policy if exists video_comment_likes_insert_own on public.video_comment_likes;
create policy video_comment_likes_insert_own
  on public.video_comment_likes for insert to authenticated
  with check (
    user_id = (select auth.uid())::text
    and exists (
      select 1
      from public.video_comments c
      where c.id = video_comment_likes.comment_id
        and not exists (
          select 1 from public.user_blocks b
          where (b.blocker_id::text = (select auth.uid())::text and b.blocked_id::text = c.user_id)
             or (b.blocked_id::text = (select auth.uid())::text and b.blocker_id::text = c.user_id)
        )
    )
  );

drop policy if exists video_comment_likes_delete_own on public.video_comment_likes;
create policy video_comment_likes_delete_own
  on public.video_comment_likes for delete to authenticated
  using (user_id = (select auth.uid())::text);

grant select, insert, delete on public.video_comment_likes to authenticated;

create or replace function public.validate_video_comment_parent_and_blocks()
returns trigger
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  parent_video_id text;
  parent_parent_id uuid;
begin
  if new.user_id is distinct from (select auth.uid())::text then
    raise exception 'Comment author does not match the signed-in user';
  end if;

  if new.parent_comment_id is not null then
    select c.video_id, c.parent_comment_id
      into parent_video_id, parent_parent_id
    from public.video_comments c
    where c.id = new.parent_comment_id;

    if parent_video_id is null then
      raise exception 'Reply target was not found';
    end if;
    if parent_video_id <> new.video_id then
      raise exception 'Reply must belong to the same video';
    end if;
    if parent_parent_id is not null then
      raise exception 'Replies can only target a top-level comment';
    end if;
  end if;

  if exists (
    select 1 from public.video_comments c
    join public.user_blocks b
      on (b.blocker_id::text = new.user_id and b.blocked_id::text = c.user_id)
      or (b.blocked_id::text = new.user_id and b.blocker_id::text = c.user_id)
    where c.id = new.parent_comment_id
  ) then
    raise exception 'Replies are unavailable because one user has blocked the other';
  end if;

  return new;
end;
$$;

drop trigger if exists video_comments_validate_parent_and_blocks on public.video_comments;
create trigger video_comments_validate_parent_and_blocks
  before insert or update of user_id, video_id, parent_comment_id
  on public.video_comments
  for each row execute function public.validate_video_comment_parent_and_blocks();

revoke all on function public.validate_video_comment_parent_and_blocks() from public;
revoke all on function public.validate_video_comment_parent_and_blocks() from anon;
revoke all on function public.validate_video_comment_parent_and_blocks() from authenticated;
