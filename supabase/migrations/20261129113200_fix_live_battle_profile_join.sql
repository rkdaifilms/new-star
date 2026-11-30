create or replace function public.live_battle_status(p_user_id uuid,p_battle_id uuid)
returns jsonb language plpgsql security definer set search_path='' as $function$
declare v_battle public.live_battles%rowtype; v_rows jsonb;
begin
 select * into v_battle from public.live_battles where id=p_battle_id;
 if not found then raise exception 'Battle not found.'; end if;
 if v_battle.created_by<>p_user_id and not exists(
   select 1 from public.live_battle_participants where battle_id=p_battle_id and user_id=p_user_id and status='joined'
 ) then raise exception 'You are not a member of this battle.'; end if;
 select coalesce(jsonb_agg(jsonb_build_object(
   'user_id',p.user_id,'seat_number',p.seat_number,'status',p.status,
   'display_name',coalesce(nullif(cp.full_name,''),nullif(cp.username,''),'Creator')
 ) order by p.seat_number),'[]'::jsonb)
 into v_rows from public.live_battle_participants p
 left join public.creator_public_profiles cp on cp.user_id=p.user_id::text
 where p.battle_id=p_battle_id and p.status='joined';
 return jsonb_build_object('ok',true,'battle_id',v_battle.id,'room_id',v_battle.room_id,
   'battle_type',v_battle.battle_type,'status',v_battle.status,
   'max_participants',v_battle.max_participants,'participants',v_rows);
end;$function$;
revoke all on function public.live_battle_status(uuid,uuid) from public,anon,authenticated;
grant execute on function public.live_battle_status(uuid,uuid) to service_role;
