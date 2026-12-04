-- Allow signed-in users to delete only messages they sent.
-- Keep recipient messages protected from global deletion.
grant delete on table public.messages to authenticated;

drop policy if exists "Senders can delete their own messages" on public.messages;
create policy "Senders can delete their own messages"
on public.messages
for delete
to authenticated
using (sender_id = (select auth.uid()));

notify pgrst, 'reload schema';
