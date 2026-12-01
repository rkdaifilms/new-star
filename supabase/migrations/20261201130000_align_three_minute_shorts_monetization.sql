-- Align backend view accounting with New Star's explicit Short/Long upload format.
-- New Star Shorts are portrait/square and may be up to 180 seconds.

do $migration$
declare
  v_definition text;
  v_old text;
begin
  -- Watch-time credit: explicit Long format wins; 1-3 minute Shorts must not count as Long watch hours.
  select pg_get_functiondef('public.heartbeat_video_watch_session(uuid,numeric,boolean)'::regprocedure)
    into v_definition;

  v_old := '  v_video_type text;';
  if position(v_old in v_definition)=0 then raise exception 'heartbeat declaration anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    '  v_video_type text;' || E'\n' ||
    '  v_declared_video_type text;' || E'\n' ||
    '  v_width integer;' || E'\n' ||
    '  v_height integer;');

  v_old := ' select duration_seconds,user_id into v_duration,v_creator from public.videos where id=v_session.video_id;' ||
           E'\n v_video_type:=case when coalesce(v_duration,0)<=60 then ''short'' else ''long'' end;';
  if position(v_old in v_definition)=0 then raise exception 'heartbeat video type anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    ' select duration_seconds,user_id,video_type,width,height' ||
    ' into v_duration,v_creator,v_declared_video_type,v_width,v_height' ||
    ' from public.videos where id=v_session.video_id;' || E'\n' ||
    ' v_video_type:=case' || E'\n' ||
    '   when v_declared_video_type=''short'' then ''short''' || E'\n' ||
    '   when v_declared_video_type=''long'' then ''long''' || E'\n' ||
    '   when v_declared_video_type=''square'' and coalesce(v_duration,0)<=180 then ''short''' || E'\n' ||
    '   when coalesce(v_duration,0)<=180 and coalesce(v_height,0)>=coalesce(v_width,0) then ''short''' || E'\n' ||
    '   else ''long'' end;');

  v_old := ' if v_delta>0 and v_duration>60 and v_duration<=10800 and v_video_type=''long''';
  if position(v_old in v_definition)=0 then raise exception 'heartbeat long watch-time anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    ' if v_delta>0 and v_duration between 1 and 10800 and v_video_type=''long''');
  execute v_definition;

  -- Creator eligibility dashboard: count 1-180 second Shorts, and classify explicit formats first.
  select pg_get_functiondef('public.get_creator_monetization_progress()'::regprocedure)
    into v_definition;

  v_old := '    AND v.duration_seconds > 60' || E'\n' ||
           '    AND v.duration_seconds <= 10800' || E'\n' ||
           '    AND coalesce(v.video_type,''long'')=''long''';
  if position(v_old in v_definition)=0 then raise exception 'monetization watch-time anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    '    AND v.duration_seconds BETWEEN 1 AND 10800' || E'\n' ||
    '    AND coalesce(v.video_type,''long'')=''long''');

  v_old := '    AND v.duration_seconds BETWEEN 1 AND 60' || E'\n' ||
           '    AND coalesce(v.video_type,''short'')=''short''';
  if position(v_old in v_definition)=0 then raise exception 'monetization short-view anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    '    AND v.duration_seconds BETWEEN 1 AND 180' || E'\n' ||
    '    AND coalesce(v.video_type,''short'') IN (''short'',''square'')');

  v_old := '        WHEN v.duration_seconds BETWEEN 1 AND 60 THEN ''short''' || E'\n' ||
           '        WHEN v.duration_seconds > 60 THEN ''long''' || E'\n' ||
           '        WHEN v.video_type IN (''short'',''long'') THEN v.video_type' || E'\n' ||
           '        ELSE ''long''';
  if position(v_old in v_definition)=0 then raise exception 'monetization all-time classification anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    '        WHEN v.video_type=''short'' THEN ''short''' || E'\n' ||
    '        WHEN v.video_type=''long'' THEN ''long''' || E'\n' ||
    '        WHEN v.video_type=''square'' AND v.duration_seconds BETWEEN 1 AND 180 THEN ''short''' || E'\n' ||
    '        WHEN v.duration_seconds BETWEEN 1 AND 180 AND v.height>=v.width THEN ''short''' || E'\n' ||
    '        ELSE ''long''');
  execute v_definition;

  -- Secure gift transaction uses the same thresholds as the eligibility dashboard.
  select pg_get_functiondef('public.send_creator_gift_secure(uuid,text,text,integer,uuid)'::regprocedure)
    into v_definition;

  v_old := '    AND v.duration_seconds > 60 AND v.duration_seconds <= 10800' || E'\n' ||
           '    AND COALESCE(v.video_type, ''long'') = ''long''';
  if position(v_old in v_definition)=0 then raise exception 'gift watch-time anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    '    AND v.duration_seconds BETWEEN 1 AND 10800' || E'\n' ||
    '    AND COALESCE(v.video_type, ''long'') = ''long''');

  v_old := '    AND v.duration_seconds BETWEEN 1 AND 60' || E'\n' ||
           '    AND COALESCE(v.video_type, ''short'') = ''short''';
  if position(v_old in v_definition)=0 then raise exception 'gift short-view anchor changed'; end if;
  v_definition := replace(v_definition,v_old,
    '    AND v.duration_seconds BETWEEN 1 AND 180' || E'\n' ||
    '    AND COALESCE(v.video_type, ''short'') IN (''short'',''square'')');
  execute v_definition;
end;
$migration$;


-- Repair historical deduped view classification created by the old 60-second rule.
update private.video_view_dedupe d
   set video_type = case
     when v.video_type='short' then 'short'
     when v.video_type='long' then 'long'
     when v.video_type='square' and v.duration_seconds between 1 and 180 then 'short'
     when v.duration_seconds between 1 and 180 and coalesce(v.height,0)>=coalesce(v.width,0) then 'short'
     else 'long'
   end
  from public.videos v
 where v.id=d.video_id
   and d.video_type is distinct from case
     when v.video_type='short' then 'short'
     when v.video_type='long' then 'long'
     when v.video_type='square' and v.duration_seconds between 1 and 180 then 'short'
     when v.duration_seconds between 1 and 180 and coalesce(v.height,0)>=coalesce(v.width,0) then 'short'
     else 'long'
   end;

-- The former 60-second cutoff incorrectly credited 61-180 second Shorts as Long watch hours.
delete from private.creator_watch_daily d
using public.videos v
where v.id=d.video_id
  and v.video_type in ('short','square')
  and v.duration_seconds between 61 and 180;
