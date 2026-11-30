-- Allow every authenticated creator to save an unpaid video-promotion draft
-- only for their own public, published, copyright-cleared video.
-- This does not authorize payment, activation, delivery, or revenue settlement.
create policy "Creators can create unpaid drafts for their own public videos"
on public.star_campaigns
for insert
to authenticated
with check (
  owner_id = (select auth.uid())
  and campaign_kind = 'video_promotion'
  and status = 'draft'
  and payment_status = 'unpaid'
  and platform_fee_minor = 0
  and video_id is not null
  and exists (
    select 1
    from public.videos v
    where v.id::text = star_campaigns.video_id
      and v.user_id = (select auth.uid())::text
      and coalesce(v.processing_status, 'published') = 'published'
      and coalesce(v.visibility, 'public') = 'public'
      and coalesce(v.audience_type, 'all') = 'all'
      and v.music_copyright_status = 'clear'
  )
);
