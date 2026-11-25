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
  processed_storage_path,processed_byte_size,processed_at,reviewed_at,reviewed_by,review_reason
)
select published_id,creator,creator::text||'/'||published_id::text||'.mp4',
  5000,'published',now(),
  creator::text||'/'||published_id::text||'/attempt-1.mp4',3000,now(),now(),'fixture-moderator','reviewed fixture'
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
insert into storage.objects (bucket_id,name)
  select 'sera-video-processed',processed_storage_path from public.sera_videos
  where id=(select published_id from video_privacy_fixture);

-- A processed rendition path cannot escape the claimed author/video namespace.
do $path$
begin
 begin
  update public.sera_videos set processed_storage_path='other/attempt-4.mp4'
    where id=(select published_id from video_privacy_fixture);
  raise exception 'Invalid rendition path accepted';
 exception when check_violation then null; end;
end $path$;

update public.sera_videos set duration_seconds=100,learning_topic='QA lesson',learning_level='beginner',chapters='[{"start":0,"title":"Intro"}]'::jsonb where id=(select published_id from video_privacy_fixture);

-- Approved media fixture and quarantine fixture. Neither grants direct bucket reads.
insert into public.sera_comment_media_queue(id,owner_id,video_id,kind,path,mime_type,bytes,status,content_sha256,reviewed_at,reviewed_by,review_reason)
select ids.id,f.creator,f.published_id,'image',f.creator::text||'/'||ids.id::text||'.webp','image/webp',20,ids.status,repeat('a',64),now(),'fixture','reviewed'
from video_privacy_fixture f cross join lateral (values(gen_random_uuid(),'approved'),(gen_random_uuid(),'pending_review')) ids(id,status);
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
  begin
    insert into public.sera_videos(id,author_id,storage_path,byte_size)
      select new_id,creator,creator::text||'/'||new_id::text||'.mp4',1000
      from video_privacy_fixture cross join lateral (select gen_random_uuid() as new_id) generated;
    raise exception 'Client bypassed upload hold';
  exception when insufficient_privilege then null;
  end;
  update public.sera_videos set status='processing' where id=(select draft_id from video_privacy_fixture);
  if found then raise exception 'Client bypassed processing hold'; end if;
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
select public.sera_video_signal((select published_id from video_privacy_fixture),true,25);
select public.sera_video_signal((select published_id from video_privacy_fixture),null,95);
select public.sera_video_signal((select published_id from video_privacy_fixture),null,40);
do $metrics$
declare metrics jsonb;
begin
 metrics:=public.sera_video_metrics((select published_id from video_privacy_fixture));
 if metrics->>'likes'<>'1' or metrics->>'liked_by_me'<>'true' or metrics ? 'reported_viewers' then
   raise exception 'Viewer metrics privacy or reaction count failed';
 end if;
 begin
  perform public.sera_video_signal((select draft_id from video_privacy_fixture),true,10);
  raise exception 'Draft accepted reaction';
 exception when insufficient_privilege then null; end;
 begin
  perform public.sera_video_signal((select published_id from video_privacy_fixture),null,101);
  raise exception 'Invalid progress accepted';
 exception when invalid_parameter_value then null; end;
end $metrics$;
do $reactions$
declare vid uuid:=(select published_id from video_privacy_fixture); metrics jsonb; choice text;
begin
 foreach choice in array array['love','clap','like','fire','wow','support'] loop
  metrics:=public.sera_video_react(vid,choice);
  if metrics->>'my_reaction' is distinct from choice or metrics->>'likes' is distinct from '1'
   or metrics->'reaction_counts'->>choice is distinct from '1' then raise exception 'Reaction persistence failed'; end if;
 end loop;
 perform public.sera_video_signal(vid,null,70);
 metrics:=public.sera_video_metrics(vid);
 if metrics->>'my_reaction' is distinct from 'support' then raise exception 'Progress overwrote reaction'; end if;
 metrics:=public.sera_video_react(vid,null);
 if metrics->>'likes' is distinct from '0' or metrics->>'my_reaction' is not null then raise exception 'Removal failed'; end if;
 perform public.sera_video_react(vid,'clap');
 begin
  perform public.sera_video_react(vid,'invalid');raise exception 'Invalid reaction accepted';
 exception when invalid_parameter_value then null;end;
 begin
  perform public.sera_video_react((select draft_id from video_privacy_fixture),'love');raise exception 'Draft reacted to';
 exception when insufficient_privilege then null;end;
end $reactions$;
do $discussion$
declare vid uuid:=(select published_id from video_privacy_fixture); root uuid; reply uuid;
begin
 root:=public.sera_video_comment_add(vid,'First comment',null);
 reply:=public.sera_video_comment_add(vid,'Reply',root);
 if jsonb_array_length(public.sera_video_comments(vid,0))<>2 then raise exception 'Discussion missing';end if;
 begin perform public.sera_video_comment_add(vid,'Nested reply',reply);raise exception 'Invalid nested reply';
 exception when invalid_parameter_value then null;end;
 begin perform public.sera_video_comment_add((select draft_id from video_privacy_fixture),'Draft',null);raise exception 'Draft accepted comment';
 exception when insufficient_privilege then null;end;
 perform public.sera_video_comment_report(reply);
 perform public.sera_video_comment_remove(root);
 if jsonb_array_length(public.sera_video_comments(vid,0))<>0 then raise exception 'Removed discussion still visible';end if;
 if jsonb_array_length(public.sera_video_recommendations())<>0 then raise exception 'Watched clip still recommended';end if;
end $discussion$;
do $playlist$
declare vid uuid:=(select published_id from video_privacy_fixture);list uuid;
begin
 list:=public.sera_video_playlist_create('QA private list');
 perform public.sera_video_playlist_set(list,vid,true);
 perform public.sera_video_playlist_set(list,vid,true);
 if jsonb_array_length(public.sera_video_playlist_items(list))<>1 then raise exception 'Playlist duplicate';end if;
 begin perform public.sera_video_playlist_set(list,(select draft_id from video_privacy_fixture),true);raise exception 'Draft added';
 exception when insufficient_privilege then null;end;
 perform public.sera_video_playlist_set(list,vid,false);
 if jsonb_array_length(public.sera_video_playlist_items(list))<>0 then raise exception 'Removal failed';end if;
 perform public.sera_video_playlist_delete(list);
 if jsonb_array_length(public.sera_video_playlist_list())<>0 then raise exception 'Deletion failed';end if;
end $playlist$;
do $learning$
declare lessons jsonb;
begin
 lessons:=public.sera_learning_feed(0);
 if jsonb_array_length(lessons)<>1 or lessons->0->>'reported_progress' is distinct from '95' then raise exception 'Learning visibility or progress incorrect';end if;
 begin perform public.sera_video_metadata_set((select published_id from video_privacy_fixture),'[]'::jsonb,'changed','advanced');raise exception 'Unauthorized metadata change';
 exception when insufficient_privilege then null;end;
end $learning$;
do $cv_and_media$
begin
 begin perform public.sera_video_cv_set((select published_id from video_privacy_fixture),'Other profile');raise exception 'Foreign Video CV change';
 exception when insufficient_privilege then null;end;
 if public.sera_video_media_comment_target((select draft_id from video_privacy_fixture),null) then raise exception 'Draft media target exposed';end if;
 if not public.sera_video_media_comment_target((select published_id from video_privacy_fixture),null) then raise exception 'Published media target missing';end if;
 begin perform * from public.sera_comment_media_queue;raise exception 'Private media queue exposed';
 exception when insufficient_privilege then null;end;
end $cv_and_media$;
do $approved_media$
declare rows jsonb; id uuid;
begin
 rows:=public.sera_comment_media_list(null,(select published_id from video_privacy_fixture),0);
 if jsonb_array_length(rows)<>1 then raise exception 'Approved media visibility failed';end if;
 if jsonb_array_length(public.sera_comment_media_thread(null,(select published_id from video_privacy_fixture),null,0))<>1 then raise exception 'Root attachment missing';end if;
 if jsonb_array_length(public.sera_comment_media_thread(null,(select published_id from video_privacy_fixture),gen_random_uuid(),0))<>0 then raise exception 'Foreign parent attachment exposed';end if;
 id:=(rows->0->>'id')::uuid;
 if public.sera_comment_media_access(id) is null then raise exception 'Approved attachment inaccessible';end if;
 begin perform public.sera_comment_media_remove(id);raise exception 'Foreign attachment removal allowed';
 exception when insufficient_privilege then null;end;
 perform public.sera_comment_media_report(id);
 if jsonb_array_length(public.sera_comment_media_list(null,(select draft_id from video_privacy_fixture),0))<>0 then raise exception 'Draft attachment exposed';end if;
end $approved_media$;
do $merged$
declare vid uuid:=(select published_id from video_privacy_fixture);root uuid;reply uuid; rows jsonb;
begin
 root:=public.sera_video_comment_add(vid,'Merged text root',null);
 reply:=public.sera_video_comment_add(vid,'Merged text reply',root);
 rows:=public.sera_comment_thread_page(null,vid,null,0,20);
 if not exists(select 1 from jsonb_array_elements(rows) x where x->>'id'=root::text and x->>'kind'='text') or not exists(select 1 from jsonb_array_elements(rows) x where x->>'kind'='image') then raise exception 'Mixed root page missing';end if;
 if exists(select 1 from jsonb_array_elements(rows) x where x->>'id'=reply::text) then raise exception 'Reply leaked into root page';end if;
 if jsonb_array_length(public.sera_comment_thread_page(null,vid,root,0,20))<>1 then raise exception 'Reply missing';end if;
 if jsonb_array_length(public.sera_comment_thread_page(null,(select draft_id from video_privacy_fixture),null,0,20))<>0 then raise exception 'Draft thread exposed';end if;
end $merged$;
do $media_root$
declare vid uuid:=(select published_id from video_privacy_fixture); root uuid;
begin
 select (x->>'id')::uuid into root from jsonb_array_elements(public.sera_comment_thread_page(null,vid,null,0,20)) x where x->>'kind'='image' limit 1;
 if not public.sera_comment_media_reply_target(null,vid,root) then raise exception 'Visible media parent rejected';end if;
 if public.sera_comment_media_reply_target(null,(select draft_id from video_privacy_fixture),root) then raise exception 'Foreign media parent accepted';end if;
 if jsonb_array_length(public.sera_comment_thread_page(null,vid,root,0,20))<>0 then raise exception 'Unexpected reply rows';end if;
end $media_root$;
do $media_text$
declare vid uuid:=(select published_id from video_privacy_fixture);root uuid;reply uuid;
begin
 select (x->>'id')::uuid into root from jsonb_array_elements(public.sera_comment_thread_page(null,vid,null,0,20)) x where x->>'kind'='image' limit 1;
 reply:=public.sera_media_text_reply_add(null,vid,root,'Text reply to approved image');
 if not exists(select 1 from jsonb_array_elements(public.sera_comment_thread_page(null,vid,root,0,20)) x where x->>'id'=reply::text and x->>'kind'='text') then raise exception 'Text reply missing';end if;
 begin perform public.sera_media_text_reply_add(null,vid,reply,'Nested');raise exception 'Nested reply accepted';exception when insufficient_privilege then null;end;
 perform public.sera_media_text_reply_remove(reply);
 if jsonb_array_length(public.sera_comment_thread_page(null,vid,root,0,20))<>0 then raise exception 'Removed reply exposed';end if;
end $media_text$;
do $service_boundaries$
begin
 if has_function_privilege(current_user,'public.sera_comment_media_retire_reservation(uuid,text)','EXECUTE') or
 has_function_privilege(current_user,'public.sera_text_report_queue()','EXECUTE') or
 has_function_privilege(current_user,'public.sera_text_report_inspect(text,uuid)','EXECUTE') or
 has_function_privilege(current_user,'public.sera_text_report_decide(text,uuid,text,bigint,text,text,text)','EXECUTE')
 then raise exception 'Member can invoke operator functions';end if;
end $service_boundaries$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',creator,'role','authenticated')::text,true) from video_privacy_fixture;
set local role authenticated;
do $owner_metrics$
declare metrics jsonb;
begin
 metrics:=public.sera_video_metrics((select published_id from video_privacy_fixture));
 if metrics->>'reported_viewers'<>'1' or metrics->>'reached_90_percent'<>'1' or metrics->>'liked_by_me'<>'false' then
   raise exception 'Creator aggregate incorrect';
 end if;
end $owner_metrics$;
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

-- Exercise actual maintenance decisions, not only member permission boundaries.
do $operator_checks$
declare owner uuid:=(select creator from video_privacy_fixture); reporter uuid:=(select viewer from video_privacy_fixture);
declare vid uuid:=(select published_id from video_privacy_fixture); stale uuid:=gen_random_uuid(); fresh uuid:=gen_random_uuid();
declare target uuid:=gen_random_uuid(); stale_path text:=owner::text||'/'||stale::text||'.webp';
declare fresh_path text:=owner::text||'/'||fresh::text||'.webp'; snapshot jsonb;
begin
 insert into public.sera_comment_media_queue(id,owner_id,video_id,kind,path,mime_type,bytes,status,created_at)
 values(stale,owner,vid,'image',stale_path,'image/webp',20,'reserved',now()-interval '8 days'),
       (fresh,owner,vid,'image',fresh_path,'image/webp',20,'reserved',now());
 if public.sera_comment_media_retire_reservation(fresh,fresh_path) then raise exception 'Fresh reservation retired';end if;
 if public.sera_comment_media_retire_reservation(stale,fresh_path) then raise exception 'Wrong path retired';end if;
 if not public.sera_comment_media_retire_reservation(stale,stale_path) then raise exception 'Stale retirement failed';end if;
 if public.sera_comment_media_retire_reservation(stale,stale_path) then raise exception 'Reservation retired twice';end if;
 if not exists(select 1 from public.sera_comment_media_queue where id=stale and removed_at is not null and purged_at is null and status='reserved') then raise exception 'Retirement did not preserve audit row';end if;
 update public.sera_comment_media_queue set status='pending_review',content_sha256=repeat('a',64) where id=stale and status='reserved' and removed_at is null;
 if found then raise exception 'Retired reservation finalized';end if;
 insert into private.sera_video_comments(id,video_id,author_id,body) values(target,vid,owner,'Report review fixture');
 insert into private.sera_video_comment_reports(comment_id,reporter_id) values(target,reporter);
 snapshot:=public.sera_text_report_inspect('video_text',target);
 if snapshot->>'report_count' is distinct from '1' then raise exception 'Report snapshot missing';end if;
 if not exists(select 1 from jsonb_array_elements(public.sera_text_report_queue()) x where x->>'target_id'=target::text) then raise exception 'Report queue missing';end if;
 begin perform public.sera_text_report_decide('video_text',target,'Wrong body',1,'remove','QA','Test');raise exception 'Stale review accepted';exception when serialization_failure then null;end;
 perform public.sera_text_report_decide('video_text',target,'Report review fixture',1,'dismiss','QA','Dismiss fixture');
 if exists(select 1 from jsonb_array_elements(public.sera_text_report_queue()) x where x->>'target_id'=target::text) then raise exception 'Dismissed report still queued';end if;
 -- A distinct reporter after the first decision reopens the item.
 insert into private.sera_video_comment_reports(comment_id,reporter_id,created_at) values(target,owner,clock_timestamp()+interval '1 second');
 perform public.sera_text_report_decide('video_text',target,'Report review fixture',1,'remove','QA','Remove fixture');
 if not exists(select 1 from private.sera_video_comments where id=target and hidden) then raise exception 'Removal failed';end if;
 if (select count(*) from private.sera_text_report_decisions where target_id=target)<>2 then raise exception 'Audit events missing';end if;
end $operator_checks$;
rollback;
select 'PASS: video originals remain owner-only, reviewed renditions are readable, and publishing requires processing' as result;
