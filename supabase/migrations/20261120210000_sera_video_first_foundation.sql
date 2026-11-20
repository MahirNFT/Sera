-- Sera Video: additive, review-gated pilot. No automatic video publishing.
create table if not exists public.sera_videos (
  id uuid primary key default gen_random_uuid(),
  author_id uuid not null references auth.users(id) on delete cascade,
  storage_path text not null unique,
  mime_type text not null default 'video/mp4' check (mime_type='video/mp4'),
  byte_size bigint not null check (byte_size between 1 and 40000000),
  duration_seconds integer check (duration_seconds between 1 and 120),
  caption text not null default '' check (char_length(caption)<=2200),
  status text not null default 'reserved' check (status in ('reserved','pending_review','published','rejected')),
  created_at timestamptz not null default now(),
  published_at timestamptz,
  check (storage_path ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.mp4$'),
  check (split_part(storage_path,'/',1)=author_id::text),
  check (status <> 'published' or published_at is not null)
);
create index if not exists sera_videos_feed on public.sera_videos (published_at desc,id desc) where status='published';
create index if not exists sera_videos_author on public.sera_videos (author_id,created_at desc);
alter table public.sera_videos enable row level security;
revoke all on public.sera_videos from public,anon,authenticated;
grant select on public.sera_videos to authenticated;
grant insert (id,author_id,storage_path,mime_type,byte_size) on public.sera_videos to authenticated;
grant update (status,caption,duration_seconds) on public.sera_videos to authenticated;
grant delete on public.sera_videos to authenticated;
drop policy if exists sera_videos_read on public.sera_videos;
create policy sera_videos_read on public.sera_videos for select to authenticated
  using (status='published' or author_id=(select auth.uid()));
drop policy if exists sera_videos_reserve on public.sera_videos;
create policy sera_videos_reserve on public.sera_videos for insert to authenticated
  with check (author_id=(select auth.uid()) and status='reserved' and (select private.account_verified()));
drop policy if exists sera_videos_finish on public.sera_videos;
create policy sera_videos_finish on public.sera_videos for update to authenticated
  using (author_id=(select auth.uid()) and status='reserved' and (select private.account_verified()))
  with check (author_id=(select auth.uid()) and status='pending_review' and (select private.account_verified()));
drop policy if exists sera_videos_cancel on public.sera_videos;
create policy sera_videos_cancel on public.sera_videos for delete to authenticated
  using (author_id=(select auth.uid()) and status='reserved');
insert into storage.buckets (id,name,public,file_size_limit,allowed_mime_types)
values ('sera-video-media','sera-video-media',false,40000000,array['video/mp4'])
on conflict (id) do update set public=false,file_size_limit=40000000,allowed_mime_types=array['video/mp4'];
drop policy if exists sera_video_media_insert on storage.objects;
create policy sera_video_media_insert on storage.objects for insert to authenticated
with check (
  bucket_id='sera-video-media'
  and (select private.account_verified())
  and exists (
    select 1 from public.sera_videos v
    where v.storage_path=name and v.author_id=(select auth.uid()) and v.status='reserved'
  )
);
drop policy if exists sera_video_media_read on storage.objects;
create policy sera_video_media_read on storage.objects for select to authenticated
using (
  bucket_id='sera-video-media'
  and (
    (storage.foldername(name))[1]=(select auth.uid())::text
    or exists(select 1 from public.sera_videos v where v.storage_path=name and v.status='published')
  )
);
-- No client UPDATE, DELETE or storage overwrite policies: a reviewed file is immutable.
