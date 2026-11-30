-- New Star creator access policy:
-- LIVE, LIVE Gaming/Streaming and coin-based LIVE gifts are available from signup.
-- Campaigns and sponsorship remain gated at 1,000 genuine followers.
-- Ads dashboard unlocks at 5,000 followers; actual monetization approval checks remain intact.

create or replace function public.get_creator_feature_access()
returns jsonb language plpgsql stable security definer set search_path to ''
as $function$
declare
  v_creator uuid := auth.uid();
  v_progress jsonb;
  v_followers bigint := 0;
  v_approved boolean := false;
  v_long boolean := false;
  v_short boolean := false;
  v_video_eligible boolean := false;
begin
  if v_creator is null then raise exception 'Login required'; end if;
  select count(distinct f.follower_id)::bigint into v_followers
  from public.followers f join auth.users u on u.id::text=f.follower_id
  where f.following_id=v_creator::text and f.follower_id<>v_creator::text;
  v_progress := public.get_creator_monetization_progress();
  select exists(select 1 from public.creator_monetization_applications a
    where a.creator_id=v_creator and a.status='approved') into v_approved;
  v_long := coalesce((v_progress->>'watch_time_eligible')::boolean,false);
  v_short := coalesce((v_progress->>'shorts_eligible')::boolean,false);
  -- Strict approval/earning eligibility remains separate from the 5k dashboard unlock.
  v_video_eligible := v_followers>=5000 and v_long and v_short
    and coalesce((v_progress->>'age_18_plus_verified')::boolean,false)
    and coalesce((v_progress->>'contact_verified')::boolean,false);
  return jsonb_build_object(
    'follower_count',v_followers,
    'live_access',true,
    'live_gifts_access',true,
    'live_gaming_access',true,
    'live_gaming_gifts_access',true,
    'sponsorship_access',v_followers>=1000,
    'campaign_create_access',v_followers>=1000,
    'campaign_join_access',v_followers>=1000,
    'long_video_monetization_access',v_approved and v_long,
    'short_video_monetization_access',v_approved and v_short,
    'video_gifts_access',v_approved and v_video_eligible,
    'ads_monetization_access',v_followers>=5000,
    'ads_monetization_eligible',v_video_eligible and v_approved,
    'monetization_approved',v_approved,
    'video_gifts_unlock_requires_approved_video_monetization',true
  );
end;
$function$;

revoke all on function public.get_creator_feature_access() from public,anon;
grant execute on function public.get_creator_feature_access() to authenticated;

-- Allow every authenticated creator to start a LIVE room (including gaming LIVE).
drop policy if exists "live_rooms_insert_own_after_1000_followers" on public.live_rooms;
drop policy if exists "live_rooms_insert_own" on public.live_rooms;
create policy "live_rooms_insert_own_from_signup"
on public.live_rooms for insert to authenticated
with check (creator_id=(select auth.uid())::text);

-- Remove only the old creator follower/watch-time/approval gate from LIVE gifts.
-- Wallet balance, exact gift price, active room, self-gifting prevention, private
-- profile follow approval, idempotency, rate limits and commission ledger stay intact.
do $migration$
declare
  v_def text;
  v_updated text;
begin
  select pg_get_functiondef(
    'public.send_live_room_gift_secure(uuid,uuid,text,integer,uuid)'::regprocedure
  ) into v_def;

  -- Remove only the creator popularity/monetization gate. Keep wallet, room,
  -- self-gift, private-profile, commission, idempotency and rate-limit checks.
  v_updated := regexp_replace(
    v_def,
    'if not \\(v_followers >= 5000.*?end if;',
    '  -- LIVE coin gifting is available to every creator, including zero-follower creators.',
    'in'
  );

  if v_updated = v_def and position(
    'LIVE coin gifting is available to every creator' in v_def
  ) = 0 then
    raise exception 'Could not safely locate the old LIVE gift eligibility gate; refusing migration';
  end if;

  if v_updated <> v_def then
    execute v_updated;
  end if;
end;
$migration$;
