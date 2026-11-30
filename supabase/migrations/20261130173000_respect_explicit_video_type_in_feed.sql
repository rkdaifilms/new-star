-- Respect the creator's explicit Short/Long choice throughout feed ranking and impression recording.
-- Legacy records without video_type are classified by orientation; duration alone never changes format.

CREATE OR REPLACE FUNCTION public.get_recommended_video_feed_v2(p_limit integer DEFAULT 30, p_offset integer DEFAULT 0, p_video_type text DEFAULT NULL::text, p_category text DEFAULT NULL::text, p_search text DEFAULT NULL::text)
 RETURNS TABLE(id uuid, video_url text, caption text, category text, username text, likes_count integer, views_count integer, created_at timestamp with time zone, user_id text, affiliate_link text, audience_type text, duration_seconds integer, width integer, height integer, thumbnail_url text, video_type text, score numeric)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
with candidates as (
  select
    v.id,v.video_url,v.caption,v.category,v.username,
    coalesce(v.likes_count,0)::integer as likes_count,
    coalesce(v.views_count,0)::integer as views_count,
    v.created_at,v.user_id,v.affiliate_link,v.audience_type,
    v.duration_seconds,v.width,v.height,v.thumbnail_url,
    case
      when v.video_type in ('short','long') then v.video_type
      when v.height is not null and v.width is not null and v.height > v.width then 'short'
      else 'long'
    end as resolved_video_type,
    coalesce(im.short_impressions,0)::numeric as short_impressions,
    coalesce(im.long_impressions,0)::numeric as long_impressions,
    coalesce(eg.complete_users,0)::numeric as complete_users,
    coalesce(eg.skip_users,0)::numeric as skip_users,
    coalesce(eg.not_interested_users,0)::numeric as not_interested_users,
    coalesce(eg.report_users,0)::numeric as report_users,
    coalesce(eg.share_users,0)::numeric as share_users,
    coalesce(eg.rewatch_users,0)::numeric as rewatch_users,
    coalesce(eg.avg_watch_seconds,0)::numeric as avg_watch_seconds,
    coalesce(lk.unique_likes,0)::numeric as unique_likes,
    coalesce(cm.unique_comments,0)::numeric as unique_comments,
    coalesce(ds.status,'active') as distribution_status,
    (
      case
        when (case
      when v.video_type in ('short','long') then v.video_type
      when v.height is not null and v.width is not null and v.height > v.width then 'short'
      else 'long'
    end)='short'
        then
          38*(coalesce(eg.complete_users,0)::numeric/greatest(coalesce(im.short_impressions,0),1))
          +14*(case when coalesce(im.short_impressions,0)>0 then least(1,coalesce(lk.unique_likes,0)::numeric/im.short_impressions) else 0 end)
          +12*(case when coalesce(im.short_impressions,0)>0 then least(1,coalesce(cm.unique_comments,0)::numeric/im.short_impressions) else 0 end)
          +8*(coalesce(eg.share_users,0)::numeric/greatest(coalesce(im.short_impressions,0),1))
          +5*(coalesce(eg.rewatch_users,0)::numeric/greatest(coalesce(im.short_impressions,0),1))
          -12*(coalesce(eg.skip_users,0)::numeric/greatest(coalesce(im.short_impressions,0),1))
          -25*(coalesce(eg.not_interested_users,0)::numeric/greatest(coalesce(im.short_impressions,0),1))
          -40*(coalesce(eg.report_users,0)::numeric/greatest(coalesce(im.short_impressions,0),1))
          +case when coalesce(im.short_impressions,0)>0 then 8*least(1,v.views_count::numeric/im.short_impressions) else ln(1+v.views_count)*0.35 end
        else
          35*least(1,coalesce(eg.avg_watch_seconds,0)::numeric/greatest(coalesce(v.duration_seconds,1),1))
          +12*(coalesce(eg.complete_users,0)::numeric/greatest(coalesce(im.long_impressions,0),1))
          +10*(case when coalesce(im.long_impressions,0)>0 then least(1,coalesce(lk.unique_likes,0)::numeric/im.long_impressions) else 0 end)
          +7*(case when coalesce(im.long_impressions,0)>0 then least(1,coalesce(cm.unique_comments,0)::numeric/im.long_impressions) else 0 end)
          +9*(coalesce(eg.share_users,0)::numeric/greatest(coalesce(im.long_impressions,0),1))
          -10*(coalesce(eg.skip_users,0)::numeric/greatest(coalesce(im.long_impressions,0),1))
          -25*(coalesce(eg.not_interested_users,0)::numeric/greatest(coalesce(im.long_impressions,0),1))
          -40*(coalesce(eg.report_users,0)::numeric/greatest(coalesce(im.long_impressions,0),1))
          +case when coalesce(im.long_impressions,0)>0 then 8*least(1,v.views_count::numeric/im.long_impressions) else ln(1+v.views_count)*0.35 end
      end
      +case when exists(
        select 1 from public.followers f
        where f.follower_id=auth.uid()::text and f.following_id=v.user_id
      ) then 5 else 0 end
      +case when exists(
        select 1 from private.video_engagement_events e
        join public.videos watched on watched.id=e.video_id
        where e.viewer_id=auth.uid() and e.event_type in ('watch','complete','like','rewatch')
          and watched.category is not null and lower(watched.category)=lower(v.category)
          and e.created_at>now()-interval '30 days'
      ) then 3 else 0 end
      +greatest(0,24-extract(epoch from (now()-v.created_at))/3600)/24.0
    )::numeric as rank_score,
    case
      when nullif(btrim(coalesce(p_search,'')),'') is null then 0
      when lower(coalesce(v.caption,''))=lower(btrim(p_search)) then 30
      when coalesce(v.caption,'') ilike '%'||btrim(p_search)||'%' then 18
      when coalesce(v.username,'') ilike '%'||btrim(p_search)||'%' then 12
      when exists(
        select 1 from public.creator_public_profiles cp
        where cp.user_id=v.user_id and cp.is_private=false
          and (coalesce(cp.username,'') ilike '%'||btrim(p_search)||'%'
            or coalesce(cp.full_name,'') ilike '%'||btrim(p_search)||'%')
      ) then 20
      when coalesce(v.category,'') ilike '%'||btrim(p_search)||'%' then 10
      when array_to_string(coalesce(v.tags,'{}'::text[]),' ') ilike '%'||btrim(p_search)||'%' then 9
      else 0
    end::numeric as search_score
  from public.videos v
  left join lateral (
    select
      count(*) filter(where i.surface='short_feed') as short_impressions,
      count(*) filter(where i.surface='long_feed') as long_impressions
    from private.video_feed_impressions i
    where i.video_id=v.id
  ) im on true
  left join lateral (
    select
      count(distinct e.viewer_id) filter(where e.event_type='complete') as complete_users,
      count(distinct e.viewer_id) filter(where e.event_type='skip') as skip_users,
      count(distinct e.viewer_id) filter(where e.event_type='not_interested') as not_interested_users,
      count(distinct e.viewer_id) filter(where e.event_type='report') as report_users,
      count(distinct e.viewer_id) filter(where e.event_type='share') as share_users,
      count(distinct e.viewer_id) filter(where e.event_type='rewatch') as rewatch_users,
      coalesce(sum(e.watch_seconds) filter(where e.event_type='watch'),0)::numeric
        /nullif(count(distinct e.viewer_id) filter(where e.event_type='watch'),0) as avg_watch_seconds
    from private.video_engagement_events e
    where e.video_id=v.id and e.created_at>now()-interval '30 days'
  ) eg on true
  left join lateral (
    select count(distinct l.user_id) as unique_likes
    from public.likes l
    where l.video_id=v.id::text and l.user_id<>v.user_id
      and l.created_at>now()-interval '30 days'
  ) lk on true
  left join lateral (
    select count(distinct c.user_id) as unique_comments
    from public.video_comments c
    where c.video_id=v.id::text and c.user_id is not null
      and c.user_id<>v.user_id and c.created_at>now()-interval '30 days'
  ) cm on true
  left join private.video_distribution_state ds on ds.video_id=v.id
  where coalesce(v.processing_status,'published')='published'
    and coalesce(v.visibility,'public')='public'
    and coalesce(v.audience_type,'all')='all'
    and (
      (not exists(select 1 from public.profiles p where p.user_id=v.user_id and p.is_private=true) and not exists(select 1 from public.creator_public_profiles cp where cp.user_id=v.user_id and cp.is_private=true))
      or exists(select 1 from public.followers f where f.follower_id=auth.uid()::text and f.following_id=v.user_id)
    )
    and (
      p_video_type is null or
      (case
      when v.video_type in ('short','long') then v.video_type
      when v.height is not null and v.width is not null and v.height > v.width then 'short'
      else 'long'
    end)=p_video_type
    )
    and (nullif(btrim(coalesce(p_category,'')),'') is null or lower(coalesce(v.category,'')) like '%'||lower(btrim(p_category))||'%')
    and (
      nullif(btrim(coalesce(p_search,'')),'') is null
      or coalesce(v.caption,'') ilike '%'||btrim(p_search)||'%'
      or coalesce(v.username,'') ilike '%'||btrim(p_search)||'%'
      or coalesce(v.category,'') ilike '%'||btrim(p_search)||'%'
      or array_to_string(coalesce(v.tags,'{}'::text[]),' ') ilike '%'||btrim(p_search)||'%'
      or exists(
        select 1 from public.creator_public_profiles cp
        where cp.user_id=v.user_id and cp.is_private=false
          and (coalesce(cp.username,'') ilike '%'||btrim(p_search)||'%'
            or coalesce(cp.full_name,'') ilike '%'||btrim(p_search)||'%')
      )
    )
    and (
      nullif(btrim(coalesce(p_search,'')),'') is not null
      or (case
      when v.video_type in ('short','long') then v.video_type
      when v.height is not null and v.width is not null and v.height > v.width then 'short'
      else 'long'
    end)<>'short'
      or (coalesce(ds.status,'active')='active' and ds.stage_reached_at is null)
    )
    and (
      nullif(btrim(coalesce(p_search,'')),'') is not null
      or auth.uid() is null
      or true
    )
    and not exists(
      select 1 from private.video_engagement_events h
      where h.video_id=v.id and h.viewer_id=auth.uid()
        and h.event_type='not_interested' and h.created_at>now()-interval '30 days'
    )
)
select c.id,c.video_url,c.caption,c.category,c.username,c.likes_count,c.views_count,c.created_at,
  c.user_id,c.affiliate_link,c.audience_type,c.duration_seconds,c.width,c.height,c.thumbnail_url,
  c.resolved_video_type,(c.rank_score+c.search_score)::numeric as score
from candidates c
order by case when exists(select 1 from private.video_feed_impressions seen where seen.video_id=c.id and seen.viewer_id=auth.uid() and seen.surface=case when c.resolved_video_type='short' then 'short_feed' else 'long_feed' end) then 1 else 0 end, (c.rank_score+c.search_score) desc,c.created_at desc
limit greatest(1,least(coalesce(p_limit,30),50))
offset greatest(0,least(coalesce(p_offset,0),5000));
$function$
;

CREATE OR REPLACE FUNCTION public.record_video_feed_impression(p_video_id uuid, p_surface text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_viewer uuid := auth.uid();
  v_creator text;
  v_type text;
  v_stage integer := 0;
  v_target bigint := 0;
  v_status text := 'active';
  v_reached_at timestamptz;
  v_inserted integer := 0;
  v_evaluation jsonb;
begin
  if v_viewer is null then
    return jsonb_build_object('recorded',false,'reason','login_required');
  end if;
  if p_video_id is null or p_surface not in ('short_feed','long_feed','search') then
    raise exception 'Invalid feed impression';
  end if;

  select v.user_id,
    case
      when v.video_type in ('short','long') then v.video_type
      when v.height is not null and v.width is not null and v.height > v.width then 'short'
      else 'long'
    end
  into v_creator,v_type
  from public.videos v
  where v.id=p_video_id
    and coalesce(v.processing_status,'published')='published'
    and coalesce(v.visibility,'public')='public'
    and coalesce(v.audience_type,'all')='all'
    and (
      (not exists(select 1 from public.profiles p where p.user_id=v.user_id and p.is_private=true) and not exists(select 1 from public.creator_public_profiles cp where cp.user_id=v.user_id and cp.is_private=true))
      or exists(select 1 from public.followers f where f.follower_id=v_viewer::text and f.following_id=v.user_id)
    );

  if not found then
    return jsonb_build_object('recorded',false,'reason','video_unavailable');
  end if;
  if v_creator=v_viewer::text then
    return jsonb_build_object('recorded',false,'reason','owner_view');
  end if;
  if (p_surface='short_feed' and v_type<>'short')
     or (p_surface='long_feed' and v_type<>'long') then
    raise exception 'Feed surface does not match video type';
  end if;

  if p_surface='short_feed' then
    insert into private.video_distribution_state(video_id,video_type)
    values(p_video_id,'short')
    on conflict(video_id) do nothing;

    select stage_number,stage_target,status,stage_reached_at
      into v_stage,v_target,v_status,v_reached_at
    from private.video_distribution_state
    where video_id=p_video_id
    for update;

    if v_status<>'active' then
      return jsonb_build_object('recorded',false,'reason','distribution_paused','stage',v_stage);
    end if;
    if v_reached_at is not null then
      v_evaluation:=private.evaluate_video_distribution(p_video_id);
      select stage_number,stage_target,status,stage_reached_at
        into v_stage,v_target,v_status,v_reached_at
      from private.video_distribution_state where video_id=p_video_id;
      if v_status<>'active' or v_reached_at is not null then
        return jsonb_build_object('recorded',false,'reason','stage_review_pending','stage',v_stage);
      end if;
    end if;
  end if;

  insert into private.video_feed_impressions(video_id,viewer_id,surface,stage_number)
  values(p_video_id,v_viewer,p_surface,case when p_surface='short_feed' then v_stage else 0 end)
  on conflict(video_id,viewer_id,surface) do nothing;
  get diagnostics v_inserted = row_count;

  if v_inserted=1 and p_surface='short_feed' then
    v_evaluation:=private.evaluate_video_distribution(p_video_id);
    select stage_number,stage_target,status into v_stage,v_target,v_status
    from private.video_distribution_state where video_id=p_video_id;
  end if;

  return jsonb_build_object(
    'recorded',v_inserted=1,'surface',p_surface,
    'stage',case when p_surface='short_feed' then v_stage else 0 end,
    'stage_target',case when p_surface='short_feed' then v_target else 0 end,
    'stage_status',case when p_surface='short_feed' then v_status else 'not_gated' end,
    'evaluation',v_evaluation
  );
end;
$function$
;
