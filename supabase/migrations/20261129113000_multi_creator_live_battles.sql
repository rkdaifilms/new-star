create table if not exists public.live_battles (
  id uuid primary key default gen_random_uuid(),
  room_id uuid not null references public.live_rooms(id) on delete cascade,
  battle_type text not null check (battle_type in ('live','gaming')),
  max_participants smallint not null check (max_participants between 2 and 4),
  status text not null default 'lobby' check (status in ('lobby','active','completed','cancelled')),
  created_by uuid not null references auth.users(id) on delete cascade,
  started_at timestamptz,
  ended_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create unique index if not exists live_battles_one_open_per_room
  on public.live_battles(room_id) where status in ('lobby','active');
create index if not exists live_battles_status_created_idx on public.live_battles(status,created_at desc);
create table if not exists public.live_battle_participants (
  id uuid primary key default gen_random_uuid(),
  battle_id uuid not null references public.live_battles(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  seat_number smallint not null check (seat_number between 1 and 4),
  status text not null default 'joined' check (status in ('joined','left')),
  joined_at timestamptz not null default now(),
  left_at timestamptz,
  unique (battle_id,user_id),
  unique (battle_id,seat_number)
);
create index if not exists live_battle_participants_user_idx on public.live_battle_participants(user_id,battle_id);
alter table public.live_battles enable row level security;
alter table public.live_battle_participants enable row level security;
revoke all on public.live_battles from anon,authenticated;
revoke all on public.live_battle_participants from anon,authenticated;

create or replace function public.live_battle_create(p_user_id uuid,p_room_id uuid,p_battle_type text,p_max_participants smallint)
returns jsonb language plpgsql security definer set search_path='' as $function$
declare v_room public.live_rooms%rowtype; v_battle_id uuid;
begin
 if p_user_id is null or p_room_id is null then raise exception 'Battle host and room are required.'; end if;
 if p_battle_type not in ('live','gaming') then raise exception 'Invalid battle type.'; end if;
 if p_max_participants not between 2 and 4 then raise exception 'Battle must allow 2 to 4 creators.'; end if;
 select * into v_room from public.live_rooms where id=p_room_id and creator_id=p_user_id::text and is_live=true for update;
 if not found then raise exception 'Start your own active LIVE room before creating a battle.'; end if;
 if (p_battle_type='gaming' and v_room.room_type<>'gaming') or (p_battle_type='live' and v_room.room_type='gaming') then
   raise exception 'Battle type must match the active LIVE room type.';
 end if;
 if exists(select 1 from public.live_battles where room_id=p_room_id and status in ('lobby','active')) then
   raise exception 'This LIVE room already has an open battle.';
 end if;
 insert into public.live_battles(room_id,battle_type,max_participants,created_by) values(p_room_id,p_battle_type,p_max_participants,p_user_id) returning id into v_battle_id;
 insert into public.live_battle_participants(battle_id,user_id,seat_number) values(v_battle_id,p_user_id,1);
 return jsonb_build_object('ok',true,'battle_id',v_battle_id,'status','lobby','battle_type',p_battle_type,'max_participants',p_max_participants,'participant_count',1);
end;$function$;

create or replace function public.live_battle_join(p_user_id uuid,p_battle_id uuid)
returns jsonb language plpgsql security definer set search_path='' as $function$
declare v_battle public.live_battles%rowtype; v_room public.live_rooms%rowtype; v_seat smallint; v_count integer;
begin
 if p_user_id is null or p_battle_id is null then raise exception 'Battle and creator are required.'; end if;
 select * into v_battle from public.live_battles where id=p_battle_id for update;
 if not found or v_battle.status not in ('lobby','active') then raise exception 'Battle is not accepting creators.'; end if;
 select * into v_room from public.live_rooms where id=v_battle.room_id and is_live=true;
 if not found then raise exception 'LIVE room has ended.'; end if;
 if v_battle.created_by<>p_user_id and not exists(select 1 from public.live_room_participants p where p.room_id=v_battle.room_id and p.user_id=p_user_id and p.status='admitted' and p.left_at is null) then
   raise exception 'Join the LIVE guest seat and get host approval before entering the battle.';
 end if;
 if exists(select 1 from public.live_battle_participants where battle_id=p_battle_id and user_id=p_user_id and status='joined') then
   select count(*)::integer into v_count from public.live_battle_participants where battle_id=p_battle_id and status='joined';
   return jsonb_build_object('ok',true,'battle_id',p_battle_id,'status',v_battle.status,'participant_count',v_count,'duplicate',true);
 end if;
 select count(*)::integer into v_count from public.live_battle_participants where battle_id=p_battle_id and status='joined';
 if v_count>=v_battle.max_participants then raise exception 'Battle is full (maximum four creators).'; end if;
 select s into v_seat from generate_series(1,4) s where not exists(select 1 from public.live_battle_participants p where p.battle_id=p_battle_id and p.status='joined' and p.seat_number=s) order by s limit 1;
 insert into public.live_battle_participants(battle_id,user_id,seat_number,status,joined_at,left_at) values(p_battle_id,p_user_id,v_seat,'joined',now(),null)
 on conflict(battle_id,user_id) do update set seat_number=excluded.seat_number,status='joined',joined_at=now(),left_at=null;
 v_count:=v_count+1;
 if v_count>=2 and v_battle.status='lobby' then update public.live_battles set status='active',started_at=now(),updated_at=now() where id=p_battle_id; v_battle.status:='active'; end if;
 return jsonb_build_object('ok',true,'battle_id',p_battle_id,'status',v_battle.status,'seat_number',v_seat,'participant_count',v_count,'max_participants',v_battle.max_participants);
end;$function$;

create or replace function public.live_battle_leave(p_user_id uuid,p_battle_id uuid)
returns jsonb language plpgsql security definer set search_path='' as $function$
declare v_battle public.live_battles%rowtype; v_count integer;
begin
 select * into v_battle from public.live_battles where id=p_battle_id for update;
 if not found then raise exception 'Battle not found.'; end if;
 if v_battle.created_by=p_user_id then
   update public.live_battles set status='cancelled',ended_at=now(),updated_at=now() where id=p_battle_id and status in ('lobby','active');
   update public.live_battle_participants set status='left',left_at=now() where battle_id=p_battle_id and status='joined';
   return jsonb_build_object('ok',true,'status','cancelled');
 end if;
 update public.live_battle_participants set status='left',left_at=now() where battle_id=p_battle_id and user_id=p_user_id and status='joined';
 if not found then raise exception 'You are not an active battle participant.'; end if;
 select count(*)::integer into v_count from public.live_battle_participants where battle_id=p_battle_id and status='joined';
 if v_count<2 then update public.live_battles set status='lobby',started_at=null,updated_at=now() where id=p_battle_id and status='active'; end if;
 return jsonb_build_object('ok',true,'status',case when v_count<2 then 'lobby' else v_battle.status end,'participant_count',v_count);
end;$function$;

create or replace function public.live_battle_status(p_user_id uuid,p_battle_id uuid)
returns jsonb language plpgsql security definer set search_path='' as $function$
declare v_battle public.live_battles%rowtype; v_rows jsonb;
begin
 select * into v_battle from public.live_battles where id=p_battle_id;
 if not found then raise exception 'Battle not found.'; end if;
 if v_battle.created_by<>p_user_id and not exists(select 1 from public.live_battle_participants where battle_id=p_battle_id and user_id=p_user_id and status='joined') then
   raise exception 'You are not a member of this battle.';
 end if;
 select coalesce(jsonb_agg(jsonb_build_object('user_id',p.user_id,'seat_number',p.seat_number,'status',p.status,'display_name',coalesce(nullif(cp.full_name,''),nullif(cp.username,''),'Creator')) order by p.seat_number),'[]'::jsonb)
 into v_rows from public.live_battle_participants p left join public.creator_public_profiles cp on cp.user_id=p.user_id
 where p.battle_id=p_battle_id and p.status='joined';
 return jsonb_build_object('ok',true,'battle_id',v_battle.id,'room_id',v_battle.room_id,'battle_type',v_battle.battle_type,'status',v_battle.status,'max_participants',v_battle.max_participants,'participants',v_rows);
end;$function$;

revoke all on function public.live_battle_create(uuid,uuid,text,smallint) from public,anon,authenticated;
revoke all on function public.live_battle_join(uuid,uuid) from public,anon,authenticated;
revoke all on function public.live_battle_leave(uuid,uuid) from public,anon,authenticated;
revoke all on function public.live_battle_status(uuid,uuid) from public,anon,authenticated;
grant execute on function public.live_battle_create(uuid,uuid,text,smallint) to service_role;
grant execute on function public.live_battle_join(uuid,uuid) to service_role;
grant execute on function public.live_battle_leave(uuid,uuid) to service_role;
grant execute on function public.live_battle_status(uuid,uuid) to service_role;
