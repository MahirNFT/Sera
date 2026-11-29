-- REVIEW/STAGING ONLY: do not apply to production without isolated integration tests.
-- Existing restrictive client-write policies are intentionally unchanged.
begin;
create table if not exists private.sera_video_ingest_control(
 singleton boolean primary key default true check(singleton),
 enabled boolean not null default false,
 worker_seen_at timestamptz
);
alter table private.sera_video_ingest_control enable row level security;
revoke all on private.sera_video_ingest_control from public,anon,authenticated;
insert into private.sera_video_ingest_control(singleton) values(true) on conflict do nothing;
-- Prevent an authenticated client from deleting its own reservation to reset
-- the atomic daily quota or orphan a still-valid signed upload.
drop policy if exists sera_videos_ingest_delete_hold on public.sera_videos;
create policy sera_videos_ingest_delete_hold on public.sera_videos
 as restrictive for delete to authenticated using(false);

create or replace function public.sera_video_ingest_ready()
returns boolean language sql stable security definer set search_path='' as $$
 select coalesce((select enabled and worker_seen_at>now()-interval '5 minutes'
   and worker_seen_at<=now() from private.sera_video_ingest_control where singleton),false)
$$;
revoke all on function public.sera_video_ingest_ready() from public,anon,authenticated;
grant execute on function public.sera_video_ingest_ready() to service_role;

create or replace function public.sera_video_worker_heartbeat()
returns void language sql security definer set search_path='' as $$
 update private.sera_video_ingest_control set worker_seen_at=now() where singleton
$$;
revoke all on function public.sera_video_worker_heartbeat() from public,anon,authenticated;
grant execute on function public.sera_video_worker_heartbeat() to service_role;

create or replace function public.sera_reserve_video_ingest(p_owner uuid,p_id uuid,p_bytes bigint)
returns text language plpgsql security definer set search_path='' as $$
begin
 if not public.sera_video_ingest_ready() or p_owner is null or p_id is null
 or p_bytes is null or p_bytes not between 1 and 40000000
 or not exists(select 1 from auth.users where id=p_owner and email_confirmed_at is not null)
 then return 'unavailable';end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_owner::text,195));
 if (select count(*) from public.sera_videos where author_id=p_owner and created_at>now()-interval '24 hours')>=10
 then return 'quota';end if;
 insert into public.sera_videos(id,author_id,storage_path,mime_type,byte_size)
 values(p_id,p_owner,p_owner::text||'/'||p_id::text||'.mp4','video/mp4',p_bytes);
 return 'reserved';
end;
$$;
revoke all on function public.sera_reserve_video_ingest(uuid,uuid,bigint) from public,anon,authenticated;
grant execute on function public.sera_reserve_video_ingest(uuid,uuid,bigint) to service_role;

-- Route verifies storage object size before invoking this private transition.
-- Row lock ensures concurrent finalization is idempotent.
create or replace function public.sera_finish_video_ingest(p_owner uuid,p_id uuid,p_bytes bigint,p_caption text,p_duration integer)
returns text language plpgsql security definer set search_path='' as $$
declare current_status text;
begin
 if not public.sera_video_ingest_ready() or p_duration is null or p_duration not between 1 and 120
 or p_caption is null or char_length(p_caption)>2200
 or p_bytes is null or p_bytes not between 1 and 40000000
 or not exists(select 1 from auth.users where id=p_owner and email_confirmed_at is not null)
 then return 'unavailable';end if;
 select status into current_status from public.sera_videos
 where id=p_id and author_id=p_owner and byte_size=p_bytes
 and storage_path=p_owner::text||'/'||p_id::text||'.mp4' and mime_type='video/mp4' for update;
 if not found then return 'missing';end if;
 if current_status<>'reserved' then return current_status;end if;
 -- Metadata is written by storage, not by the client; require the actual object too.
 if not exists(select 1 from storage.objects where bucket_id='sera-video-media'
 and name=p_owner::text||'/'||p_id::text||'.mp4' and metadata->>'size'=p_bytes::text)
 then return 'missing';end if;
 update public.sera_videos set status='processing',caption=p_caption,duration_seconds=p_duration
 where id=p_id and author_id=p_owner and status='reserved';
 return 'processing';
end;
$$;
revoke all on function public.sera_finish_video_ingest(uuid,uuid,bigint,text,integer) from public,anon,authenticated;
grant execute on function public.sera_finish_video_ingest(uuid,uuid,bigint,text,integer) to service_role;
commit;
-- Activation must be a separate operator-approved, verified action. Default remains disabled.
