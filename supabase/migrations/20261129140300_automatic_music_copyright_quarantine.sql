create table if not exists private.music_copyright_claims (
  id uuid primary key default gen_random_uuid(),
  track_id uuid not null references public.licensed_music_tracks(id) on delete restrict,
  provider text not null,
  provider_track_id text not null,
  claim_reference text not null,
  claim_type text not null check (claim_type in ('rights_holder_notice','platform_claim','license_conflict','other')),
  evidence_url text not null check (evidence_url ~ '^https://'),
  details text not null default '',
  status text not null default 'pending' check (status in ('pending','confirmed','dismissed')),
  created_by uuid not null references auth.users(id) on delete restrict,
  reviewed_by uuid references auth.users(id) on delete set null,
  reviewed_at timestamptz,
  review_note text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique(track_id, claim_reference)
);
create table if not exists private.music_copyright_claim_events (
  id uuid primary key default gen_random_uuid(),
  claim_id uuid not null references private.music_copyright_claims(id) on delete restrict,
  track_id uuid not null references public.licensed_music_tracks(id) on delete restrict,
  actor_id uuid references auth.users(id) on delete set null,
  event_type text not null check (event_type in ('reported','confirmed','dismissed','repeated_notice')),
  reason text not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
alter table private.music_copyright_claims enable row level security;
alter table private.music_copyright_claim_events enable row level security;
revoke all on private.music_copyright_claims from public, anon, authenticated;
revoke all on private.music_copyright_claim_events from public, anon, authenticated;
grant all on private.music_copyright_claims to service_role;
grant all on private.music_copyright_claim_events to service_role;
alter table public.licensed_music_tracks add column if not exists copyright_quarantined boolean not null default false, add column if not exists copyright_quarantined_at timestamptz, add column if not exists copyright_quarantine_reason text;
alter table public.videos add column if not exists licensed_music_track_id uuid references public.licensed_music_tracks(id) on delete set null, add column if not exists music_copyright_status text not null default 'clear', add column if not exists music_copyright_claim_id uuid references private.music_copyright_claims(id) on delete set null;
do $$ begin
  if not exists (select 1 from pg_constraint where conrelid='public.videos'::regclass and conname='videos_music_copyright_status_check') then
    alter table public.videos add constraint videos_music_copyright_status_check check (music_copyright_status in ('clear','quarantined','needs_replacement','cleared'));
  end if;
end $$;
create index if not exists videos_licensed_music_track_idx on public.videos(licensed_music_track_id) where licensed_music_track_id is not null;
create index if not exists music_copyright_claims_pending_idx on private.music_copyright_claims(status,created_at desc);
create index if not exists music_copyright_claim_events_track_idx on private.music_copyright_claim_events(track_id,created_at desc);
create or replace function public.quarantine_licensed_music_track(p_track_id uuid,p_claim_reference text,p_claim_type text,p_evidence_url text,p_details text,p_reported_by uuid)
returns jsonb language plpgsql security definer set search_path=pg_catalog,public,private as $$
declare v_track public.licensed_music_tracks%rowtype; v_claim_id uuid; v_existing_status text; v_video_count integer:=0; v_favorite_count integer:=0;
begin
  if p_reported_by is null then raise exception 'Authenticated reporter is required'; end if;
  if length(trim(coalesce(p_claim_reference,'')))<3 or length(p_claim_reference)>180 then raise exception 'A valid copyright claim reference is required'; end if;
  if p_claim_type not in ('rights_holder_notice','platform_claim','license_conflict','other') then raise exception 'Unsupported copyright claim type'; end if;
  if p_evidence_url !~ '^https://' or length(p_evidence_url)>2048 then raise exception 'HTTPS evidence URL is required'; end if;
  select * into v_track from public.licensed_music_tracks where id=p_track_id for update;
  if not found then raise exception 'Licensed music track not found'; end if;
  select id,status into v_claim_id,v_existing_status from private.music_copyright_claims where track_id=p_track_id and claim_reference=trim(p_claim_reference);
  if v_claim_id is null then
    if (select count(*) from private.music_copyright_claims where created_by=p_reported_by and status='pending' and created_at>now()-interval '24 hours')>=5 then raise exception 'Daily copyright report limit reached'; end if;
    insert into private.music_copyright_claims(track_id,provider,provider_track_id,claim_reference,claim_type,evidence_url,details,created_by)
    values(v_track.id,v_track.provider,v_track.provider_track_id,trim(p_claim_reference),p_claim_type,p_evidence_url,left(coalesce(p_details,''),1000),p_reported_by)
    returning id,status into v_claim_id,v_existing_status;
    insert into private.music_copyright_claim_events(claim_id,track_id,actor_id,event_type,reason,details)
    values(v_claim_id,v_track.id,p_reported_by,'reported','Copyright claim reported; track automatically quarantined pending owner review',jsonb_build_object('claim_type',p_claim_type,'provider',v_track.provider));
  else
    insert into private.music_copyright_claim_events(claim_id,track_id,actor_id,event_type,reason,details)
    values(v_claim_id,v_track.id,p_reported_by,'repeated_notice','Repeated notice received for an existing copyright claim',jsonb_build_object('claim_type',p_claim_type));
  end if;
  update public.licensed_music_tracks set copyright_quarantined=true,copyright_quarantined_at=coalesce(copyright_quarantined_at,now()),copyright_quarantine_reason='Copyright claim '||trim(p_claim_reference),license_status='revoked',is_active=false,catalog_distribution_allowed=false,video_synchronization_allowed=false,content_id_status='claim_reported',updated_at=now() where id=v_track.id;
  update public.videos set visibility='private',music_copyright_status='needs_replacement',music_copyright_claim_id=v_claim_id where licensed_music_track_id=v_track.id;
  get diagnostics v_video_count=row_count;
  delete from public.music_favorites where provider=v_track.provider and provider_track_id=v_track.provider_track_id;
  get diagnostics v_favorite_count=row_count;
  insert into public.notifications(user_id,actor_id,type,message,is_read)
  select distinct v.user_id,p_reported_by::text,'copyright_music_quarantine','A music track used in your video was quarantined after a copyright report. Your affected video is private until its audio is replaced and reviewed.',false
  from public.videos v where v.music_copyright_claim_id=v_claim_id and v.user_id is not null and v.user_id<>'';
  return jsonb_build_object('ok',true,'claim_id',v_claim_id,'claim_status',v_existing_status,'track_quarantined',true,'affected_videos',v_video_count,'removed_saved_favorites',v_favorite_count);
end; $$;
create or replace function public.review_music_copyright_claim(p_claim_id uuid,p_decision text,p_actor_id uuid,p_review_note text)
returns jsonb language plpgsql security definer set search_path=pg_catalog,public,private as $$
declare v_claim private.music_copyright_claims%rowtype; v_other_open_claims integer;
begin
  if p_actor_id is null then raise exception 'Reviewer is required'; end if;
  if p_decision not in ('confirm','dismiss') then raise exception 'Invalid copyright claim decision'; end if;
  if length(trim(coalesce(p_review_note,'')))<5 then raise exception 'A review note is required'; end if;
  select * into v_claim from private.music_copyright_claims where id=p_claim_id for update;
  if not found then raise exception 'Copyright claim not found'; end if;
  if v_claim.status<>'pending' then raise exception 'Copyright claim was already reviewed'; end if;
  update private.music_copyright_claims set status=case when p_decision='confirm' then 'confirmed' else 'dismissed' end,reviewed_by=p_actor_id,reviewed_at=now(),review_note=left(trim(p_review_note),1000),updated_at=now() where id=p_claim_id;
  insert into private.music_copyright_claim_events(claim_id,track_id,actor_id,event_type,reason,details)
  values(v_claim.id,v_claim.track_id,p_actor_id,case when p_decision='confirm' then 'confirmed' else 'dismissed' end,left(trim(p_review_note),1000),jsonb_build_object('decision',p_decision));
  if p_decision='dismiss' then
    select count(*) into v_other_open_claims from private.music_copyright_claims where track_id=v_claim.track_id and id<>v_claim.id and status in ('pending','confirmed');
    if v_other_open_claims=0 then
      update public.licensed_music_tracks set copyright_quarantined=false,copyright_quarantined_at=null,copyright_quarantine_reason=null,content_id_status='unknown',license_status='revoked',is_active=false,catalog_distribution_allowed=false,video_synchronization_allowed=false,updated_at=now() where id=v_claim.track_id;
    end if;
  else
    update public.licensed_music_tracks set copyright_quarantined=true,license_status='revoked',is_active=false,catalog_distribution_allowed=false,video_synchronization_allowed=false,content_id_status='claim_reported',updated_at=now() where id=v_claim.track_id;
  end if;
  return jsonb_build_object('ok',true,'claim_id',v_claim.id,'decision',p_decision,'track_remains_unavailable',true);
end; $$;
revoke all on function public.quarantine_licensed_music_track(uuid,text,text,text,text,uuid) from public,anon,authenticated;
revoke all on function public.review_music_copyright_claim(uuid,text,uuid,text) from public,anon,authenticated;
grant execute on function public.quarantine_licensed_music_track(uuid,text,text,text,text,uuid) to service_role;
grant execute on function public.review_music_copyright_claim(uuid,text,uuid,text) to service_role;
