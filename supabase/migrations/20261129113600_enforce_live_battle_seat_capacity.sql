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
 if coalesce(v_room.seat_capacity,1)<p_max_participants then
   raise exception 'Increase LIVE guest seat capacity to at least % before creating this battle.',p_max_participants;
 end if;
 if exists(select 1 from public.live_battles where room_id=p_room_id and status in ('lobby','active')) then
   raise exception 'This LIVE room already has an open battle.';
 end if;
 insert into public.live_battles(room_id,battle_type,max_participants,created_by)
 values(p_room_id,p_battle_type,p_max_participants,p_user_id) returning id into v_battle_id;
 insert into public.live_battle_participants(battle_id,user_id,seat_number)
 values(v_battle_id,p_user_id,1);
 return jsonb_build_object('ok',true,'battle_id',v_battle_id,'status','lobby',
   'battle_type',p_battle_type,'max_participants',p_max_participants,'participant_count',1);
end;$function$;
revoke all on function public.live_battle_create(uuid,uuid,text,smallint) from public,anon,authenticated;
grant execute on function public.live_battle_create(uuid,uuid,text,smallint) to service_role;
