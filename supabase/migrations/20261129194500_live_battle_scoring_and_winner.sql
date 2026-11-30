alter table public.live_battles
  add column if not exists duration_seconds integer not null default 300,
  add column if not exists winner_user_id uuid references auth.users(id) on delete set null,
  add column if not exists is_tie boolean not null default false;

alter table public.live_battle_participants
  add column if not exists score_points bigint not null default 0 check (score_points >= 0);

create table if not exists public.live_battle_score_events (
  id uuid primary key default gen_random_uuid(),
  request_id uuid not null unique,
  battle_id uuid not null references public.live_battles(id) on delete cascade,
  room_id uuid not null references public.live_rooms(id) on delete cascade,
  actor_id uuid not null references auth.users(id) on delete cascade,
  target_user_id uuid not null references auth.users(id) on delete cascade,
  event_type text not null check (event_type in ('like','gift')),
  points bigint not null check (points > 0),
  gift_id uuid references public.live_room_gifts(id) on delete set null,
  created_at timestamptz not null default now()
);
create index if not exists live_battle_score_events_battle_created_idx
  on public.live_battle_score_events(battle_id, created_at desc);
create index if not exists live_battle_score_events_actor_target_idx
  on public.live_battle_score_events(actor_id, target_user_id, created_at desc);

alter table public.live_battle_score_events enable row level security;
revoke all on public.live_battle_score_events from public, anon, authenticated;
grant all on public.live_battle_score_events to service_role;

create or replace function public.live_battle_like(
  p_user_id uuid,
  p_battle_id uuid,
  p_target_user_id uuid,
  p_request_id uuid
) returns jsonb
language plpgsql security definer set search_path = ''
as $function$
declare
  v_battle public.live_battles%rowtype;
  v_score bigint;
begin
  if p_user_id is null or p_battle_id is null or p_target_user_id is null or p_request_id is null then
    raise exception 'Battle like request is incomplete.';
  end if;
  if p_user_id = p_target_user_id then
    raise exception 'You cannot add battle points to yourself.';
  end if;
  if exists (select 1 from public.live_battle_score_events where request_id = p_request_id) then
    select score_points into v_score from public.live_battle_participants
      where battle_id = p_battle_id and user_id = p_target_user_id;
    return jsonb_build_object('ok', true, 'duplicate', true, 'score_points', coalesce(v_score, 0));
  end if;
  select * into v_battle from public.live_battles where id = p_battle_id for update;
  if not found or v_battle.status <> 'active' then
    raise exception 'Battle is not active.';
  end if;
  if not exists (
    select 1 from public.live_battle_participants
    where battle_id = p_battle_id and user_id = p_target_user_id and status = 'joined'
  ) then raise exception 'This creator is not an active battle participant.'; end if;
  if exists (
    select 1 from public.live_battle_score_events
    where battle_id = p_battle_id and actor_id = p_user_id
      and target_user_id = p_target_user_id and event_type = 'like'
      and created_at > now() - interval '2 seconds'
  ) then raise exception 'Please wait before liking this creator again.'; end if;

  insert into public.live_battle_score_events(
    request_id, battle_id, room_id, actor_id, target_user_id, event_type, points
  ) values (p_request_id, p_battle_id, v_battle.room_id, p_user_id, p_target_user_id, 'like', 1);

  update public.live_battle_participants
    set score_points = score_points + 1
    where battle_id = p_battle_id and user_id = p_target_user_id and status = 'joined'
    returning score_points into v_score;
  return jsonb_build_object('ok', true, 'duplicate', false, 'score_points', v_score);
end;
$function$;

create or replace function public.live_battle_record_gift_score()
returns trigger
language plpgsql security definer set search_path = ''
as $function$
declare
  v_battle_id uuid;
begin
  select b.id into v_battle_id
  from public.live_battles b
  join public.live_battle_participants p
    on p.battle_id = b.id and p.user_id = new.creator_id and p.status = 'joined'
  where b.room_id = new.room_id and b.status = 'active'
  order by b.created_at desc limit 1;

  if v_battle_id is not null then
    insert into public.live_battle_score_events(
      request_id, battle_id, room_id, actor_id, target_user_id, event_type, points, gift_id
    ) values (
      new.id, v_battle_id, new.room_id, new.sender_id, new.creator_id, 'gift', new.coins, new.id
    ) on conflict (request_id) do nothing;

    update public.live_battle_participants
      set score_points = score_points + new.coins
      where battle_id = v_battle_id and user_id = new.creator_id and status = 'joined';
  end if;
  return new;
end;
$function$;

drop trigger if exists live_battle_gift_score_after_insert on public.live_room_gifts;
create trigger live_battle_gift_score_after_insert
  after insert on public.live_room_gifts
  for each row execute function public.live_battle_record_gift_score();

create or replace function public.live_battle_status(p_user_id uuid, p_battle_id uuid)
returns jsonb language plpgsql security definer set search_path = ''
as $function$
declare
  v_battle public.live_battles%rowtype;
  v_rows jsonb;
  v_top_score bigint;
  v_top_count integer;
  v_winner uuid;
begin
  select * into v_battle from public.live_battles where id = p_battle_id for update;
  if not found then raise exception 'Battle not found.'; end if;
  if v_battle.created_by <> p_user_id and not exists (
    select 1 from public.live_battle_participants
    where battle_id = p_battle_id and user_id = p_user_id and status = 'joined'
  ) then raise exception 'You are not a member of this battle.'; end if;

  if v_battle.status = 'active' and v_battle.started_at is not null
     and now() >= v_battle.started_at + make_interval(secs => v_battle.duration_seconds) then
    select max(score_points) into v_top_score
      from public.live_battle_participants
      where battle_id = p_battle_id and status = 'joined';
    select count(*) into v_top_count
      from public.live_battle_participants
      where battle_id = p_battle_id and status = 'joined'
        and score_points = coalesce(v_top_score, 0);
    if v_top_count = 1 then
      select user_id into v_winner from public.live_battle_participants
        where battle_id = p_battle_id and status = 'joined'
          and score_points = v_top_score limit 1;
    end if;
    update public.live_battles set status = 'completed', ended_at = now(),
      winner_user_id = v_winner, is_tie = (v_top_count <> 1), updated_at = now()
      where id = p_battle_id returning * into v_battle;
  end if;

  select coalesce(jsonb_agg(jsonb_build_object(
    'user_id', p.user_id, 'seat_number', p.seat_number, 'status', p.status,
    'score_points', p.score_points,
    'display_name', coalesce(nullif(cp.full_name, ''), nullif(cp.username, ''), 'Creator')
  ) order by p.seat_number), '[]'::jsonb)
  into v_rows
  from public.live_battle_participants p
  left join public.creator_public_profiles cp on cp.user_id = p.user_id
  where p.battle_id = p_battle_id and p.status = 'joined';

  return jsonb_build_object(
    'ok', true, 'battle_id', v_battle.id, 'room_id', v_battle.room_id,
    'battle_type', v_battle.battle_type, 'status', v_battle.status,
    'max_participants', v_battle.max_participants, 'participants', v_rows,
    'winner_user_id', v_battle.winner_user_id, 'is_tie', v_battle.is_tie,
    'duration_seconds', v_battle.duration_seconds,
    'remaining_seconds', case
      when v_battle.status <> 'active' or v_battle.started_at is null then 0
      else greatest(0, v_battle.duration_seconds - floor(extract(epoch from (now() - v_battle.started_at)))::integer)
    end
  );
end;
$function$;

create or replace function public.live_battle_finish(p_user_id uuid, p_battle_id uuid)
returns jsonb language plpgsql security definer set search_path = ''
as $function$
declare
  v_battle public.live_battles%rowtype;
  v_top_score bigint;
  v_top_count integer;
  v_winner uuid;
begin
  select * into v_battle from public.live_battles where id = p_battle_id for update;
  if not found then raise exception 'Battle not found.'; end if;
  if v_battle.created_by <> p_user_id then raise exception 'Only the battle host can end this battle.'; end if;
  if v_battle.status in ('completed', 'cancelled') then
    return jsonb_build_object('ok', true, 'status', v_battle.status,
      'winner_user_id', v_battle.winner_user_id, 'is_tie', v_battle.is_tie);
  end if;
  select max(score_points) into v_top_score
    from public.live_battle_participants
    where battle_id = p_battle_id and status = 'joined';
  select count(*) into v_top_count
    from public.live_battle_participants
    where battle_id = p_battle_id and status = 'joined'
      and score_points = coalesce(v_top_score, 0);
  if v_top_count = 1 then
    select user_id into v_winner from public.live_battle_participants
      where battle_id = p_battle_id and status = 'joined'
        and score_points = v_top_score limit 1;
  end if;
  update public.live_battles set status = 'completed', ended_at = now(),
    winner_user_id = v_winner, is_tie = (v_top_count <> 1), updated_at = now()
    where id = p_battle_id returning * into v_battle;
  return jsonb_build_object('ok', true, 'status', v_battle.status,
    'winner_user_id', v_battle.winner_user_id, 'is_tie', v_battle.is_tie,
    'winning_score', coalesce(v_top_score, 0));
end;
$function$;

revoke all on function public.live_battle_like(uuid, uuid, uuid, uuid) from public, anon, authenticated;
revoke all on function public.live_battle_finish(uuid, uuid) from public, anon, authenticated;
revoke all on function public.live_battle_record_gift_score() from public, anon, authenticated;
grant execute on function public.live_battle_like(uuid, uuid, uuid, uuid) to service_role;
grant execute on function public.live_battle_finish(uuid, uuid) to service_role;
