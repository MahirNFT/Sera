begin;
create temp table qa_ids(employer uuid,candidate uuid,outsider uuid,job uuid,app uuid,interview uuid);
insert into qa_ids values(gen_random_uuid(),gen_random_uuid(),gen_random_uuid(),gen_random_uuid(),gen_random_uuid(),gen_random_uuid());
grant select on qa_ids to authenticated,anon,service_role;
insert into public.professional_push_devices select gen_random_uuid(),employer,'android',true from qa_ids union all select gen_random_uuid(),candidate,'android',true from qa_ids;
insert into public.jobs select job,employer from qa_ids;
insert into public.applications(id,job_id,candidate_id) select app,job,candidate from qa_ids;
update public.applications set stage='screened';
update public.applications set stage='screened';
update public.applications set stage='interview';
insert into public.sera_interviews(id,application_id) select interview,app from qa_ids;
update public.sera_interviews set status='accepted';
update public.applications set stage='offer';
do $qa$begin
 if (select count(*) from public.professional_notifications)<>6 then raise exception 'Incorrect event count';end if;
 if not exists(select 1 from public.professional_notifications n,qa_ids q where n.kind='application_received' and n.recipient_id=q.employer and n.actor_id=q.candidate and n.source_event_id=q.app) then raise exception 'Missing employer application event';end if;
 if not exists(select 1 from public.professional_notifications n,qa_ids q where n.kind='interview_invited' and n.recipient_id=q.candidate and n.source_event_id=q.interview) then raise exception 'Missing interview invitation';end if;
 if not exists(select 1 from public.professional_notifications n,qa_ids q where n.kind='interview_accepted' and n.recipient_id=q.employer and n.actor_id=q.candidate) then raise exception 'Missing interview response';end if;
end$qa$;
select set_config('request.jwt.claim.sub',(select candidate::text from qa_ids),true);
set local role authenticated;
do $qa$begin
 if (select count(*) from public.professional_notifications)<>4 then raise exception 'Candidate recipient isolation failed';end if;
 begin insert into public.professional_notifications(recipient_id,actor_id,kind,job_id,source_event_id) select candidate,employer,'application_offer',job,app from qa_ids;raise exception 'Client inserted notification';exception when insufficient_privilege then null;end;
 update public.professional_notifications set read_at=now();
end$qa$;
reset role;
select set_config('request.jwt.claim.sub',(select outsider::text from qa_ids),true);
set local role authenticated;
do $qa$begin if exists(select 1 from public.professional_notifications) then raise exception 'Outsider saw recruitment notifications';end if;end$qa$;
reset role;
insert into public.professional_blocks select employer,candidate from qa_ids;
update public.applications set stage='rejected';
select set_config('request.jwt.claim.sub',(select candidate::text from qa_ids),true);
set local role authenticated;
do $qa$begin if exists(select 1 from public.professional_notifications) then raise exception 'Blocked candidate saw notifications';end if;end$qa$;
reset role;
select set_config('request.jwt.claim.sub',(select employer::text from qa_ids),true);
set local role authenticated;
do $qa$begin if exists(select 1 from public.professional_notifications) then raise exception 'Blocked employer saw notifications';end if;end$qa$;
reset role;
do $qa$begin if exists(select 1 from public.professional_notifications where kind='application_rejected') then raise exception 'Blocked event emitted';end if;end$qa$;
delete from public.professional_blocks;
update public.applications set stage='withdrawn';
do $qa$begin if not exists(select 1 from public.professional_notifications n,qa_ids q where n.kind='application_withdrawn' and n.recipient_id=q.employer) then raise exception 'Missing withdrawal event';end if;end$qa$;
-- Existing notification kinds and target constraints must still work.
insert into public.professional_notifications(recipient_id,actor_id,kind,job_id) select candidate,employer,'job_match',job from qa_ids;
insert into public.professional_notifications(recipient_id,actor_id,kind,post_id) select candidate,employer,'like',gen_random_uuid() from qa_ids;
do $qa$begin
 if (select count(*) from public.sera_recruitment_push_jobs)<>7 then raise exception 'Queue event count mismatch';end if;
end$qa$;
set local role authenticated;
do $qa$begin
 begin perform * from public.sera_claim_recruitment_pushes();raise exception 'Client claimed push';exception when insufficient_privilege then null;end;
end$qa$;
reset role;
set local role service_role;
create temp table claimed as select * from public.sera_claim_recruitment_pushes();
do $qa$begin
 if (select count(*) from claimed)<>7 then raise exception 'Queue claim count mismatch';end if;
 if exists(select 1 from public.sera_claim_recruitment_pushes()) then raise exception 'Double claim';end if;
end$qa$;
select public.sera_finish_recruitment_push(notification_id,device_id,lease_id,'accepted') from claimed;
reset role;
select 'PASS: recruitment event routing, duplicate suppression, recipient isolation and block guard';
rollback;
