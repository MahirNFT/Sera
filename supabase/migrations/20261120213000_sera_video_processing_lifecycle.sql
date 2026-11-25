-- Phase 1B: private video processing lifecycle. This intentionally does not publish videos.
-- Run after 20261120210000_sera_video_first_foundation.sql.
ALTER TABLE public.sera_videos DROP CONSTRAINT IF EXISTS sera_videos_status_check;
ALTER TABLE public.sera_videos ADD CONSTRAINT sera_videos_status_check
  CHECK (status IN ('reserved','processing','transcoding','processing_failed','pending_review','published','rejected'));
ALTER TABLE public.sera_videos
  ADD COLUMN IF NOT EXISTS processed_storage_path text,
  ADD COLUMN IF NOT EXISTS processed_byte_size bigint,
  ADD COLUMN IF NOT EXISTS processed_at timestamptz,
  ADD COLUMN IF NOT EXISTS processing_started_at timestamptz,
  ADD COLUMN IF NOT EXISTS processing_attempts integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS processing_error text,
  ADD COLUMN IF NOT EXISTS original_deleted_at timestamptz;
ALTER TABLE public.sera_videos DROP CONSTRAINT IF EXISTS sera_videos_processed_path_check;
ALTER TABLE public.sera_videos ADD CONSTRAINT sera_videos_processed_path_check
  CHECK (processed_storage_path IS NULL OR
    (processed_storage_path ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/(720p|480p|original|attempt-[1-3])\.mp4$'
      AND split_part(processed_storage_path,'/',1) = author_id::text
      AND split_part(processed_storage_path,'/',2) = id::text));
ALTER TABLE public.sera_videos DROP CONSTRAINT IF EXISTS sera_videos_processed_bytes_check;
ALTER TABLE public.sera_videos ADD CONSTRAINT sera_videos_processed_bytes_check
  CHECK (processed_byte_size IS NULL OR processed_byte_size BETWEEN 1 AND 40000000);
ALTER TABLE public.sera_videos DROP CONSTRAINT IF EXISTS sera_videos_published_processed_check;
ALTER TABLE public.sera_videos ADD CONSTRAINT sera_videos_published_processed_check
  CHECK (status <> 'published' OR
    (processed_storage_path IS NOT NULL AND processed_byte_size IS NOT NULL AND processed_at IS NOT NULL));
CREATE INDEX IF NOT EXISTS sera_videos_processing_queue
  ON public.sera_videos (created_at, id) WHERE status = 'processing';
-- Members can only advance their own reserved record into processing. All later
-- transitions are server-side, using a separately secured worker.
DROP POLICY IF EXISTS sera_videos_finish ON public.sera_videos;
CREATE POLICY sera_videos_finish ON public.sera_videos FOR UPDATE TO authenticated
  USING (author_id = (SELECT auth.uid()) AND status = 'reserved' AND (SELECT private.account_verified()))
  WITH CHECK (author_id = (SELECT auth.uid()) AND status = 'processing' AND (SELECT private.account_verified()));
INSERT INTO storage.buckets (id,name,public,file_size_limit,allowed_mime_types)
VALUES ('sera-video-processed','sera-video-processed',false,40000000,ARRAY['video/mp4'])
ON CONFLICT (id) DO UPDATE SET public = false,
  file_size_limit = 40000000, allowed_mime_types = ARRAY['video/mp4'];
DROP POLICY IF EXISTS sera_video_processed_read ON storage.objects;
CREATE POLICY sera_video_processed_read ON storage.objects FOR SELECT TO authenticated
USING (
  bucket_id = 'sera-video-processed' AND EXISTS (
    SELECT 1 FROM public.sera_videos v
    WHERE v.processed_storage_path = name
      AND (v.status = 'published' OR v.author_id = (SELECT auth.uid()))
  )
);
-- After publishing, other members should receive only the compressed rendition.
-- Source uploads stay readable by their owner, but never by the broader feed.
DROP POLICY IF EXISTS sera_video_media_read ON storage.objects;
CREATE POLICY sera_video_media_read ON storage.objects FOR SELECT TO authenticated
USING (
  bucket_id = 'sera-video-media'
  AND (storage.foldername(name))[1] = (SELECT auth.uid())::text
);

-- Do not grant authenticated clients INSERT, UPDATE or DELETE in this bucket.
-- Processing, signed approval, and deletion belong to privileged server processes.

-- Staging-only extension: explicit operator intake switch and fresh worker heartbeat.
-- No automatic activation. Existing source reservations can be processed by the worker.
create table if not exists private.sera_video_runtime (
 singleton boolean primary key default true check(singleton),
 intake_enabled boolean not null default false,
 heartbeat_at timestamptz
);
insert into private.sera_video_runtime(singleton) values(true) on conflict do nothing;
alter table private.sera_video_runtime enable row level security;
revoke all on private.sera_video_runtime from public,anon,authenticated;
create or replace function public.sera_video_intake_ready()
returns boolean language sql stable security definer set search_path='' as $$
 select coalesce((select intake_enabled and heartbeat_at > now()-interval '10 minutes'
 from private.sera_video_runtime where singleton),false)
$$;
revoke all on function public.sera_video_intake_ready() from public,anon;
grant execute on function public.sera_video_intake_ready() to authenticated,service_role;
create or replace function public.sera_video_worker_heartbeat()
returns void language sql security definer set search_path='' as $$
 update private.sera_video_runtime set heartbeat_at=now() where singleton
$$;
revoke all on function public.sera_video_worker_heartbeat() from public,anon,authenticated;
grant execute on function public.sera_video_worker_heartbeat() to service_role;
create or replace function public.sera_video_set_intake(p_enabled boolean)
returns void language plpgsql security definer set search_path='' as $$
begin
 if p_enabled and not exists(select 1 from private.sera_video_runtime where singleton and heartbeat_at > now()-interval '10 minutes') then
   raise exception 'Worker heartbeat missing or stale';
 end if;
 update private.sera_video_runtime set intake_enabled=p_enabled where singleton;
end;
$$;
revoke all on function public.sera_video_set_intake(boolean) from public,anon,authenticated;
grant execute on function public.sera_video_set_intake(boolean) to service_role;

drop policy if exists sera_videos_reserve on public.sera_videos;
create policy sera_videos_reserve on public.sera_videos for insert to authenticated
with check(author_id=(select auth.uid()) and status='reserved'
 and (select private.account_verified()) and (select public.sera_video_intake_ready())
 and storage_path=author_id::text||'/'||id::text||'.mp4');
drop policy if exists sera_video_media_insert on storage.objects;
create policy sera_video_media_insert on storage.objects for insert to authenticated
with check(bucket_id='sera-video-media' and (select private.account_verified())
 and (select public.sera_video_intake_ready())
 and exists(select 1 from public.sera_videos v where v.storage_path=name and v.author_id=(select auth.uid()) and v.status='reserved'));
drop policy if exists sera_videos_finish on public.sera_videos;
create policy sera_videos_finish on public.sera_videos for update to authenticated
using(author_id=(select auth.uid()) and status='reserved' and (select private.account_verified()))
with check(author_id=(select auth.uid()) and status='processing'
 and (select private.account_verified()) and (select public.sera_video_intake_ready())
 and exists(select 1 from storage.objects o where o.bucket_id='sera-video-media'
  and o.name=storage_path and o.metadata->>'size'=byte_size::text));

create table if not exists private.sera_video_review_audit(
 id bigint generated always as identity primary key,
 video_id uuid not null references public.sera_videos(id) on delete cascade,
 reviewer text not null check(char_length(reviewer) between 1 and 120),
 decision text not null check(decision in ('published','rejected')),
 reason text not null check(char_length(reason) between 1 and 500),
 rendition_path text not null,
 reviewed_at timestamptz not null default now()
);
alter table private.sera_video_review_audit enable row level security;
revoke all on private.sera_video_review_audit from public,anon,authenticated;
-- Service-only: an authenticated creator cannot invoke or bypass the review.
-- Review and audit are atomic; a concurrent reviewer cannot overwrite a decision.
create or replace function public.sera_video_review(p_id uuid,p_decision text,p_reviewer text,p_reason text)
returns void language plpgsql security definer set search_path='' as $$
declare v public.sera_videos%rowtype;
begin
 if p_decision not in ('published','rejected') or p_decision is null
  or coalesce(char_length(trim(p_reviewer)),0) not between 1 and 120
  or coalesce(char_length(trim(p_reason)),0) not between 1 and 500 then
  raise exception 'Invalid review details';
 end if;
 select * into v from public.sera_videos where id=p_id and status='pending_review' for update;
 if not found or v.processed_storage_path is null or v.processed_at is null or v.processed_byte_size is null then
  raise exception 'Video is not ready for review';
 end if;
 if not exists(select 1 from storage.objects o where o.bucket_id='sera-video-processed'
  and o.name=v.processed_storage_path and o.metadata->>'size'=v.processed_byte_size::text) then
  raise exception 'Verified processed rendition is missing';
 end if;
 update public.sera_videos set status=p_decision,
  published_at=case when p_decision='published' then now() else null end
 where id=p_id;
 insert into private.sera_video_review_audit(video_id,reviewer,decision,reason,rendition_path)
 values(p_id,trim(p_reviewer),p_decision,trim(p_reason),v.processed_storage_path);
end;
$$;
revoke all on function public.sera_video_review(uuid,text,text,text) from public,anon,authenticated;
grant execute on function public.sera_video_review(uuid,text,text,text) to service_role;
