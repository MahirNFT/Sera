begin;
do $test$
declare
 fixture_owner uuid:=gen_random_uuid();
 fixture_stranger uuid:=gen_random_uuid();
 fixture_video uuid:=gen_random_uuid();
 result text;
begin
 insert into auth.users(id,email_confirmed_at) values(fixture_owner,now()),(fixture_stranger,now());
 if public.sera_video_ingest_ready() then raise exception 'Default ingest gate open'; end if;
 if public.sera_reserve_video_ingest(fixture_owner,fixture_video,500) <> 'unavailable' then raise exception 'Disabled reservation accepted'; end if;
 update private.sera_video_ingest_control set enabled=true,worker_seen_at=now()-interval '6 minutes';
 if public.sera_video_ingest_ready() then raise exception 'Stale heartbeat accepted'; end if;
 perform public.sera_video_worker_heartbeat();
 if not public.sera_video_ingest_ready() then raise exception 'Fresh heartbeat rejected'; end if;
 if public.sera_reserve_video_ingest(fixture_owner,fixture_video,500) <> 'reserved' then raise exception 'Valid reservation failed';end if;
 if public.sera_finish_video_ingest(fixture_stranger,fixture_video,500,'test',2)<>'missing' then raise exception 'Cross-owner finish accepted';end if;
 if public.sera_finish_video_ingest(fixture_owner,fixture_video,500,'test',2)<>'missing' then raise exception 'Missing storage object accepted';end if;
 insert into storage.objects(bucket_id,name,metadata) values('sera-video-media',fixture_owner::text||'/'||fixture_video::text||'.mp4','{"size":499}');
 if public.sera_finish_video_ingest(fixture_owner,fixture_video,500,'test',2)<>'missing' then raise exception 'Wrong storage size accepted';end if;
 update storage.objects set metadata='{"size":500}' where name=fixture_owner::text||'/'||fixture_video::text||'.mp4';
 if public.sera_finish_video_ingest(fixture_owner,fixture_video,500,'test',2)<>'processing' then raise exception 'Valid finish failed';end if;
 if public.sera_finish_video_ingest(fixture_owner,fixture_video,500,'test',2)<>'processing' then raise exception 'Finish not idempotent';end if;
 if (select status from public.sera_videos where id=fixture_video)<>'processing' then raise exception 'Premature publication';end if;
 for i in 1..9 loop
  result:=public.sera_reserve_video_ingest(fixture_owner,gen_random_uuid(),500);
  if result<>'reserved' then raise exception 'Reservation within quota denied';end if;
 end loop;
 if public.sera_reserve_video_ingest(fixture_owner,gen_random_uuid(),500)<>'quota' then raise exception 'Quota bypass';end if;
 if has_function_privilege('authenticated','public.sera_reserve_video_ingest(uuid,uuid,bigint)','EXECUTE') or has_function_privilege('anon','public.sera_finish_video_ingest(uuid,uuid,bigint,text,integer)','EXECUTE') or has_function_privilege('authenticated','public.sera_video_worker_heartbeat()','EXECUTE') then raise exception 'Client privilege leak';end if;
 perform set_config('request.jwt.claims',json_build_object('sub',fixture_owner,'role','authenticated')::text,true);
 execute 'set local role authenticated';
 delete from public.sera_videos where author_id=fixture_owner and status='reserved';
 if found then raise exception 'Direct reservation deletion bypasses quota';end if;
 execute 'reset role';
end;
$test$;
rollback;
select 'PASS: staged secure video ingest';
