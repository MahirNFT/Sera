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

-- Review is separate from processing; only trusted operators may write these fields.
ALTER TABLE public.sera_videos ADD COLUMN IF NOT EXISTS reviewed_at timestamptz,
  ADD COLUMN IF NOT EXISTS reviewed_by text,
  ADD COLUMN IF NOT EXISTS review_reason text;
ALTER TABLE public.sera_videos DROP CONSTRAINT IF EXISTS sera_videos_moderation_guard;
ALTER TABLE public.sera_videos ADD CONSTRAINT sera_videos_moderation_guard CHECK (
  status <> 'published' OR (reviewed_at IS NOT NULL AND nullif(btrim(reviewed_by),'') IS NOT NULL AND nullif(btrim(review_reason),'') IS NOT NULL)
);
GRANT SELECT, INSERT, UPDATE, DELETE ON public.sera_videos TO service_role;

-- Fail closed until a separate, reviewed activation migration opens verified uploads.
-- This blocks direct REST requests even when a client bypasses the web readiness flag.
DROP POLICY IF EXISTS sera_videos_upload_hold_insert ON public.sera_videos;
CREATE POLICY sera_videos_upload_hold_insert ON public.sera_videos AS RESTRICTIVE FOR INSERT TO authenticated WITH CHECK (false);
DROP POLICY IF EXISTS sera_videos_upload_hold_update ON public.sera_videos;
CREATE POLICY sera_videos_upload_hold_update ON public.sera_videos AS RESTRICTIVE FOR UPDATE TO authenticated USING (false) WITH CHECK (false);
DROP POLICY IF EXISTS sera_video_source_upload_hold ON storage.objects;
CREATE POLICY sera_video_source_upload_hold ON storage.objects AS RESTRICTIVE FOR INSERT TO authenticated WITH CHECK (bucket_id <> 'sera-video-media');
