create or replace function public.get_live_gift_config_secure(p_room_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_room_type text;
  v_rule_code text;
  v_basis_points integer;
begin
  if p_room_id is null then
    raise exception 'LIVE room ID is required.';
  end if;
  select room_type into v_room_type
  from public.live_rooms
  where id = p_room_id and is_live = true;
  if not found then
    raise exception 'Active LIVE room not found.';
  end if;
  v_rule_code := case when v_room_type = 'gaming'
    then 'gaming_stream_gifts' else 'live_gifts' end;
  select basis_points into v_basis_points
  from private.commission_rules
  where rule_code = v_rule_code and status = 'active'
  order by updated_at desc limit 1;
  return jsonb_build_object(
    'enabled', v_basis_points between 0 and 10000,
    'commission_basis_points', v_basis_points,
    'gift_type', case when v_room_type = 'gaming' then 'gaming_stream' else 'live_room' end
  );
end;
$function$;
revoke all on function public.get_live_gift_config_secure(uuid) from public;
revoke all on function public.get_live_gift_config_secure(uuid) from anon;
revoke all on function public.get_live_gift_config_secure(uuid) from authenticated;
grant execute on function public.get_live_gift_config_secure(uuid) to service_role;
