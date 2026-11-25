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


-- Video interaction foundation. No direct access to viewer-level records.
create table if not exists private.sera_video_signals(
 video_id uuid not null references public.sera_videos(id) on delete cascade,
 viewer_id uuid not null references auth.users(id) on delete cascade,
 liked boolean not null default false,
 reaction text check(reaction in ('love','clap','like','fire','wow','support')),
 max_position_seconds integer not null default 0 check(max_position_seconds between 0 and 120),
 primary key(video_id,viewer_id)
);
alter table private.sera_video_signals add column if not exists reaction text check(reaction in ('love','clap','like','fire','wow','support'));
update private.sera_video_signals set reaction='love' where liked and reaction is null;
alter table private.sera_video_signals enable row level security;
revoke all on private.sera_video_signals from public,anon,authenticated;

-- Authenticated members may only modify their own signal on a published clip.
-- Watch position is client-reported, not independently verified watch time.
create or replace function public.sera_video_signal(p_video uuid,p_like boolean default null,p_position integer default null)
returns void language plpgsql security definer set search_path='' as $$
declare viewer uuid := auth.uid();
declare duration integer;
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501'; end if;
 select duration_seconds into duration from public.sera_videos where id=p_video and status='published';
 if not found then raise exception 'Video unavailable' using errcode='42501'; end if;
 if p_like is null and p_position is null then return; end if;
 if p_position is not null and (duration is null or p_position < 3 or p_position > duration) then
   raise exception 'Invalid playback position' using errcode='22023';
 end if;
 insert into private.sera_video_signals(video_id,viewer_id,liked,reaction,max_position_seconds)
 values(p_video,viewer,coalesce(p_like,false),case when p_like then 'love' else null end,coalesce(p_position,0))
 on conflict(video_id,viewer_id) do update
 set liked=coalesce(p_like,private.sera_video_signals.liked),
 reaction=case when p_like is null then private.sera_video_signals.reaction when p_like then 'love' else null end,
 max_position_seconds=greatest(coalesce(p_position,0),private.sera_video_signals.max_position_seconds);
end;
$$;
revoke all on function public.sera_video_signal(uuid,boolean,integer) from public,anon;
grant execute on function public.sera_video_signal(uuid,boolean,integer) to authenticated;

-- Public-to-members aggregate reactions; creator-only progress aggregate.
-- Never return viewer identifiers or individual playback histories.
create or replace function public.sera_video_metrics(p_video uuid)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid := auth.uid();
declare author uuid;
declare duration integer;
declare result jsonb;
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501'; end if;
 select author_id,duration_seconds into author,duration from public.sera_videos where id=p_video and status='published';
 if not found then raise exception 'Video unavailable' using errcode='42501'; end if;
 select jsonb_build_object('likes',count(*) filter(where liked),
  'liked_by_me',coalesce(bool_or(liked) filter(where viewer_id=viewer),false),
  'my_reaction',max(reaction) filter(where viewer_id=viewer),
  'reaction_counts',jsonb_build_object('love',count(*) filter(where reaction='love'),'clap',count(*) filter(where reaction='clap'),'like',count(*) filter(where reaction='like'),'fire',count(*) filter(where reaction='fire'),'wow',count(*) filter(where reaction='wow'),'support',count(*) filter(where reaction='support')))
 into result from private.sera_video_signals where video_id=p_video;
 if author=viewer then
  select result || jsonb_build_object(
   'reported_viewers',count(*) filter(where max_position_seconds>=3),
   'reached_90_percent',count(*) filter(where duration>0 and max_position_seconds>=3 and max_position_seconds*10>=duration*9))
  into result from private.sera_video_signals where video_id=p_video;
 end if;
 return result;
end;
$$;
revoke all on function public.sera_video_metrics(uuid) from public,anon;
grant execute on function public.sera_video_metrics(uuid) to authenticated;

-- One reaction per member per published video; null explicitly removes it.
-- Explicit desired-state writes are idempotent, unlike server-side toggle requests.
create or replace function public.sera_video_react(p_video uuid,p_reaction text)
returns jsonb language plpgsql security definer set search_path='' as $$
declare viewer uuid := auth.uid();
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501'; end if;
 if p_reaction is not null and p_reaction not in ('love','clap','like','fire','wow','support') then
  raise exception 'Invalid reaction' using errcode='22023';
 end if;
 if not exists(select 1 from public.sera_videos where id=p_video and status='published') then
  raise exception 'Video unavailable' using errcode='42501';
 end if;
 insert into private.sera_video_signals(video_id,viewer_id,liked,reaction)
 values(p_video,viewer,p_reaction is not null,p_reaction)
 on conflict(video_id,viewer_id) do update set liked=excluded.liked,reaction=excluded.reaction;
 return public.sera_video_metrics(p_video);
end;
$$;
revoke all on function public.sera_video_react(uuid,text) from public,anon;
grant execute on function public.sera_video_react(uuid,text) to authenticated;


-- Bounded, authenticated discussion. Direct access to raw comments/reports is denied.
create table if not exists private.sera_video_comments(
 id uuid primary key default gen_random_uuid(),
 video_id uuid not null references public.sera_videos(id) on delete cascade,
 author_id uuid not null references auth.users(id) on delete cascade,
 parent_id uuid references private.sera_video_comments(id) on delete cascade,
 body text not null check(char_length(btrim(body)) between 1 and 1000),
 created_at timestamptz not null default now(),
 hidden boolean not null default false
);
create index if not exists sera_video_comments_page on private.sera_video_comments(video_id,created_at desc,id desc);
create index if not exists sera_video_comments_author on private.sera_video_comments(author_id,created_at desc);
alter table private.sera_video_comments enable row level security;
revoke all on private.sera_video_comments from public,anon,authenticated;
create table if not exists private.sera_video_comment_reports(
 comment_id uuid not null references private.sera_video_comments(id) on delete cascade,
 reporter_id uuid not null references auth.users(id) on delete cascade,
 created_at timestamptz not null default now(),
 primary key(comment_id,reporter_id)
);
alter table private.sera_video_comment_reports enable row level security;
revoke all on private.sera_video_comment_reports from public,anon,authenticated;

create or replace function public.sera_video_comments(p_video uuid,p_offset integer default 0)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid:=auth.uid();
begin
 if viewer is null or not exists(select 1 from public.sera_videos where id=p_video and status='published') then
  raise exception 'Video unavailable' using errcode='42501';
 end if;
 if p_offset is null or p_offset not between 0 and 1000 then raise exception 'Invalid page' using errcode='22023';end if;
 return coalesce((select jsonb_agg(to_jsonb(c) order by c.created_at desc,c.id desc) from(
  select id,parent_id,body,created_at,author_id=viewer as mine
  from private.sera_video_comments c0 where c0.video_id=p_video and not c0.hidden
  and (c0.parent_id is null or exists(select 1 from private.sera_video_comments root where root.id=c0.parent_id and not root.hidden))
  order by created_at desc,id desc limit 20 offset p_offset
 ) c),'[]'::jsonb);
end;
$$;
revoke all on function public.sera_video_comments(uuid,integer) from public,anon;
grant execute on function public.sera_video_comments(uuid,integer) to authenticated;

create or replace function public.sera_video_comment_add(p_video uuid,p_body text,p_parent uuid default null)
returns uuid language plpgsql security definer set search_path='' as $$
declare viewer uuid:=auth.uid(); declare result uuid;
begin
 if viewer is null or not private.account_verified() or not exists(select 1 from public.sera_videos where id=p_video and status='published') then
  raise exception 'Video unavailable' using errcode='42501';
 end if;
 if p_body is null or char_length(btrim(p_body)) not between 1 and 1000 then raise exception 'Invalid comment' using errcode='22023';end if;
 if p_parent is not null and not exists(select 1 from private.sera_video_comments where id=p_parent and video_id=p_video and parent_id is null and not hidden) then
  raise exception 'Invalid reply target' using errcode='22023';
 end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(viewer::text,189));
 if (select count(*) from private.sera_video_comments where author_id=viewer and created_at>now()-interval '1 minute')>=5 then
  raise exception 'Comment rate limit' using errcode='22023';
 end if;
 insert into private.sera_video_comments(video_id,author_id,parent_id,body) values(p_video,viewer,p_parent,btrim(p_body)) returning id into result;
 return result;
end;
$$;
revoke all on function public.sera_video_comment_add(uuid,text,uuid) from public,anon;
grant execute on function public.sera_video_comment_add(uuid,text,uuid) to authenticated;

create or replace function public.sera_video_comment_remove(p_comment uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 update private.sera_video_comments set hidden=true where id=p_comment and author_id=auth.uid() and not hidden;
 if not found then raise exception 'Comment unavailable' using errcode='42501';end if;
end;
$$;
revoke all on function public.sera_video_comment_remove(uuid) from public,anon;
grant execute on function public.sera_video_comment_remove(uuid) to authenticated;

create or replace function public.sera_video_comment_report(p_comment uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null or not exists(select 1 from private.sera_video_comments c join public.sera_videos v on v.id=c.video_id where c.id=p_comment and not c.hidden and v.status='published') then
  raise exception 'Comment unavailable' using errcode='42501';
 end if;
 insert into private.sera_video_comment_reports(comment_id,reporter_id) values(p_comment,auth.uid()) on conflict do nothing;
end;
$$;
revoke all on function public.sera_video_comment_report(uuid) from public,anon;
grant execute on function public.sera_video_comment_report(uuid) to authenticated;

-- Small, deterministic recommendation window; no paid ML or external tracking.
create or replace function public.sera_video_recommendations()
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid:=auth.uid();
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501';end if;
 return coalesce((with candidates as (
  select id,author_id,caption,processed_storage_path,duration_seconds,status,published_at
  from public.sera_videos where status='published' and processed_storage_path is not null
  order by published_at desc,id desc limit 100
 ), preferences as (
  select v.author_id,count(*) as affinity from private.sera_video_signals s
  join public.sera_videos v on v.id=s.video_id where s.viewer_id=viewer and s.liked and v.status='published'
  group by v.author_id
 ), ranked as (
  select c.id,c.caption,c.processed_storage_path,c.duration_seconds,c.status,c.published_at,
  least(coalesce(p.affinity,0),3) as affinity
  from candidates c left join preferences p on p.author_id=c.author_id
  where not exists(select 1 from private.sera_video_signals s where s.video_id=c.id and s.viewer_id=viewer and s.max_position_seconds>=3)
  order by affinity desc,c.published_at desc,c.id desc limit 20
 ) select jsonb_agg(to_jsonb(r) order by r.affinity desc,r.published_at desc,r.id desc) from ranked r),'[]'::jsonb);
end;
$$;
revoke all on function public.sera_video_recommendations() from public,anon;
grant execute on function public.sera_video_recommendations() to authenticated;


-- Optional second rendition: only the exact output of the same processing attempt
-- may be delivered. A separate private bucket is not needed.
alter table public.sera_videos add column if not exists economy_storage_path text,
 add column if not exists economy_byte_size bigint;
alter table public.sera_videos drop constraint if exists sera_video_economy_guard;
alter table public.sera_videos add constraint sera_video_economy_guard check(
 (economy_storage_path is null and economy_byte_size is null) or
 (economy_storage_path is not null and economy_byte_size is not null
  and processed_storage_path is not null and processed_byte_size is not null
  and processed_storage_path ~ '/attempt-[1-3]\.mp4$'
  and economy_storage_path=regexp_replace(processed_storage_path,'\.mp4$','-economy.mp4')
  and economy_byte_size between 1 and 40000000 and economy_byte_size<processed_byte_size)
);
drop policy if exists sera_video_processed_read on storage.objects;
create policy sera_video_processed_read on storage.objects for select to authenticated
using(bucket_id='sera-video-processed' and exists(
 select 1 from public.sera_videos v where
 (v.processed_storage_path=name or v.economy_storage_path=name)
 and (v.status='published' or v.author_id=(select auth.uid()))
));

-- Private, account-owned playlists. No direct client access to the tables.
create table if not exists private.sera_video_playlists(
 id uuid primary key default gen_random_uuid(),
 owner_id uuid not null references auth.users(id) on delete cascade,
 name text not null check(char_length(btrim(name)) between 1 and 80),
 created_at timestamptz not null default now(),
 unique(owner_id,name)
);
create table if not exists private.sera_video_playlist_items(
 playlist_id uuid not null references private.sera_video_playlists(id) on delete cascade,
 video_id uuid not null references public.sera_videos(id) on delete cascade,
 added_at timestamptz not null default now(),
 primary key(playlist_id,video_id)
);
alter table private.sera_video_playlists enable row level security;
alter table private.sera_video_playlist_items enable row level security;
revoke all on private.sera_video_playlists,private.sera_video_playlist_items from public,anon,authenticated;

create or replace function public.sera_video_playlist_list()
returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 return coalesce((select jsonb_agg(to_jsonb(p) order by p.created_at desc,p.id) from(
  select id,name,created_at,(select count(*) from private.sera_video_playlist_items i
   join public.sera_videos v on v.id=i.video_id and v.status='published' where i.playlist_id=x.id) as item_count
  from private.sera_video_playlists x where owner_id=auth.uid()
 ) p),'[]'::jsonb);
end;$$;
create or replace function public.sera_video_playlist_create(p_name text)
returns uuid language plpgsql security definer set search_path='' as $$
declare viewer uuid:=auth.uid();declare result uuid;
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501';end if;
 if p_name is null or char_length(btrim(p_name)) not between 1 and 80 then raise exception 'Invalid playlist name' using errcode='22023';end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(viewer::text,190));
 if (select count(*) from private.sera_video_playlists where owner_id=viewer)>=20 then raise exception 'Playlist limit' using errcode='22023';end if;
 insert into private.sera_video_playlists(owner_id,name) values(viewer,btrim(p_name)) returning id into result;
 return result;
end;$$;
create or replace function public.sera_video_playlist_set(p_playlist uuid,p_video uuid,p_add boolean)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null or not exists(select 1 from private.sera_video_playlists where id=p_playlist and owner_id=auth.uid() for update) then
  raise exception 'Playlist unavailable' using errcode='42501';end if;
 if p_add is null then raise exception 'Invalid action' using errcode='22023';end if;
 if p_add then
  if not exists(select 1 from public.sera_videos where id=p_video and status='published') then raise exception 'Video unavailable' using errcode='42501';end if;
  if exists(select 1 from private.sera_video_playlist_items where playlist_id=p_playlist and video_id=p_video) then return;end if;
  if (select count(*) from private.sera_video_playlist_items where playlist_id=p_playlist)>=100 then raise exception 'Playlist item limit' using errcode='22023';end if;
  insert into private.sera_video_playlist_items(playlist_id,video_id) values(p_playlist,p_video) on conflict do nothing;
 else delete from private.sera_video_playlist_items where playlist_id=p_playlist and video_id=p_video;
 end if;
end;$$;
create or replace function public.sera_video_playlist_items(p_playlist uuid)
returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
 if auth.uid() is null or not exists(select 1 from private.sera_video_playlists where id=p_playlist and owner_id=auth.uid()) then
  raise exception 'Playlist unavailable' using errcode='42501';end if;
 return coalesce((select jsonb_agg(to_jsonb(v) order by v.added_at,v.id) from(
  select x.id,x.caption,x.processed_storage_path,x.economy_storage_path,x.duration_seconds,x.status,i.added_at
  from private.sera_video_playlist_items i join public.sera_videos x on x.id=i.video_id
  where i.playlist_id=p_playlist and x.status='published' and x.processed_storage_path is not null
 )v),'[]'::jsonb);
end;$$;
create or replace function public.sera_video_playlist_delete(p_playlist uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 delete from private.sera_video_playlists where id=p_playlist and owner_id=auth.uid();
 if not found then raise exception 'Playlist unavailable' using errcode='42501';end if;
end;$$;
revoke all on function public.sera_video_playlist_list(),public.sera_video_playlist_create(text),public.sera_video_playlist_set(uuid,uuid,boolean),public.sera_video_playlist_items(uuid),public.sera_video_playlist_delete(uuid) from public,anon;
grant execute on function public.sera_video_playlist_list(),public.sera_video_playlist_create(text),public.sera_video_playlist_set(uuid,uuid,boolean),public.sera_video_playlist_items(uuid),public.sera_video_playlist_delete(uuid) to authenticated;


-- Learning metadata is reviewed with the video. Existing clients cannot write
-- these columns directly. Published lessons cannot be relabeled by their author.
alter table public.sera_videos add column if not exists chapters jsonb not null default '[]'::jsonb,
 add column if not exists learning_topic text,
 add column if not exists learning_level text,
 add column if not exists metadata_revision bigint not null default 0;
alter table public.sera_videos drop constraint if exists sera_video_learning_fields;
alter table public.sera_videos add constraint sera_video_learning_fields check (
 (learning_topic is null and learning_level is null) or
 (learning_topic is not null and char_length(btrim(learning_topic)) between 1 and 80
 and learning_level is not null and learning_level in ('beginner','intermediate','advanced'))
);
create index if not exists sera_video_learning_feed on public.sera_videos(published_at desc,id desc) where status='published' and learning_topic is not null;
create or replace function public.sera_video_metadata_set(p_video uuid,p_chapters jsonb,p_topic text,p_level text)
returns bigint language plpgsql security definer set search_path='' as $$
declare viewer uuid:=auth.uid();declare duration integer;declare item jsonb;
declare previous integer:=-1;declare stamp integer;declare rev bigint;
begin
 if viewer is null or not private.account_verified() then raise exception 'Authentication required' using errcode='42501';end if;
 select duration_seconds into duration from public.sera_videos
 where id=p_video and author_id=viewer and status='pending_review' for update;
 if not found or duration is null then raise exception 'Video unavailable for metadata editing' using errcode='42501';end if;
 if p_chapters is null or jsonb_typeof(p_chapters)<>'array' then raise exception 'Invalid chapters' using errcode='22023';end if;
 if jsonb_array_length(p_chapters)>12 then raise exception 'Too many chapters' using errcode='22023';end if;
 for item in select value from jsonb_array_elements(p_chapters) loop
  if jsonb_typeof(item)<>'object' or jsonb_typeof(item->'start') is distinct from 'number'
   or jsonb_typeof(item->'title') is distinct from 'string' or (item->>'start') !~ '^[0-9]{1,3}$'
   or char_length(btrim(item->>'title')) not between 1 and 80
   or (item-'start'-'title')<>'{}'::jsonb then raise exception 'Invalid chapter' using errcode='22023';end if;
  stamp:=(item->>'start')::integer;
  if stamp<=previous or stamp>=duration or (previous=-1 and stamp<>0) then raise exception 'Chapters must start at zero and increase within duration' using errcode='22023';end if;
  previous:=stamp;
 end loop;
 if (p_topic is null)<>(p_level is null) or
 (p_topic is not null and (char_length(btrim(p_topic)) not between 1 and 80 or p_level not in ('beginner','intermediate','advanced'))) then
  raise exception 'Invalid learning metadata' using errcode='22023';end if;
 update public.sera_videos set chapters=p_chapters,learning_topic=btrim(p_topic),learning_level=p_level,metadata_revision=metadata_revision+1
 where id=p_video and author_id=viewer and status='pending_review' returning metadata_revision into rev;
 return rev;
end;$$;
revoke all on function public.sera_video_metadata_set(uuid,jsonb,text,text) from public,anon;
grant execute on function public.sera_video_metadata_set(uuid,jsonb,text,text) to authenticated;

-- Learning feed returns only published lessons and the caller's reported progress.
create or replace function public.sera_learning_feed(p_offset integer default 0)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid:=auth.uid();
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501';end if;
 if p_offset is null or p_offset not between 0 and 1000 then raise exception 'Invalid page' using errcode='22023';end if;
 return coalesce((select jsonb_agg(to_jsonb(v) order by v.published_at desc,v.id desc) from(
  select x.id,x.caption,x.processed_storage_path,x.economy_storage_path,x.duration_seconds,x.status,x.published_at,
   x.chapters,x.learning_topic,x.learning_level,coalesce(s.max_position_seconds,0) as reported_progress
  from public.sera_videos x left join private.sera_video_signals s on s.video_id=x.id and s.viewer_id=viewer
  where x.status='published' and x.learning_topic is not null and x.processed_storage_path is not null
  order by x.published_at desc,x.id desc limit 20 offset p_offset
 )v),'[]'::jsonb);
end;$$;
revoke all on function public.sera_learning_feed(integer) from public,anon;
grant execute on function public.sera_learning_feed(integer) to authenticated;


-- Video CV is an optional professional designation on a reviewed member-visible
-- video. It is not an identity verification or a private application attachment.
alter table public.sera_videos add column if not exists video_cv_title text;
alter table public.sera_videos drop constraint if exists sera_video_cv_title_guard;
alter table public.sera_videos add constraint sera_video_cv_title_guard check(video_cv_title is null or char_length(btrim(video_cv_title)) between 1 and 100);
create index if not exists sera_video_cv_feed on public.sera_videos(published_at desc,id desc) where status='published' and video_cv_title is not null;
create or replace function public.sera_video_cv_set(p_video uuid,p_title text)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null or not private.account_verified() then raise exception 'Authentication required' using errcode='42501';end if;
 if p_title is not null and char_length(btrim(p_title)) not between 1 and 100 then raise exception 'Invalid professional title' using errcode='22023';end if;
 update public.sera_videos set video_cv_title=btrim(p_title),metadata_revision=metadata_revision+1
 where id=p_video and author_id=auth.uid() and (status='pending_review' or (status='published' and p_title is null));
 if not found then raise exception 'Video CV unavailable for editing' using errcode='42501';end if;
end;$$;
revoke all on function public.sera_video_cv_set(uuid,text) from public,anon;
grant execute on function public.sera_video_cv_set(uuid,text) to authenticated;

-- Media comments are quarantined, not published by the upload route.
-- Separate review and visibility integration is required before activation.
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values('sera-comment-media-private','sera-comment-media-private',false,2000000,array['image/webp','image/gif'])
on conflict(id) do update set public=false,file_size_limit=2000000,allowed_mime_types=array['image/webp','image/gif'];
drop policy if exists sera_comment_media_hold on storage.objects;
create policy sera_comment_media_hold on storage.objects as restrictive for all to authenticated
using(bucket_id<>'sera-comment-media-private') with check(bucket_id<>'sera-comment-media-private');
drop policy if exists sera_comment_media_anon_hold on storage.objects;
create policy sera_comment_media_anon_hold on storage.objects as restrictive for all to anon
using(bucket_id<>'sera-comment-media-private') with check(bucket_id<>'sera-comment-media-private');
create table if not exists public.sera_comment_media_queue(
 id uuid primary key default gen_random_uuid(),
 owner_id uuid not null references auth.users(id) on delete cascade,
 post_id uuid references public.posts(id) on delete cascade,
 video_id uuid references public.sera_videos(id) on delete cascade,
 parent_id uuid,
 body text not null default '' check(char_length(body)<=1000),
 kind text not null check(kind in ('image','sticker','gif')),
 path text not null unique,
 mime_type text not null check(mime_type in ('image/webp','image/gif')),
 bytes integer not null check(bytes between 1 and 2000000),
 status text not null default 'reserved' check(status in ('reserved','pending_review','rejected')),
 created_at timestamptz not null default now(),
 check((post_id is null)<>(video_id is null)),
 check((kind='gif' and mime_type='image/gif') or (kind in ('image','sticker') and mime_type='image/webp')),
 check(path=owner_id::text||'/'||id::text||case when mime_type='image/gif' then '.gif' else '.webp' end)
);
alter table public.sera_comment_media_queue enable row level security;
revoke all on public.sera_comment_media_queue from public,anon,authenticated;
grant select,insert,update,delete on public.sera_comment_media_queue to service_role;

-- Used only with a member token, for video replies whose parent is private.
create or replace function public.sera_video_media_comment_target(p_video uuid,p_parent uuid default null)
returns boolean language plpgsql stable security definer set search_path='' as $$
begin
 return auth.uid() is not null and private.account_verified()
 and exists(select 1 from public.sera_videos where id=p_video and status='published')
 and (p_parent is null or exists(select 1 from private.sera_video_comments c
 where c.id=p_parent and c.video_id=p_video and c.parent_id is null and not c.hidden));
end;$$;
revoke all on function public.sera_video_media_comment_target(uuid,uuid) from public,anon;
grant execute on function public.sera_video_media_comment_target(uuid,uuid) to authenticated;

-- Service-only reservation serializes per-owner quota enforcement.
create or replace function public.sera_comment_media_reserve(p_id uuid,p_owner uuid,p_post uuid,p_video uuid,p_parent uuid,p_body text,p_kind text,p_path text,p_mime text,p_bytes integer)
returns void language plpgsql security invoker set search_path='' as $$
begin
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_owner::text,192));
 if (select count(*) from public.sera_comment_media_queue where owner_id=p_owner and created_at>now()-interval '1 day')>=10 then
  raise exception 'Daily media comment limit' using errcode='22023';end if;
 insert into public.sera_comment_media_queue(id,owner_id,post_id,video_id,parent_id,body,kind,path,mime_type,bytes)
 values(p_id,p_owner,p_post,p_video,p_parent,p_body,p_kind,p_path,p_mime,p_bytes);
end;$$;
revoke all on function public.sera_comment_media_reserve(uuid,uuid,uuid,uuid,uuid,text,text,text,text,integer) from public,anon,authenticated;
grant execute on function public.sera_comment_media_reserve(uuid,uuid,uuid,uuid,uuid,text,text,text,text,integer) to service_role;


-- Approval is an internal review outcome, not a published comment. No member
-- can read this queue or its bucket until separate visibility delivery is ready.
alter table public.sera_comment_media_queue add column if not exists content_sha256 text,
 add column if not exists reviewed_at timestamptz,
 add column if not exists reviewed_by text,
 add column if not exists review_reason text;
alter table public.sera_comment_media_queue drop constraint if exists sera_comment_media_queue_status_check;
alter table public.sera_comment_media_queue add constraint sera_comment_media_queue_status_check
 check(status in ('reserved','pending_review','approved','rejected'));
alter table public.sera_comment_media_queue drop constraint if exists sera_comment_media_review_guard;
alter table public.sera_comment_media_queue add constraint sera_comment_media_review_guard check(
 (status='reserved' or (content_sha256 is not null and content_sha256 ~ '^[0-9a-f]{64}$'))
 and (status not in ('approved','rejected') or (reviewed_at is not null
 and nullif(btrim(reviewed_by),'') is not null and nullif(btrim(review_reason),'') is not null))
);
create index if not exists sera_comment_media_queue_owner_recent on public.sera_comment_media_queue(owner_id,created_at desc);
create index if not exists sera_comment_media_pending on public.sera_comment_media_queue(created_at,id) where status='pending_review';


-- Approved attachment delivery must obey the current target audience and blocks.
-- Never expose a public object URL or grant direct client storage access.
alter table public.sera_comment_media_queue add column if not exists removed_at timestamptz,
 add column if not exists purged_at timestamptz;
create index if not exists sera_comment_media_post_visible on public.sera_comment_media_queue(post_id,created_at desc,id desc) where status='approved' and removed_at is null and purged_at is null;
create index if not exists sera_comment_media_video_visible on public.sera_comment_media_queue(video_id,created_at desc,id desc) where status='approved' and removed_at is null and purged_at is null;

create or replace function private.sera_comment_media_visible(q public.sera_comment_media_queue)
returns boolean language sql stable security definer set search_path='' as $$
select auth.uid() is not null and q.status='approved' and q.removed_at is null and q.purged_at is null
 and private.sera_social_visible(auth.uid(),q.owner_id)
 and (
 (q.post_id is not null and private.can_read_post(q.post_id)
 and exists(select 1 from public.posts p where p.id=q.post_id and p.status='published')
 and (q.parent_id is null or exists(select 1 from public.post_comments c
 where c.id=q.parent_id and c.post_id=q.post_id and c.parent_id is null and private.sera_social_visible(auth.uid(),c.author_id))))
 or
 (q.video_id is not null and exists(select 1 from public.sera_videos v where v.id=q.video_id and v.status='published' and private.sera_social_visible(auth.uid(),v.author_id))
 and (q.parent_id is null or exists(select 1 from private.sera_video_comments c
 where c.id=q.parent_id and c.video_id=q.video_id and c.parent_id is null and not c.hidden and private.sera_social_visible(auth.uid(),c.author_id))))
 );
$$;
revoke all on function private.sera_comment_media_visible(public.sera_comment_media_queue) from public,anon,authenticated;

create or replace function public.sera_comment_media_list(p_post uuid default null,p_video uuid default null,p_offset integer default 0)
returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 if (p_post is null)=(p_video is null) or p_offset is null or p_offset not between 0 and 1000 then raise exception 'Invalid target or page' using errcode='22023';end if;
 return coalesce((select jsonb_agg(to_jsonb(m) order by m.created_at desc,m.id desc) from(
  select q.id,q.owner_id,q.parent_id,q.body,q.kind,q.created_at,q.owner_id=auth.uid() as mine
  from public.sera_comment_media_queue q
  where ((p_post is not null and q.post_id=p_post) or (p_video is not null and q.video_id=p_video))
   and private.sera_comment_media_visible(q)
  order by q.created_at desc,q.id desc limit 10 offset p_offset
 )m),'[]'::jsonb);
end;$$;
create or replace function public.sera_comment_media_access(p_id uuid)
returns jsonb language sql stable security definer set search_path='' as $$
select jsonb_build_object('path',q.path,'mime',q.mime_type,'bytes',q.bytes,'sha256',q.content_sha256)
from public.sera_comment_media_queue q where q.id=p_id and private.sera_comment_media_visible(q);
$$;
create or replace function public.sera_comment_media_remove(p_id uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 update public.sera_comment_media_queue set removed_at=now() where id=p_id and owner_id=auth.uid() and status='approved' and removed_at is null;
 if not found then raise exception 'Attachment unavailable' using errcode='42501';end if;
end;$$;
create table if not exists private.sera_comment_media_reports(
 media_id uuid not null references public.sera_comment_media_queue(id) on delete cascade,
 reporter_id uuid not null references auth.users(id) on delete cascade,
 created_at timestamptz not null default now(),primary key(media_id,reporter_id)
);
alter table private.sera_comment_media_reports enable row level security;
revoke all on private.sera_comment_media_reports from public,anon,authenticated;
create or replace function public.sera_comment_media_report(p_id uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null or not exists(select 1 from public.sera_comment_media_queue q where q.id=p_id and private.sera_comment_media_visible(q))
 then raise exception 'Attachment unavailable' using errcode='42501';end if;
 insert into private.sera_comment_media_reports(media_id,reporter_id) values(p_id,auth.uid()) on conflict do nothing;
end;$$;
revoke all on function public.sera_comment_media_list(uuid,uuid,integer),public.sera_comment_media_access(uuid),public.sera_comment_media_remove(uuid),public.sera_comment_media_report(uuid) from public,anon;
grant execute on function public.sera_comment_media_list(uuid,uuid,integer),public.sera_comment_media_access(uuid),public.sera_comment_media_remove(uuid),public.sera_comment_media_report(uuid) to authenticated;


-- Bounded inline attachment collections: roots and replies are never mixed.
create or replace function public.sera_comment_media_thread(p_post uuid,p_video uuid,p_parent uuid,p_offset integer default 0)
returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 if (p_post is null)=(p_video is null) or p_offset is null or p_offset not between 0 and 1000 then raise exception 'Invalid target or page' using errcode='22023';end if;
 return coalesce((select jsonb_agg(to_jsonb(m) order by m.created_at desc,m.id desc) from(
 select q.id,q.owner_id,q.parent_id,q.body,q.kind,q.created_at,q.owner_id=auth.uid() as mine
 from public.sera_comment_media_queue q
 where ((p_post is not null and q.post_id=p_post) or (p_video is not null and q.video_id=p_video))
 and q.parent_id is not distinct from p_parent and private.sera_comment_media_visible(q)
 order by q.created_at desc,q.id desc limit 10 offset p_offset
 )m),'[]'::jsonb);
end;$$;
revoke all on function public.sera_comment_media_thread(uuid,uuid,uuid,integer) from public,anon;
grant execute on function public.sera_comment_media_thread(uuid,uuid,uuid,integer) to authenticated;

-- Moderator reports can be read by the trusted server only; no reporter identity is exposed.
create or replace function public.sera_comment_media_report_queue()
returns table(id uuid,report_count bigint,first_report timestamptz)
language sql stable security definer set search_path='' as $$
select q.id,count(r.media_id),min(r.created_at)
from private.sera_comment_media_reports r join public.sera_comment_media_queue q on q.id=r.media_id
where q.status='approved' and q.removed_at is null and q.purged_at is null
group by q.id order by min(r.created_at),q.id limit 50;
$$;
revoke all on function public.sera_comment_media_report_queue() from public,anon,authenticated;
grant execute on function public.sera_comment_media_report_queue() to service_role;


-- One ordered page for each discussion root/reply level, independent of content kind.
-- Reuses existing audience and block checks, and never exposes quarantine metadata.
create or replace function public.sera_comment_thread_page(p_post uuid,p_video uuid,p_parent uuid,p_offset integer default 0,p_limit integer default 20)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid:=auth.uid();
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501';end if;
 if (p_post is null)=(p_video is null) or p_offset is null or p_offset not between 0 and 1000 or p_limit is null or p_limit not between 1 and 51 then raise exception 'Invalid page' using errcode='22023';end if;
 if p_post is not null and not exists(select 1 from public.posts p where p.id=p_post and p.status='published' and private.can_read_post(p.id)) then return '[]'::jsonb;end if;
 if p_video is not null and not exists(select 1 from public.sera_videos v where v.id=p_video and v.status='published' and private.sera_social_visible(viewer,v.author_id)) then return '[]'::jsonb;end if;
 if p_parent is not null and not (
  (p_post is not null and exists(select 1 from public.post_comments c where c.id=p_parent and c.post_id=p_post and c.parent_id is null and private.sera_social_visible(viewer,c.author_id)))
  or (p_video is not null and exists(select 1 from private.sera_video_comments c where c.id=p_parent and c.video_id=p_video and c.parent_id is null and not c.hidden and private.sera_social_visible(viewer,c.author_id)))
 ) then return '[]'::jsonb;end if;
 return coalesce((select jsonb_agg(to_jsonb(x) order by x.created_at desc,x.id desc,x.kind) from(
  select * from (
   select c.id,c.author_id,c.parent_id,c.body,c.created_at,'text'::text as kind,c.author_id=viewer as mine
    from public.post_comments c where p_post is not null and c.post_id=p_post and c.parent_id is not distinct from p_parent and private.sera_social_visible(viewer,c.author_id)
   union all
   select c.id,c.author_id,c.parent_id,c.body,c.created_at,'text'::text,c.author_id=viewer
    from private.sera_video_comments c where p_video is not null and c.video_id=p_video and c.parent_id is not distinct from p_parent and not c.hidden and private.sera_social_visible(viewer,c.author_id)
   union all
   select q.id,q.owner_id,q.parent_id,q.body,q.created_at,q.kind,q.owner_id=viewer
    from public.sera_comment_media_queue q where ((p_post is not null and q.post_id=p_post) or (p_video is not null and q.video_id=p_video)) and q.parent_id is not distinct from p_parent and private.sera_comment_media_visible(q)
  ) unified
  order by created_at desc,id desc,kind limit p_limit offset p_offset
 ) x),'[]'::jsonb);
end;$$;
revoke all on function public.sera_comment_thread_page(uuid,uuid,uuid,integer,integer) from public,anon;
grant execute on function public.sera_comment_thread_page(uuid,uuid,uuid,integer,integer) to authenticated;

create or replace function private.sera_comment_media_root_visible(p_post uuid,p_video uuid,p_parent uuid)
returns boolean language sql stable security definer set search_path='' as $$
select auth.uid() is not null and exists(
 select 1 from public.sera_comment_media_queue root
 where root.id=p_parent and root.parent_id is null and root.post_id is not distinct from p_post and root.video_id is not distinct from p_video
 and root.status='approved' and root.removed_at is null and root.purged_at is null
 and private.sera_social_visible(auth.uid(),root.owner_id)
 and ((p_post is not null and private.can_read_post(p_post) and exists(select 1 from public.posts p where p.id=p_post and p.status='published'))
 or (p_video is not null and exists(select 1 from public.sera_videos v where v.id=p_video and v.status='published' and private.sera_social_visible(auth.uid(),v.author_id))))
);
$$;
revoke all on function private.sera_comment_media_root_visible(uuid,uuid,uuid) from public,anon,authenticated;

create or replace function public.sera_comment_media_reply_target(p_post uuid,p_video uuid,p_parent uuid)
returns boolean language sql stable security definer set search_path='' as $$
select auth.uid() is not null and private.account_verified() and ((p_post is null)<>(p_video is null))
 and ((p_post is not null and private.can_read_post(p_post) and exists(select 1 from public.posts p where p.id=p_post and p.status='published'))
 or (p_video is not null and exists(select 1 from public.sera_videos v where v.id=p_video and v.status='published' and private.sera_social_visible(auth.uid(),v.author_id))))
 and (p_parent is null or private.sera_comment_media_root_visible(p_post,p_video,p_parent)
 or (p_post is not null and exists(select 1 from public.post_comments c where c.id=p_parent and c.post_id=p_post and c.parent_id is null and private.sera_social_visible(auth.uid(),c.author_id)))
 or (p_video is not null and exists(select 1 from private.sera_video_comments c where c.id=p_parent and c.video_id=p_video and c.parent_id is null and not c.hidden and private.sera_social_visible(auth.uid(),c.author_id))));
$$;
revoke all on function public.sera_comment_media_reply_target(uuid,uuid,uuid) from public,anon;
grant execute on function public.sera_comment_media_reply_target(uuid,uuid,uuid) to authenticated;

-- Service-side approval checks actual target and submitting author's block relations.
create or replace function public.sera_comment_media_review_target(p_id uuid)
returns boolean language sql stable security definer set search_path='' as $$
select exists(select 1 from public.sera_comment_media_queue q
 where q.id=p_id and q.status='pending_review' and q.removed_at is null
 and ((q.post_id is not null and exists(select 1 from public.posts p where p.id=q.post_id and p.status='published' and private.sera_social_visible(q.owner_id,p.author_id)))
 or (q.video_id is not null and exists(select 1 from public.sera_videos v where v.id=q.video_id and v.status='published' and private.sera_social_visible(q.owner_id,v.author_id))))
 and (q.parent_id is null
 or exists(select 1 from public.sera_comment_media_queue root where root.id=q.parent_id and root.parent_id is null and root.post_id is not distinct from q.post_id and root.video_id is not distinct from q.video_id and root.status='approved' and root.removed_at is null and root.purged_at is null and private.sera_social_visible(q.owner_id,root.owner_id))
 or exists(select 1 from public.post_comments c where c.id=q.parent_id and c.post_id=q.post_id and c.parent_id is null and private.sera_social_visible(q.owner_id,c.author_id))
 or exists(select 1 from private.sera_video_comments c where c.id=q.parent_id and c.video_id=q.video_id and c.parent_id is null and not c.hidden and private.sera_social_visible(q.owner_id,c.author_id))));
$$;
revoke all on function public.sera_comment_media_review_target(uuid) from public,anon,authenticated;
grant execute on function public.sera_comment_media_review_target(uuid) to service_role;

create or replace function private.sera_comment_media_visible(q public.sera_comment_media_queue)
returns boolean language sql stable security definer set search_path='' as $$
select auth.uid() is not null and q.status='approved' and q.removed_at is null and q.purged_at is null
 and private.sera_social_visible(auth.uid(),q.owner_id)
 and (
 (q.post_id is not null and private.can_read_post(q.post_id)
 and exists(select 1 from public.posts p where p.id=q.post_id and p.status='published')
 and (q.parent_id is null or private.sera_comment_media_root_visible(q.post_id,q.video_id,q.parent_id) or exists(select 1 from public.post_comments c
 where c.id=q.parent_id and c.post_id=q.post_id and c.parent_id is null and private.sera_social_visible(auth.uid(),c.author_id))))
 or
 (q.video_id is not null and exists(select 1 from public.sera_videos v where v.id=q.video_id and v.status='published' and private.sera_social_visible(auth.uid(),v.author_id))
 and (q.parent_id is null or private.sera_comment_media_root_visible(q.post_id,q.video_id,q.parent_id) or exists(select 1 from private.sera_video_comments c
 where c.id=q.parent_id and c.video_id=q.video_id and c.parent_id is null and not c.hidden and private.sera_social_visible(auth.uid(),c.author_id))))
 );
$$;

create or replace function public.sera_comment_thread_page(p_post uuid,p_video uuid,p_parent uuid,p_offset integer default 0,p_limit integer default 20)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid:=auth.uid();
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501';end if;
 if (p_post is null)=(p_video is null) or p_offset is null or p_offset not between 0 and 1000 or p_limit is null or p_limit not between 1 and 51 then raise exception 'Invalid page' using errcode='22023';end if;
 if p_post is not null and not exists(select 1 from public.posts p where p.id=p_post and p.status='published' and private.can_read_post(p.id)) then return '[]'::jsonb;end if;
 if p_video is not null and not exists(select 1 from public.sera_videos v where v.id=p_video and v.status='published' and private.sera_social_visible(viewer,v.author_id)) then return '[]'::jsonb;end if;
 if p_parent is not null and not (
  private.sera_comment_media_root_visible(p_post,p_video,p_parent) or (p_post is not null and exists(select 1 from public.post_comments c where c.id=p_parent and c.post_id=p_post and c.parent_id is null and private.sera_social_visible(viewer,c.author_id)))
  or (p_video is not null and exists(select 1 from private.sera_video_comments c where c.id=p_parent and c.video_id=p_video and c.parent_id is null and not c.hidden and private.sera_social_visible(viewer,c.author_id)))
 ) then return '[]'::jsonb;end if;
 return coalesce((select jsonb_agg(to_jsonb(x) order by x.created_at desc,x.id desc,x.kind) from(
  select * from (
   select c.id,c.author_id,c.parent_id,c.body,c.created_at,'text'::text as kind,c.author_id=viewer as mine
    from public.post_comments c where p_post is not null and c.post_id=p_post and c.parent_id is not distinct from p_parent and private.sera_social_visible(viewer,c.author_id)
   union all
   select c.id,c.author_id,c.parent_id,c.body,c.created_at,'text'::text,c.author_id=viewer
    from private.sera_video_comments c where p_video is not null and c.video_id=p_video and c.parent_id is not distinct from p_parent and not c.hidden and private.sera_social_visible(viewer,c.author_id)
   union all
   select q.id,q.owner_id,q.parent_id,q.body,q.created_at,q.kind,q.owner_id=viewer
    from public.sera_comment_media_queue q where ((p_post is not null and q.post_id=p_post) or (p_video is not null and q.video_id=p_video)) and q.parent_id is not distinct from p_parent and private.sera_comment_media_visible(q)
  ) unified
  order by created_at desc,id desc,kind limit p_limit offset p_offset
 ) x),'[]'::jsonb);
end;$$;

-- Private one-level text replies to approved attachment roots.
create table if not exists private.sera_media_text_replies(
 id uuid primary key default gen_random_uuid(),
 parent_id uuid not null references public.sera_comment_media_queue(id) on delete cascade,
 author_id uuid not null references auth.users(id) on delete cascade,
 body text not null check(char_length(btrim(body)) between 1 and 1000),
 created_at timestamptz not null default now(),hidden boolean not null default false
);
create index if not exists sera_media_text_reply_page on private.sera_media_text_replies(parent_id,created_at desc,id desc);
create index if not exists sera_media_text_reply_author on private.sera_media_text_replies(author_id,created_at desc);
alter table private.sera_media_text_replies enable row level security;
revoke all on private.sera_media_text_replies from public,anon,authenticated;
create table if not exists private.sera_media_text_reply_reports(
 reply_id uuid not null references private.sera_media_text_replies(id) on delete cascade,
 reporter_id uuid not null references auth.users(id) on delete cascade,
 created_at timestamptz not null default now(),primary key(reply_id,reporter_id)
);
alter table private.sera_media_text_reply_reports enable row level security;
revoke all on private.sera_media_text_reply_reports from public,anon,authenticated;
create or replace function public.sera_media_text_reply_add(p_post uuid,p_video uuid,p_parent uuid,p_body text)
returns uuid language plpgsql security definer set search_path='' as $$
declare viewer uuid:=auth.uid();declare result uuid;
begin
 if viewer is null or not private.account_verified() or (p_post is null)=(p_video is null)
 or not private.sera_comment_media_root_visible(p_post,p_video,p_parent) then raise exception 'Reply target unavailable' using errcode='42501';end if;
 if p_body is null or char_length(btrim(p_body)) not between 1 and 1000 then raise exception 'Invalid reply' using errcode='22023';end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(viewer::text,193));
 if (select count(*) from private.sera_media_text_replies where author_id=viewer and created_at>now()-interval '1 minute')>=5 then raise exception 'Reply rate limit' using errcode='22023';end if;
 insert into private.sera_media_text_replies(parent_id,author_id,body) values(p_parent,viewer,btrim(p_body)) returning id into result;
 return result;
end;$$;
create or replace function public.sera_media_text_reply_remove(p_reply uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'Authentication required' using errcode='42501';end if;
 update private.sera_media_text_replies set hidden=true where id=p_reply and author_id=auth.uid() and not hidden;
 if not found then raise exception 'Reply unavailable' using errcode='42501';end if;
end;$$;
create or replace function public.sera_media_text_reply_report(p_reply uuid)
returns void language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null or not exists(select 1 from private.sera_media_text_replies r join public.sera_comment_media_queue q on q.id=r.parent_id
 where r.id=p_reply and not r.hidden and private.sera_social_visible(auth.uid(),r.author_id)
 and private.sera_comment_media_root_visible(q.post_id,q.video_id,q.id)) then raise exception 'Reply unavailable' using errcode='42501';end if;
 insert into private.sera_media_text_reply_reports(reply_id,reporter_id) values(p_reply,auth.uid()) on conflict do nothing;
end;$$;
revoke all on function public.sera_media_text_reply_add(uuid,uuid,uuid,text),public.sera_media_text_reply_remove(uuid),public.sera_media_text_reply_report(uuid) from public,anon;
grant execute on function public.sera_media_text_reply_add(uuid,uuid,uuid,text),public.sera_media_text_reply_remove(uuid),public.sera_media_text_reply_report(uuid) to authenticated;

create or replace function public.sera_comment_thread_page(p_post uuid,p_video uuid,p_parent uuid,p_offset integer default 0,p_limit integer default 20)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare viewer uuid:=auth.uid();
begin
 if viewer is null then raise exception 'Authentication required' using errcode='42501';end if;
 if (p_post is null)=(p_video is null) or p_offset is null or p_offset not between 0 and 1000 or p_limit is null or p_limit not between 1 and 51 then raise exception 'Invalid page' using errcode='22023';end if;
 if p_post is not null and not exists(select 1 from public.posts p where p.id=p_post and p.status='published' and private.can_read_post(p.id)) then return '[]'::jsonb;end if;
 if p_video is not null and not exists(select 1 from public.sera_videos v where v.id=p_video and v.status='published' and private.sera_social_visible(viewer,v.author_id)) then return '[]'::jsonb;end if;
 if p_parent is not null and not (
  private.sera_comment_media_root_visible(p_post,p_video,p_parent) or (p_post is not null and exists(select 1 from public.post_comments c where c.id=p_parent and c.post_id=p_post and c.parent_id is null and private.sera_social_visible(viewer,c.author_id)))
  or (p_video is not null and exists(select 1 from private.sera_video_comments c where c.id=p_parent and c.video_id=p_video and c.parent_id is null and not c.hidden and private.sera_social_visible(viewer,c.author_id)))
 ) then return '[]'::jsonb;end if;
 return coalesce((select jsonb_agg(to_jsonb(x) order by x.created_at desc,x.id desc,x.kind) from(
  select * from (
   select c.id,c.author_id,c.parent_id,c.body,c.created_at,'text'::text as kind,c.author_id=viewer as mine
    from public.post_comments c where p_post is not null and c.post_id=p_post and c.parent_id is not distinct from p_parent and private.sera_social_visible(viewer,c.author_id)
   union all
   select c.id,c.author_id,c.parent_id,c.body,c.created_at,'text'::text,c.author_id=viewer
    from private.sera_video_comments c where p_video is not null and c.video_id=p_video and c.parent_id is not distinct from p_parent and not c.hidden and private.sera_social_visible(viewer,c.author_id)
   union all
   select q.id,q.owner_id,q.parent_id,q.body,q.created_at,q.kind,q.owner_id=viewer
    from public.sera_comment_media_queue q where ((p_post is not null and q.post_id=p_post) or (p_video is not null and q.video_id=p_video)) and q.parent_id is not distinct from p_parent and private.sera_comment_media_visible(q)
   union all
   select r.id,r.author_id,r.parent_id,r.body,r.created_at,'text'::text,r.author_id=viewer
   from private.sera_media_text_replies r
   where p_parent is not null and r.parent_id=p_parent and not r.hidden
   and private.sera_social_visible(viewer,r.author_id)
   and private.sera_comment_media_root_visible(p_post,p_video,p_parent)
  ) unified
  order by created_at desc,id desc,kind limit p_limit offset p_offset
 ) x),'[]'::jsonb);
end;$$;


-- Stale reservations are retired atomically before any storage deletion.
-- Upload finalization already requires removed_at IS NULL.
create or replace function public.sera_comment_media_retire_reservation(p_id uuid,p_path text)
returns boolean language plpgsql security definer set search_path='' as $$
begin
 update public.sera_comment_media_queue set removed_at=now()
 where id=p_id and path=p_path and status='reserved' and removed_at is null
 and created_at<now()-interval '7 days' and purged_at is null;
 return found;
end;$$;
revoke all on function public.sera_comment_media_retire_reservation(uuid,text) from public,anon,authenticated;
grant execute on function public.sera_comment_media_retire_reservation(uuid,text) to service_role;

-- Decisions are immutable audit events. Dismissal acknowledges current reports;
-- subsequent reports can reopen the queue without exposing reporter identities.
create table if not exists private.sera_text_report_decisions(
 id uuid primary key default gen_random_uuid(),
 target_kind text not null check(target_kind in ('video_text','media_text')),
 target_id uuid not null,
 decision text not null check(decision in ('dismiss','remove')),
 operator text not null check(char_length(btrim(operator)) between 1 and 120),
 reason text not null check(char_length(btrim(reason)) between 1 and 500),
 report_count bigint not null check(report_count>0),
 reviewed_at timestamptz not null default clock_timestamp()
);
alter table private.sera_text_report_decisions enable row level security;
revoke all on private.sera_text_report_decisions from public,anon,authenticated;
create index if not exists sera_text_report_decision_lookup on private.sera_text_report_decisions(target_kind,target_id,reviewed_at desc);

create or replace function public.sera_text_report_queue()
returns jsonb language sql stable security definer set search_path='' as $$
select coalesce(jsonb_agg(to_jsonb(q) order by q.first_report,q.target_id),'[]'::jsonb) from(
 select * from (
  select 'video_text'::text target_kind,c.id target_id,count(*) report_count,min(r.created_at) first_report
  from private.sera_video_comment_reports r join private.sera_video_comments c on c.id=r.comment_id
  where not c.hidden and r.created_at>coalesce((select max(d.reviewed_at) from private.sera_text_report_decisions d where d.target_kind='video_text' and d.target_id=c.id),'-infinity'::timestamptz)
  group by c.id
  union all
  select 'media_text'::text,c.id,count(*),min(r.created_at)
  from private.sera_media_text_reply_reports r join private.sera_media_text_replies c on c.id=r.reply_id
  where not c.hidden and r.created_at>coalesce((select max(d.reviewed_at) from private.sera_text_report_decisions d where d.target_kind='media_text' and d.target_id=c.id),'-infinity'::timestamptz)
  group by c.id
 ) s order by first_report,target_id limit 50
)q;
$$;
create or replace function public.sera_text_report_inspect(p_kind text,p_id uuid)
returns jsonb language plpgsql stable security definer set search_path='' as $$
declare result jsonb;
begin
 if p_kind='video_text' then
  select jsonb_build_object('id',c.id,'body',c.body,'video_id',c.video_id,'parent_id',c.parent_id,'hidden',c.hidden,'report_count',(select count(*) from private.sera_video_comment_reports r where r.comment_id=c.id and r.created_at>coalesce((select max(d.reviewed_at) from private.sera_text_report_decisions d where d.target_kind=p_kind and d.target_id=p_id),'-infinity'::timestamptz)))
  into result from private.sera_video_comments c where c.id=p_id and not c.hidden;
 elsif p_kind='media_text' then
  select jsonb_build_object('id',c.id,'body',c.body,'parent_id',c.parent_id,'hidden',c.hidden,'report_count',(select count(*) from private.sera_media_text_reply_reports r where r.reply_id=c.id and r.created_at>coalesce((select max(d.reviewed_at) from private.sera_text_report_decisions d where d.target_kind=p_kind and d.target_id=p_id),'-infinity'::timestamptz)))
  into result from private.sera_media_text_replies c where c.id=p_id and not c.hidden;
 else raise exception 'Invalid target type' using errcode='22023';end if;
 return result;
end;$$;
create or replace function public.sera_text_report_decide(p_kind text,p_id uuid,p_body text,p_count bigint,p_decision text,p_operator text,p_reason text)
returns void language plpgsql security definer set search_path='' as $$
declare current_item jsonb;
begin
 if p_kind is null or p_kind not in ('video_text','media_text') or p_decision is null or p_decision not in ('dismiss','remove')
 or p_operator is null or char_length(btrim(p_operator)) not between 1 and 120
 or p_reason is null or char_length(btrim(p_reason)) not between 1 and 500
 or p_count is null or p_count<1 then raise exception 'Invalid decision' using errcode='22023';end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_id::text,194));
 if p_kind='video_text' then perform 1 from private.sera_video_comments where id=p_id and not hidden for update;
 else perform 1 from private.sera_media_text_replies where id=p_id and not hidden for update;end if;
 current_item:=public.sera_text_report_inspect(p_kind,p_id);
 if current_item is null or current_item->>'body' is distinct from p_body or (current_item->>'report_count')::bigint is distinct from p_count
 then raise exception 'Review state changed; inspect again' using errcode='40001';end if;
 if p_decision='remove' then
  if p_kind='video_text' then update private.sera_video_comments set hidden=true where id=p_id;
  else update private.sera_media_text_replies set hidden=true where id=p_id;end if;
 end if;
 insert into private.sera_text_report_decisions(target_kind,target_id,decision,operator,reason,report_count)
 values(p_kind,p_id,p_decision,btrim(p_operator),btrim(p_reason),p_count);
end;$$;
revoke all on function public.sera_text_report_queue(),public.sera_text_report_inspect(text,uuid),public.sera_text_report_decide(text,uuid,text,bigint,text,text,text) from public,anon,authenticated;
grant execute on function public.sera_text_report_queue(),public.sera_text_report_inspect(text,uuid),public.sera_text_report_decide(text,uuid,text,bigint,text,text,text) to service_role;
