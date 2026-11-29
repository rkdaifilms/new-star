drop trigger if exists live_battle_gift_score_after_insert on public.live_room_gifts;
drop function if exists public.live_battle_record_gift_score();

comment on table public.live_battle_score_events is
  'Battle score events are non-monetary engagement only. Coin gifts do not add battle points or affect winner selection.';
