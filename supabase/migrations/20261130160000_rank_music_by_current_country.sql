-- Put songs from the creator's current country first while keeping
-- every other country searchable when the track is licensed in this territory.
drop function if exists public.search_licensed_music(text, text[], text, integer);
drop function if exists public.browse_licensed_music(text[], text, text, integer);

create function public.search_licensed_music(
  p_query text,
  p_language_tags text[] default '{}',
  p_country_code text default null,
  p_limit integer default 30
)
returns table(
  id uuid, title text, artist text, album text, language_tag text, country_code text,
  genres text[], duration_seconds integer, preview_url text, artwork_url text, usage_count bigint,
  license_id text, license_version text, license_url text, source_url text, attribution_text text
)
language sql stable security definer set search_path = public
as $$
  with params as (
    select trim(coalesce(p_query,'')) as q,
           coalesce(p_language_tags,'{}') as languages,
           upper(nullif(trim(coalesce(p_country_code,'')),'')) as country
  )
  select t.id,t.title,t.artist,t.album,t.language_tag,t.country_code,t.genres,
         t.duration_seconds,t.preview_url,t.artwork_url,t.usage_count,
         t.license_id,t.license_version,t.license_url,t.source_url,t.attribution_text
  from public.licensed_music_tracks t cross join params p
  where auth.uid() is not null
    and char_length(p.q) between 1 and 120
    and t.is_active = true
    and t.license_status = 'approved'
    and t.catalog_distribution_allowed = true
    and t.video_synchronization_allowed = true
    and t.content_id_status in ('not_registered','verified_clear')
    and t.license_id in ('cc0','pdm','by','by-sa')
    and (t.license_expires_at is null or t.license_expires_at > now())
    and cardinality(t.territory_codes) > 0
    and p.country is not null
    and p.country = any(select upper(x) from unnest(t.territory_codes) x)
    and (t.title ilike '%' || p.q || '%'
      or t.artist ilike '%' || p.q || '%'
      or coalesce(t.album,'') ilike '%' || p.q || '%'
      or exists(select 1 from unnest(t.genres) g where g ilike '%' || p.q || '%'))
  order by
    case when upper(coalesce(t.country_code,'')) = p.country then 0 else 1 end,
    case when lower(t.language_tag) = any(select lower(x) from unnest(p.languages) x) then 0 else 1 end,
    t.usage_count desc,t.title asc
  limit least(greatest(coalesce(p_limit,30),1),50);
$$;

create function public.browse_licensed_music(
  p_language_tags text[] default '{}',
  p_country_code text default null,
  p_sort text default 'trending',
  p_limit integer default 30
)
returns table(
  id uuid, title text, artist text, album text, language_tag text, country_code text,
  genres text[], duration_seconds integer, preview_url text, artwork_url text, usage_count bigint,
  license_id text, license_version text, license_url text, source_url text, attribution_text text
)
language sql stable security definer set search_path = public
as $$
  with params as (
    select coalesce(p_language_tags,'{}') as languages,
           upper(nullif(trim(coalesce(p_country_code,'')),'')) as country,
           case when p_sort in ('trending','new') then p_sort else 'trending' end as sort_mode
  )
  select t.id,t.title,t.artist,t.album,t.language_tag,t.country_code,t.genres,
         t.duration_seconds,t.preview_url,t.artwork_url,t.usage_count,
         t.license_id,t.license_version,t.license_url,t.source_url,t.attribution_text
  from public.licensed_music_tracks t cross join params p
  where auth.uid() is not null
    and t.is_active = true
    and t.license_status = 'approved'
    and t.catalog_distribution_allowed = true
    and t.video_synchronization_allowed = true
    and t.content_id_status in ('not_registered','verified_clear')
    and t.license_id in ('cc0','pdm','by','by-sa')
    and (t.license_expires_at is null or t.license_expires_at > now())
    and cardinality(t.territory_codes) > 0
    and p.country is not null
    and p.country = any(select upper(x) from unnest(t.territory_codes) x)
  order by
    case when upper(coalesce(t.country_code,'')) = p.country then 0 else 1 end,
    case when lower(t.language_tag) = any(select lower(x) from unnest(p.languages) x) then 0 else 1 end,
    case when p.sort_mode = 'trending' then t.usage_count end desc nulls last,
    case when p.sort_mode = 'new' then t.created_at end desc nulls last,
    t.title asc
  limit least(greatest(coalesce(p_limit,30),1),50);
$$;

revoke all on function public.search_licensed_music(text,text[],text,integer) from public, anon;
revoke all on function public.browse_licensed_music(text[],text,text,integer) from public, anon;
grant execute on function public.search_licensed_music(text,text[],text,integer) to authenticated, service_role;
grant execute on function public.browse_licensed_music(text[],text,text,integer) to authenticated, service_role;
