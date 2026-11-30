-- Expand staged Short distribution through billion/trillion-scale audiences.
-- Targets are per-stage unique recipient cohorts, not guaranteed views.
-- BIGINT supports targets up to 9,223,372,036,854,775,807.

create or replace function private.next_video_distribution_target(p_current_target bigint)
returns bigint
language sql
immutable
security invoker
set search_path to ''
as $function$
  with milestones(target) as (
    select unnest(array[
      200::bigint, 500, 1000, 2000, 5000, 10000, 15000, 20000,
      40000, 50000, 100000, 150000, 200000, 300000, 400000,
      500000, 750000, 1000000, 2000000, 5000000, 10000000,
      20000000, 50000000, 100000000, 200000000, 500000000,
      1000000000, 2000000000, 5000000000, 10000000000,
      20000000000, 50000000000, 100000000000, 200000000000,
      500000000000, 1000000000000
    ]::bigint[])
  )
  select coalesce(
    (select min(target) from milestones where target > p_current_target),
    case
      when p_current_target is null or p_current_target < 1 then 200::bigint
      when p_current_target >= 9223372036854775807 then null::bigint
      when p_current_target > 4611686018427387903 then 9223372036854775807::bigint
      else p_current_target * 2
    end
  );
$function$;

revoke all on function private.next_video_distribution_target(bigint) from public, anon, authenticated;

create or replace function private.evaluate_video_distribution(p_video_id uuid)
returns jsonb
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_state private.video_distribution_state%rowtype;
  v_impressions bigint;
  v_completions bigint;
  v_likes bigint;
  v_comments bigint;
  v_completion_rate numeric(8,5);
  v_like_rate numeric(8,5);
  v_comment_rate numeric(8,5);
  v_next_target bigint;
begin
  if p_video_id is null then
    return jsonb_build_object('evaluated',false,'reason','missing_video');
  end if;

  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext(p_video_id::text));
  select * into v_state
  from private.video_distribution_state
  where video_id=p_video_id
  for update;

  if not found or v_state.video_type<>'short' or v_state.status<>'active' then
    return jsonb_build_object('evaluated',false,'reason','not_active');
  end if;

  select count(*) into v_impressions
  from private.video_feed_impressions i
  where i.video_id=p_video_id and i.surface='short_feed'
    and i.stage_number=v_state.stage_number;

  if v_impressions<v_state.stage_target then
    return jsonb_build_object('evaluated',false,'reason','stage_not_full',
      'impressions',v_impressions,'target',v_state.stage_target);
  end if;

  if v_state.stage_reached_at is null then
    update private.video_distribution_state
    set stage_reached_at=now(),updated_at=now()
    where video_id=p_video_id;
    v_state.stage_reached_at:=now();
  end if;

  select
    count(distinct i.viewer_id) filter(where exists(
      select 1 from private.video_engagement_events e
      where e.video_id=i.video_id and e.viewer_id=i.viewer_id
        and e.event_type='complete' and e.created_at>=i.shown_at
    )),
    count(distinct i.viewer_id) filter(where exists(
      select 1 from public.likes l
      where l.video_id=i.video_id::text and l.user_id=i.viewer_id::text
        and l.created_at>=i.shown_at
    )),
    count(distinct i.viewer_id) filter(where exists(
      select 1 from public.video_comments c
      where c.video_id=i.video_id::text and c.user_id=i.viewer_id::text
        and c.created_at>=i.shown_at
    ))
  into v_completions,v_likes,v_comments
  from private.video_feed_impressions i
  where i.video_id=p_video_id and i.surface='short_feed'
    and i.stage_number=v_state.stage_number;

  v_completion_rate:=coalesce(v_completions,0)::numeric/greatest(v_impressions,1);
  v_like_rate:=coalesce(v_likes,0)::numeric/greatest(v_impressions,1);
  v_comment_rate:=coalesce(v_comments,0)::numeric/greatest(v_impressions,1);

  if v_completion_rate>=0.50 and v_like_rate>=0.10 and v_comment_rate>=0.10 then
    v_next_target:=private.next_video_distribution_target(v_state.stage_target);

    if v_next_target is null then
      update private.video_distribution_state
      set status='paused',last_completion_rate=v_completion_rate,
          last_like_rate=v_like_rate,last_comment_rate=v_comment_rate,
          last_evaluated_at=now(),updated_at=now()
      where video_id=p_video_id;
      return jsonb_build_object('evaluated',true,'advanced',false,
        'paused',true,'reason','bigint_target_capacity_reached',
        'completion_rate',v_completion_rate,'like_rate',v_like_rate,
        'comment_rate',v_comment_rate);
    end if;

    update private.video_distribution_state
    set stage_number=stage_number+1,stage_target=v_next_target,
        stage_reached_at=null,last_completion_rate=v_completion_rate,
        last_like_rate=v_like_rate,last_comment_rate=v_comment_rate,
        last_evaluated_at=now(),updated_at=now()
    where video_id=p_video_id;

    return jsonb_build_object('evaluated',true,'advanced',true,
      'stage',v_state.stage_number+1,'next_target',v_next_target,
      'completion_rate',v_completion_rate,'like_rate',v_like_rate,
      'comment_rate',v_comment_rate);
  end if;

  if v_state.stage_reached_at<=now()-interval '24 hours' then
    update private.video_distribution_state
    set status='paused',last_completion_rate=v_completion_rate,
        last_like_rate=v_like_rate,last_comment_rate=v_comment_rate,
        last_evaluated_at=now(),updated_at=now()
    where video_id=p_video_id;
    return jsonb_build_object('evaluated',true,'advanced',false,'paused',true,
      'completion_rate',v_completion_rate,'like_rate',v_like_rate,
      'comment_rate',v_comment_rate);
  end if;

  update private.video_distribution_state
  set last_completion_rate=v_completion_rate,last_like_rate=v_like_rate,
      last_comment_rate=v_comment_rate,last_evaluated_at=now(),updated_at=now()
  where video_id=p_video_id;

  return jsonb_build_object('evaluated',true,'advanced',false,'pending',true,
    'completion_rate',v_completion_rate,'like_rate',v_like_rate,
    'comment_rate',v_comment_rate);
end;
$function$;

revoke all on function private.evaluate_video_distribution(uuid) from public, anon, authenticated;
