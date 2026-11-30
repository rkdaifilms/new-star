-- Video-level copyright claims: preserve playback only when a signed rights-holder event allows it.
-- A formal copyright strike is attached to the video, never automatically to the whole creator account.
alter table public.videos
  add column if not exists music_copyright_playback_policy text not null default 'review',
  add column if not exists music_copyright_strike boolean not null default false,
  add column if not exists creator_monetization_excluded boolean not null default false;

do $$ begin
  if not exists (
    select 1 from pg_constraint
    where conrelid='public.videos'::regclass
      and conname='videos_music_copyright_playback_policy_check'
  ) then
    alter table public.videos
      add constraint videos_music_copyright_playback_policy_check
      check (music_copyright_playback_policy in ('review','allow','mute','block'));
  end if;
end $$;

alter table private.music_copyright_claims
  add column if not exists playback_policy text not null default 'review',
  add column if not exists verified_rights_holder boolean not null default false;

-- Keep the existing RPC signature used by creator reports and trusted provider webhooks.
do $$
declare
  v_def text;
  v_old text := 'update public.videos set visibility=''private'',music_copyright_status=''needs_replacement'',music_copyright_claim_id=v_claim_id where licensed_music_track_id=v_track.id;';
  v_new text := 'update public.videos set visibility=case when music_copyright_playback_policy=''allow'' then visibility else ''private'' end,music_copyright_status=case when music_copyright_playback_policy=''allow'' then ''quarantined'' else ''needs_replacement'' end,music_copyright_claim_id=v_claim_id,creator_monetization_excluded=true where licensed_music_track_id=v_track.id;';
begin
  select pg_get_functiondef('public.quarantine_licensed_music_track(uuid,text,text,text,text,uuid)'::regprocedure) into v_def;
  if position(v_old in v_def)>0 then
    execute replace(v_def,v_old,v_new);
  elsif position(v_new in v_def)=0 then
    raise exception 'Unexpected copyright quarantine RPC definition; refusing unsafe migration';
  end if;
end $$;

-- A revoked catalog track no longer forces an allowed video private.
create or replace function public.private_videos_when_music_rights_revoke()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
begin
  if new.is_active is distinct from true
     or new.copyright_quarantined is distinct from false
     or new.license_status is distinct from 'approved'
     or new.catalog_distribution_allowed is distinct from true
     or new.video_synchronization_allowed is distinct from true
     or new.content_id_status is distinct from 'verified_clear'
     or coalesce(new.license_id, '') not in ('cc0','pdm','by')
     or (new.license_expires_at is not null and new.license_expires_at <= now())
     or coalesce(cardinality(new.territory_codes), 0) = 0 then
    update public.videos
       set visibility = case when music_copyright_playback_policy='allow' then visibility else 'private' end,
           music_copyright_status = case when music_copyright_playback_policy='allow' then 'quarantined' else 'needs_replacement' end,
           creator_monetization_excluded = true
     where licensed_music_track_id = new.id;
  end if;
  return new;
end;
$$;

-- Exclude affected videos from both long-form watch-hour and short-view eligibility calculations.
do $$
declare
  v_def text;
  v_old text := 'and coalesce(v.audience_type, ''all'') = ''all'' and coalesce(v.creator_monetization_excluded, false) = false';
  v_new text := 'and coalesce(v.audience_type, ''all'') = ''all'' and coalesce(v.creator_monetization_excluded, false) = false and coalesce(v.creator_monetization_excluded, false) = false';
  v_count integer;
begin
  select pg_get_functiondef('public.get_creator_monetization_progress()'::regprocedure) into v_def;
  v_count := (length(v_def) - length(replace(v_def, v_old, ''))) / length(v_old);
  if v_count = 2 then
    execute replace(v_def, v_old, v_new);
  elsif v_count = 0 and position(v_new in v_def) > 0 then
    null;
  else
    raise exception 'Unexpected creator monetization query; refusing unsafe eligibility migration';
  end if;
end $$;

create index if not exists videos_creator_monetization_excluded_idx
  on public.videos(creator_monetization_excluded, user_id)
  where creator_monetization_excluded = true;
