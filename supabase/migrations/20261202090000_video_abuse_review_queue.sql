create table if not exists private.video_abuse_review_queue (
  id uuid primary key default gen_random_uuid(),
  viewer_id uuid not null,
  creator_id uuid not null,
  video_id uuid not null,
  risk_score smallint not null check (risk_score between 0 and 100),
  signal_count integer not null default 1,
  evidence jsonb not null default '[]'::jsonb,
  status text not null default 'pending' check (status in ('pending','in_review','confirmed','dismissed')),
  created_at timestamptz not null default now(),
  signal_day date generated always as ((created_at at time zone 'UTC')::date) stored,
  updated_at timestamptz not null default now(),
  reviewed_by uuid,
  reviewed_at timestamptz,
  constraint video_abuse_review_queue_daily_unique unique (viewer_id,creator_id,video_id,signal_day)
);
revoke all on table private.video_abuse_review_queue from public, anon, authenticated;
grant all on table private.video_abuse_review_queue to service_role;
create or replace function private.enqueue_video_abuse_review() returns trigger
language plpgsql security definer set search_path = '' as $function$
declare v_score smallint; v_count integer; v_evidence jsonb;
begin
  if new.risk_score < 60 and new.review_status <> 'needs_review' then return new; end if;
  select least(100, greatest(max(s.risk_score),
      sum(least(s.risk_score, 35)) + greatest(count(distinct s.signal_code)-1,0)*10))::smallint,
    count(*)::integer,
    coalesce(jsonb_agg(jsonb_build_object('signal',s.signal_code,'count',s.occurrence_count,'score',s.risk_score,'first_seen',s.first_seen_at,'last_seen',s.last_seen_at) order by s.last_seen_at desc),'[]'::jsonb)
  into v_score,v_count,v_evidence
  from private.video_watch_risk_signals s
  where s.viewer_id=new.viewer_id and s.creator_id=new.creator_id and s.video_id=new.video_id
    and s.last_seen_at >= now()-interval '24 hours';
  if coalesce(v_score,0) < 60 then return new; end if;
  insert into private.video_abuse_review_queue(viewer_id,creator_id,video_id,risk_score,signal_count,evidence)
  values(new.viewer_id,new.creator_id,new.video_id,v_score,coalesce(v_count,1),v_evidence)
  on conflict on constraint video_abuse_review_queue_daily_unique
  do update set risk_score=greatest(private.video_abuse_review_queue.risk_score,excluded.risk_score),
    signal_count=excluded.signal_count,evidence=excluded.evidence,updated_at=now(),
    status=case when private.video_abuse_review_queue.status in ('confirmed','dismissed') then private.video_abuse_review_queue.status else 'pending' end;
  return new;
end;
$function$;
drop trigger if exists enqueue_video_abuse_review on private.video_watch_risk_signals;
create trigger enqueue_video_abuse_review after insert or update of risk_score,review_status,last_seen_at
on private.video_watch_risk_signals for each row execute function private.enqueue_video_abuse_review();
