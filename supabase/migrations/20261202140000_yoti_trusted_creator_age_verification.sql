-- Trusted adult creator age verification via a privacy-minimising external provider.
-- New Star stores only provider references and pass/fail state; no ID scans, selfies,
-- date of birth, or extracted identity attributes are stored in New Star.

alter table private.creator_age_verifications
  add column if not exists provider text,
  add column if not exists provider_session_id uuid,
  add column if not exists provider_reference_id uuid,
  add column if not exists provider_expires_at timestamptz,
  add column if not exists last_notification_id uuid,
  add column if not exists last_sequence_number integer not null default 0,
  add column if not exists last_result_state text;

create unique index if not exists creator_age_verifications_provider_session_uidx
  on private.creator_age_verifications(provider_session_id)
  where provider_session_id is not null;
create unique index if not exists creator_age_verifications_provider_reference_uidx
  on private.creator_age_verifications(provider_reference_id)
  where provider_reference_id is not null;

create or replace function public.get_creator_monetization_progress()
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $function$
declare
  v_creator uuid := auth.uid();
  v_watch_seconds bigint := 0;
  v_short_views bigint := 0;
  v_followers bigint := 0;
  v_application_status text;
  v_age_verified boolean := false;
  v_contact_verified boolean := false;
begin
  if v_creator is null then raise exception 'Login required'; end if;

  select coalesce(sum(d.watched_seconds),0)::bigint into v_watch_seconds
  from private.creator_watch_daily d
  join public.videos v on v.id=d.video_id
  where d.creator_id=v_creator
    and d.watch_date >= ((now() at time zone 'utc')::date - 59)
    and d.watch_date <= (now() at time zone 'utc')::date
    and v.duration_seconds > 60 and v.duration_seconds <= 600
    and coalesce(v.video_type,'long')='long'
    and coalesce(v.processing_status,'published')='published'
    and coalesce(v.visibility,'public')='public'
    and coalesce(v.audience_type,'all')='all';

  select count(*)::bigint into v_short_views
  from private.video_view_dedupe d
  join public.videos v on v.id=d.video_id
  where d.creator_id=v_creator
    and d.view_date >= ((now() at time zone 'utc')::date - 59)
    and d.view_date <= (now() at time zone 'utc')::date
    and d.video_type='short'
    and v.duration_seconds between 1 and 60
    and coalesce(v.video_type,'short')='short'
    and coalesce(v.processing_status,'published')='published'
    and coalesce(v.visibility,'public')='public'
    and coalesce(v.audience_type,'all')='all';

  select count(distinct f.follower_id)::bigint into v_followers
  from public.followers f
  join auth.users u on u.id::text=f.follower_id
  where f.following_id=v_creator::text
    and f.follower_id<>v_creator::text;

  select exists(
    select 1 from private.creator_age_verifications av
    where av.creator_id=v_creator
      and av.status='approved'
      and av.verified_at is not null
      and av.verification_method='yoti_doc_scan'
  ) into v_age_verified;

  select exists(
    select 1 from auth.users u
    where u.id=v_creator
      and (u.email_confirmed_at is not null or u.phone_confirmed_at is not null)
  ) into v_contact_verified;

  select status into v_application_status
  from public.creator_monetization_applications
  where creator_id=v_creator
  order by applied_at desc limit 1;

  return jsonb_build_object(
    'watch_seconds_60d',v_watch_seconds,
    'watch_hours_60d',round(v_watch_seconds::numeric/3600,2),
    'watch_hours_threshold',1000,
    'short_views_60d',v_short_views,
    'short_views_30d',v_short_views,
    'short_views_threshold',300000,
    'follower_count',v_followers,
    'follower_threshold',5000,
    'followers_eligible',v_followers >= 5000,
    'watch_time_eligible',v_watch_seconds >= 3600000,
    'shorts_eligible',v_short_views >= 300000,
    'eligible_for_review',(v_followers >= 5000 and (v_watch_seconds >= 3600000 or v_short_views >= 300000)),
    'age_18_plus_verified',v_age_verified,
    'contact_verified',v_contact_verified,
    'application_status',v_application_status,
    'watch_window_days',60,
    'shorts_window_days',60,
    'follower_window_days',0
  );
end;
$function$;

create or replace function public.accept_creator_monetization_policy()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_creator uuid := auth.uid();
  v_version constant text := 'newstar-creator-monetization-2026-12-v1';
begin
  if v_creator is null then raise exception 'Login required'; end if;
  if not exists (
    select 1 from private.creator_age_verifications av
    where av.creator_id=v_creator
      and av.status='approved'
      and av.verified_at is not null
      and av.verification_method='yoti_doc_scan'
  ) then
    raise exception 'Trusted 18+ age verification is required before accepting monetization terms.';
  end if;
  insert into public.creator_monetization_policy_acceptances(user_id,policy_version)
  values(v_creator,v_version)
  on conflict(user_id,policy_version) do nothing;
  return jsonb_build_object('accepted',true,'policy_version',v_version);
end;
$function$;

revoke all on function public.accept_creator_monetization_policy() from public, anon;
grant execute on function public.accept_creator_monetization_policy() to authenticated;

create or replace function public.apply_for_creator_monetization()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_creator uuid := auth.uid();
  v_progress jsonb;
  v_path text;
  v_existing public.creator_monetization_applications%rowtype;
  v_new public.creator_monetization_applications%rowtype;
begin
  if v_creator is null then raise exception 'Login required'; end if;

  v_progress := public.get_creator_monetization_progress();
  if not coalesce((v_progress->>'age_18_plus_verified')::boolean,false) then
    raise exception 'Trusted 18+ age verification is required.';
  end if;
  if not coalesce((v_progress->>'contact_verified')::boolean,false) then
    raise exception 'Verified email or phone is required.';
  end if;
  if not exists (
    select 1 from public.creator_monetization_policy_acceptances a
    where a.user_id=v_creator
      and a.policy_version='newstar-creator-monetization-2026-12-v1'
  ) then
    raise exception 'Creator Monetization Rules must be accepted after trusted 18+ verification.';
  end if;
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

revoke all on function public.apply_for_creator_monetization() from public, anon;
grant execute on function public.apply_for_creator_monetization() to authenticated;
