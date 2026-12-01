-- Enforce the creator policy at the trusted database boundary, not only in UI.
-- No application or monetization earning flags are available until the exact current
-- policy version has an acceptance record created by a future verified-age flow.

create or replace function public.apply_for_creator_monetization()
returns jsonb
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_creator uuid := auth.uid();
  v_progress jsonb;
  v_path text;
  v_existing public.creator_monetization_applications%rowtype;
  v_new public.creator_monetization_applications%rowtype;
begin
  if v_creator is null then raise exception 'Login required'; end if;

  if not exists (
    select 1 from public.creator_monetization_policy_acceptances a
    where a.user_id = v_creator
      and a.policy_version = 'newstar-creator-monetization-2026-12-v1'
  ) then
    raise exception 'Creator Monetization Rules must be accepted after trusted 18+ verification.';
  end if;

  v_progress := public.get_creator_monetization_progress();
  if not coalesce((v_progress->>'eligible_for_review')::boolean,false) then
    raise exception 'Eligibility thresholds not reached yet.';
  end if;

  if coalesce((v_progress->>'watch_time_eligible')::boolean,false) then
    v_path := 'long_watch_time';
  else
    v_path := 'shorts_views';
  end if;

  select * into v_existing
  from public.creator_monetization_applications
  where creator_id=v_creator and status='pending'
  order by applied_at desc limit 1;
  if found then
    return jsonb_build_object('submitted',false,'already_pending',true,'application_id',v_existing.id);
  end if;

  begin
    insert into public.creator_monetization_applications(
      creator_id,status,threshold_watch_hours,threshold_shorts_views,
      threshold_window_days,threshold_followers,eligibility_path
    ) values (
      v_creator,'pending',1000,300000,60,5000,v_path
    ) returning * into v_new;
  exception when unique_violation then
    select * into v_existing from public.creator_monetization_applications
    where creator_id=v_creator and status='pending' order by applied_at desc limit 1;
    return jsonb_build_object('submitted',false,'already_pending',true,'application_id',v_existing.id);
  end;

  return jsonb_build_object('submitted',true,'application_id',v_new.id,'eligibility_path',v_path);
end;
$function$;

create or replace function public.get_creator_feature_access()
returns jsonb
language plpgsql
stable
security definer
set search_path to ''
as $function$
declare
  v_creator uuid := auth.uid();
  v_progress jsonb;
  v_followers bigint := 0;
  v_approved boolean := false;
  v_policy_accepted boolean := false;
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
  select exists(select 1 from public.creator_monetization_policy_acceptances a
    where a.user_id=v_creator
      and a.policy_version='newstar-creator-monetization-2026-12-v1') into v_policy_accepted;

  v_long := coalesce((v_progress->>'watch_time_eligible')::boolean,false);
  v_short := coalesce((v_progress->>'shorts_eligible')::boolean,false);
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
    'long_video_monetization_access',v_approved and v_policy_accepted and v_long,
    'short_video_monetization_access',v_approved and v_policy_accepted and v_short,
    'video_gifts_access',v_approved and v_policy_accepted and v_video_eligible,
    'ads_monetization_access',v_followers>=5000,
    'ads_monetization_eligible',v_video_eligible and v_approved and v_policy_accepted,
    'monetization_approved',v_approved and v_policy_accepted,
    'creator_policy_accepted',v_policy_accepted,
    'video_gifts_unlock_requires_approved_video_monetization',true
  );
end;
$function$;
