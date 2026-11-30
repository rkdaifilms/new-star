-- Let creators moderate comments on their own videos while preserving
-- the existing rule that every user may delete only their own comments.
drop policy if exists comments_delete_own_or_video_owner on public.video_comments;
create policy comments_delete_own_or_video_owner
on public.video_comments
for delete
to authenticated
using (
  user_id = (select auth.uid())::text
  or exists (
    select 1
    from public.videos v
    where v.id::text = video_comments.video_id
      and v.user_id = (select auth.uid())::text
  )
);
