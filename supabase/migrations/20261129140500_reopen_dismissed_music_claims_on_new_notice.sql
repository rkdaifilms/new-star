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
  elsif v_existing_status='dismissed' then
    update private.music_copyright_claims
    set status='pending',claim_type=p_claim_type,evidence_url=p_evidence_url,
        details=left(coalesce(p_details,''),1000),created_by=p_reported_by,
        created_at=now(),updated_at=now(),reviewed_by=null,reviewed_at=null,
        review_note=null
    where id=v_claim_id;
    v_existing_status := 'pending';
    insert into private.music_copyright_claim_events(claim_id,track_id,actor_id,event_type,reason,details)
    values(v_claim_id,v_track.id,p_reported_by,'reported','New evidence reopened a previously dismissed copyright claim',jsonb_build_object('claim_type',p_claim_type,'provider',v_track.provider));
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
revoke all on function public.quarantine_licensed_music_track(uuid,text,text,text,text,uuid) from public,anon,authenticated;
grant execute on function public.quarantine_licensed_music_track(uuid,text,text,text,text,uuid) to service_role;
