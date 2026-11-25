-- Sera Video: real PostgreSQL RLS and publication-constraint regression suite.
-- Runs in an isolated PGlite database and always rolls back its fixtures.
begin;
create temporary table video_privacy_fixture (
  creator uuid not null,
  viewer uuid not null,
  draft_id uuid not null,
  published_id uuid not null
);
insert into video_privacy_fixture values (
  gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), gen_random_uuid()
);
grant select on video_privacy_fixture to authenticated;
insert into auth.users(id,email_confirmed_at)
  select creator,now() from video_privacy_fixture
  union all select viewer,now() from video_privacy_fixture;

insert into public.sera_videos (id,author_id,storage_path,byte_size,status)
select draft_id,creator,creator::text||'/'||draft_id::text||'.mp4',5000,'reserved'
from video_privacy_fixture;
insert into public.sera_videos (
  id,author_id,storage_path,byte_size,status,published_at,
  processed_storage_path,processed_byte_size,processed_at
)
select published_id,creator,creator::text||'/'||published_id::text||'.mp4',
  5000,'published',now(),
  creator::text||'/'||published_id::text||'/720p.mp4',3000,now()
from video_privacy_fixture;

-- Published rows must never be created without a processed rendition.
do $guard$
begin
  begin
    insert into public.sera_videos (
      id,author_id,storage_path,byte_size,status,published_at
    ) select invalid_id, creator,
      creator::text||'/'||invalid_id::text||'.mp4',
      5000,'published',now()
      from video_privacy_fixture
      cross join lateral (select gen_random_uuid() as invalid_id) generated;
    raise exception 'Published video without a processed rendition';
  exception when check_violation then null;
  end;
end
$guard$;

insert into storage.objects (bucket_id,name)
  select 'sera-video-media',storage_path from public.sera_videos
  where id in (select draft_id from video_privacy_fixture union all select published_id from video_privacy_fixture);
insert into storage.objects (bucket_id,name,metadata)
  select 'sera-video-processed',processed_storage_path,jsonb_build_object('size',processed_byte_size) from public.sera_videos
  where id=(select published_id from video_privacy_fixture);

-- The creator can access original uploads and their own records.
select set_config('request.jwt.claims',
  json_build_object('sub',creator,'role','authenticated')::text,true)
  from video_privacy_fixture;
set local role authenticated;
do $creator$
begin
  if (select count(*) from public.sera_videos where id in
      (select draft_id from video_privacy_fixture union all select published_id from video_privacy_fixture))<>2
  then raise exception 'Creator cannot read their own video records'; end if;
  if (select count(*) from storage.objects where bucket_id='sera-video-media'
      and name in (select storage_path from public.sera_videos
        where id in (select draft_id from video_privacy_fixture union all select published_id from video_privacy_fixture)))<>2
  then raise exception 'Creator cannot read their original video uploads'; end if;
end $creator$;
reset role;

-- Other members see only published rows and their processed media.
select set_config('request.jwt.claims',
  json_build_object('sub',viewer,'role','authenticated')::text,true)
  from video_privacy_fixture;
set local role authenticated;
do $viewer$
begin
  if exists(select 1 from public.sera_videos where id=(select draft_id from video_privacy_fixture))
  then raise exception 'Unreviewed video is visible to another member'; end if;
  if not exists(select 1 from public.sera_videos where id=(select published_id from video_privacy_fixture))
  then raise exception 'Published video is hidden from another member'; end if;
  if exists(select 1 from storage.objects where bucket_id='sera-video-media')
  then raise exception 'Original video is visible to another member'; end if;
  if not exists(select 1 from storage.objects where bucket_id='sera-video-processed'
      and name=(select processed_storage_path from public.sera_videos
        where id=(select published_id from video_privacy_fixture)))
  then raise exception 'Published compressed video is inaccessible'; end if;
  begin
    update public.sera_videos set status='published'
      where id=(select draft_id from video_privacy_fixture);
    if found then raise exception 'Viewer changed somebody else''s video'; end if;
  exception when insufficient_privilege then null;
  end;
end $viewer$;
reset role;

select set_config('request.jwt.claims',
  json_build_object('role','anon')::text,true);
set local role anon;
do $anonymous$
begin
  if exists(select 1 from storage.objects
    where bucket_id in ('sera-video-media','sera-video-processed'))
  then raise exception 'Anonymous user can read private video storage'; end if;
end $anonymous$;
reset role;

-- Intake starts closed and only service_role can refresh or enable it.
do $gate$
begin
 if public.sera_video_intake_ready() then raise exception 'Intake unexpectedly enabled'; end if;
 begin perform public.sera_video_set_intake(true); raise exception 'Intake enabled without heartbeat';
 exception when raise_exception then if sqlerrm <> 'Worker heartbeat missing or stale' then raise; end if; end;
end $gate$;
set local role service_role;
select public.sera_video_worker_heartbeat();
select public.sera_video_set_intake(true);
reset role;
do $ready$
begin if not public.sera_video_intake_ready() then raise exception 'Worker gate never opened'; end if; end $ready$;

-- Human review requires a real processed object. Creator cannot call the service-only function.
update public.sera_videos set status='pending_review',published_at=null
 where id=(select published_id from video_privacy_fixture);
select set_config('request.jwt.claims',json_build_object('sub',creator,'role','authenticated')::text,true) from video_privacy_fixture;
set local role authenticated;
do $deny$
begin
 begin
  perform public.sera_video_review((select published_id from video_privacy_fixture),'published','creator','self approve');
  raise exception 'Creator unexpectedly approved video';
 exception when insufficient_privilege then null; end;
end $deny$;
reset role;
select public.sera_video_review((select published_id from video_privacy_fixture),'published','test reviewer','fixture review');
do $audit$
begin
 if not exists(select 1 from private.sera_video_review_audit where video_id=(select published_id from video_privacy_fixture) and decision='published') then raise exception 'Review audit missing'; end if;
 if not exists(select 1 from public.sera_videos where id=(select published_id from video_privacy_fixture) and status='published' and published_at is not null) then raise exception 'Reviewed clip not published'; end if;
 begin
  perform public.sera_video_review((select draft_id from video_privacy_fixture),'published','test reviewer','no rendition');
  raise exception 'Unprocessed video approved';
 exception when raise_exception then if sqlerrm <> 'Video is not ready for review' then raise; end if; end;
end $audit$;
select public.sera_video_set_intake(false);
rollback;
select 'PASS: video originals remain owner-only, reviewed renditions are readable, and publishing requires processing' as result;
