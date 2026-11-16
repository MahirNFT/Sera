-- Run only on a disposable staging DB containing the marketplace draft.
begin;
create temp table qa_ids(owner_id uuid,other_id uuid,listing_id uuid,moderator_id uuid,thread_id uuid);
insert into qa_ids values(gen_random_uuid(),gen_random_uuid(),gen_random_uuid(),gen_random_uuid(),null);
grant select on qa_ids to authenticated,anon,service_role;
insert into auth.users(id) select owner_id from qa_ids union all select other_id from qa_ids union all select moderator_id from qa_ids;
select set_config('request.jwt.claims',json_build_object('sub',(select owner_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
insert into public.sera_market_listings(id,title,description,category,location,price_etb,photo_expected)
 select listing_id,'QA desk','Fictional QA listing','product','QA city',100,true from qa_ids;
do $$begin
 if not exists(select 1 from public.sera_market_listings where id=(select listing_id from qa_ids) and status='pending' and owner_id=(select owner_id from qa_ids)) then raise exception 'Pending submission missing';end if;
 begin perform public.sera_market_review((select listing_id from qa_ids),(select owner_id from qa_ids),'active','Invalid self approval');raise exception 'Member review RPC allowed';exception when insufficient_privilege then null;end;
 begin update public.sera_market_listings set status='active' where id=(select listing_id from qa_ids);raise exception 'Seller self approved';exception when insufficient_privilege then null;end;
 begin insert into public.sera_market_listings(owner_id,title,description,category,location,price_etb) select other_id,'Spoof','Fictional spoof','product','QA city',100 from qa_ids;raise exception 'Owner spoof allowed';exception when insufficient_privilege then null;end;
end$$;
reset role;
set local role service_role;
do $qa$begin
 begin perform public.sera_market_review((select listing_id from qa_ids),(select moderator_id from qa_ids),'active','No photo yet');raise exception 'Approved without required photo';exception when invalid_parameter_value then null;end;
end$qa$;
reset role;
set local role authenticated;
insert into storage.objects(bucket_id,name) select 'sera-market-private',owner_id::text||'/'||listing_id::text||'/cover.jpg' from qa_ids;
do $qa$declare n int;begin
 if not exists(select 1 from storage.objects where bucket_id='sera-market-private') then raise exception 'Owner cover not visible';end if;
 begin insert into storage.objects(bucket_id,name) select 'sera-market-private',other_id::text||'/'||listing_id::text||'/cover.jpg' from qa_ids;raise exception 'Spoofed cover allowed';exception when insufficient_privilege then null;end;
 delete from storage.objects where bucket_id='sera-market-private';get diagnostics n=row_count;if n<>0 then raise exception 'Client removed immutable cover';end if;
end$qa$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',(select other_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $$declare n int;begin
 if exists(select 1 from public.sera_market_listings where id=(select listing_id from qa_ids)) then raise exception 'Pending listing leaked';end if;
 if exists(select 1 from storage.objects where bucket_id='sera-market-private') then raise exception 'Pending cover leaked';end if;
 begin insert into public.sera_market_saved(listing_id) select listing_id from qa_ids;raise exception 'Saved pending listing';exception when insufficient_privilege then null;end;
 update public.sera_market_listings set status='closed' where id=(select listing_id from qa_ids);get diagnostics n=row_count;if n<>0 then raise exception 'Outsider closed listing';end if;
end$$;
reset role;
set local role authenticated;
do $qa$begin
 begin insert into public.sera_market_threads(listing_id,seller_id,listing_title) select listing_id,owner_id,'QA desk' from qa_ids;raise exception 'Pending thread allowed';exception when insufficient_privilege then null;end;
end$qa$;
reset role;
set local role service_role;
select public.sera_market_review((select listing_id from qa_ids),(select moderator_id from qa_ids),'active','QA approved');
do $qa$begin if not exists(select 1 from public.sera_market_review_log where listing_id=(select listing_id from qa_ids) and old_status='pending' and new_status='active') then raise exception 'Moderation audit missing';end if;end$qa$;
reset role;
set local role authenticated;
do $$declare n int;begin
 if not exists(select 1 from public.sera_market_listings where id=(select listing_id from qa_ids) and status='active') then raise exception 'Active listing not discoverable';end if;
 if not exists(select 1 from storage.objects where bucket_id='sera-market-private') then raise exception 'Approved cover missing';end if;
 begin insert into storage.objects(bucket_id,name) select 'sera-market-private',other_id::text||'/'||listing_id::text||'/cover.jpg' from qa_ids;raise exception 'Outsider upload allowed';exception when insufficient_privilege then null;end;
 insert into public.sera_market_reports(listing_id,reason,details) select listing_id,'misleading','QA only' from qa_ids;
 insert into public.sera_market_threads(listing_id,seller_id,listing_title) select listing_id,owner_id,'QA desk' from qa_ids;
 begin insert into public.sera_market_threads(listing_id,seller_id,listing_title) select listing_id,moderator_id,'QA desk' from qa_ids;raise exception 'Spoofed seller allowed';exception when insufficient_privilege then null;end;
 insert into public.sera_market_messages(thread_id,body) select id,'Buyer question' from public.sera_market_threads;
 if not exists(select 1 from public.sera_market_messages where body='Buyer question' and sender_id=(select other_id from qa_ids)) then raise exception 'Buyer message missing';end if;
 insert into public.sera_market_saved(listing_id) select listing_id from qa_ids;
 if not exists(select 1 from public.sera_market_saved where listing_id=(select listing_id from qa_ids)) then raise exception 'Saved listing missing';end if;
 begin insert into public.sera_market_saved(listing_id) select listing_id from qa_ids;raise exception 'Duplicate favorite allowed';exception when unique_violation then null;end;
 begin insert into public.sera_market_saved(member_id,listing_id) select owner_id,listing_id from qa_ids;raise exception 'Favorite member spoof allowed';exception when insufficient_privilege then null;end;
 begin insert into public.sera_market_reports(listing_id,reason) select listing_id,'fraud' from qa_ids;raise exception 'Duplicate report allowed';exception when unique_violation then null;end;
 begin perform * from public.sera_market_reports;raise exception 'Reports leaked';exception when insufficient_privilege then null;end;
 begin perform * from public.sera_market_review_log;raise exception 'Review audit leaked';exception when insufficient_privilege then null;end;
 update public.sera_market_listings set status='closed' where id=(select listing_id from qa_ids);get diagnostics n=row_count;if n<>0 then raise exception 'Outsider closed active listing';end if;
end$$;
reset role;
update qa_ids set thread_id=(select id from public.sera_market_threads limit 1);
select set_config('request.jwt.claims',json_build_object('sub',(select moderator_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$begin
 if exists(select 1 from public.sera_market_threads) or exists(select 1 from public.sera_market_messages) then raise exception 'Outsider saw marketplace chat';end if;
 begin insert into public.sera_market_messages(thread_id,body) select thread_id,'Spoof message' from qa_ids;raise exception 'Outsider sent message';exception when insufficient_privilege then null;end;
end$qa$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',(select owner_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$begin
 if not exists(select 1 from public.sera_market_messages where body='Buyer question') then raise exception 'Seller cannot read message';end if;
 insert into public.sera_market_messages(thread_id,body) select thread_id,'Seller response' from qa_ids;
 insert into public.professional_blocks(blocker_id,blocked_id) select owner_id,other_id from qa_ids;
 if exists(select 1 from public.sera_market_threads) or exists(select 1 from public.sera_market_messages) then raise exception 'Blocked seller saw thread';end if;
end$qa$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',(select other_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$begin
 if exists(select 1 from public.sera_market_threads) or exists(select 1 from public.sera_market_messages) then raise exception 'Blocked buyer saw thread';end if;
 begin insert into public.sera_market_messages(thread_id,body) select thread_id,'Blocked message' from qa_ids;raise exception 'Blocked buyer sent message';exception when insufficient_privilege then null;end;
end$qa$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',(select owner_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$declare n int;begin
 if exists(select 1 from public.sera_market_saved) then raise exception 'Favorites leaked';end if;
 delete from public.sera_market_saved;get diagnostics n=row_count;if n<>0 then raise exception 'Deleted another member favorite';end if;
 begin insert into public.sera_market_saved(listing_id) select listing_id from qa_ids;raise exception 'Owner saved own listing';exception when insufficient_privilege then null;end;
end$qa$;
do $qa$begin begin insert into public.sera_market_reports(listing_id,reason) select listing_id,'other' from qa_ids;raise exception 'Self-report allowed';exception when insufficient_privilege then null;end;end$qa$;
update public.sera_market_listings set status='closed' where id=(select listing_id from qa_ids);
do $$begin if not exists(select 1 from public.sera_market_listings where id=(select listing_id from qa_ids) and status='closed') then raise exception 'Owner cannot close';end if;end$$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',(select other_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$declare n int;begin
 if not exists(select 1 from public.sera_market_saved where listing_id=(select listing_id from qa_ids)) then raise exception 'Cannot manage closed favorite';end if;
 if exists(select 1 from public.sera_market_listings where id=(select listing_id from qa_ids)) then raise exception 'Closed listing leaked through favorite';end if;
 delete from public.sera_market_saved where listing_id=(select listing_id from qa_ids);get diagnostics n=row_count;if n<>1 then raise exception 'Cannot remove favorite';end if;
end$qa$;
reset role;
-- Verify a confirmed account is required, and daily listing rate limit is enforced.
update auth.users set email_confirmed_at=null where id=(select moderator_id from qa_ids);
select set_config('request.jwt.claims',json_build_object('sub',(select moderator_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$begin
 begin insert into public.sera_market_listings(title,description,category,location,price_etb) values('QA unverified','Fictional listing','product','QA city',100);raise exception 'Unverified seller accepted';exception when insufficient_privilege then null;end;
end$qa$;
reset role;
select set_config('request.jwt.claims',json_build_object('sub',(select owner_id from qa_ids),'role','authenticated')::text,true);
set local role authenticated;
do $qa$begin
 for i in 1..9 loop insert into public.sera_market_listings(title,description,category,location,price_etb) values('QA additional','Fictional listing','product','QA city',100);end loop;
 begin insert into public.sera_market_listings(title,description,category,location,price_etb) values('QA excessive','Fictional listing','product','QA city',100);raise exception 'Listing rate limit bypassed';exception when invalid_parameter_value then null;end;
end$qa$;
reset role;
select set_config('request.jwt.claims','{"role":"anon"}',true);
set local role anon;
do $qa$begin if exists(select 1 from storage.objects where bucket_id='sera-market-private') then raise exception 'Anonymous cover leaked';end if;end$qa$;
do $qa$begin begin perform * from public.sera_market_listings;raise exception 'Anonymous access';exception when insufficient_privilege then null;end;end$qa$;
reset role;
select 'PASS: marketplace ownership, moderation audit, cover isolation, reports and private favorites';
rollback;
