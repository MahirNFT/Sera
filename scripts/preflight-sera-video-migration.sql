-- Read-only, run before applying the reviewed 20261120213000 migration.
-- Existing published rows lack the new processed/review fields: do not apply if
-- published_rows is nonzero without a separately reviewed migration plan.
select jsonb_build_object(
 'video_rows',(select count(*) from public.sera_videos),
 'published_rows',(select count(*) from public.sera_videos where status='published'),
 'required_helpers',jsonb_build_object(
  'verified',to_regprocedure('private.account_verified()') is not null,
  'social_visibility',to_regprocedure('private.sera_social_visible(uuid,uuid)') is not null,
  'post_visibility',to_regprocedure('private.can_read_post(uuid)') is not null),
 'media_queue_exists',to_regclass('public.sera_comment_media_queue') is not null,
 'buckets',(select coalesce(jsonb_agg(jsonb_build_object('id',id,'public',public,'limit',file_size_limit)),'[]'::jsonb) from storage.buckets where id in ('sera-video-media','sera-video-processed','sera-comment-media-private'))
) as preflight;
