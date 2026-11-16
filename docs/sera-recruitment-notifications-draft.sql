-- STAGING ONLY: verified against live constraint metadata, not deployed.
-- Preserve all existing notification types and their target requirements.
begin;
alter table public.professional_notifications drop constraint professional_notifications_kind_check;
alter table public.professional_notifications add constraint professional_notifications_kind_check check(kind in ('like','comment','share','follow','connection_request','connection_accepted','repost','reply','job_match','space_message','missed_call','application_received','application_screened','application_interview','application_offer','application_rejected','application_withdrawn','interview_invited','interview_accepted','interview_declined','interview_cancelled','interview_completed'));
alter table public.professional_notifications drop constraint professional_notifications_job_target;
alter table public.professional_notifications add constraint professional_notifications_job_target check(
 (kind in ('job_match','application_received','application_screened','application_interview','application_offer','application_rejected','application_withdrawn','interview_invited','interview_accepted','interview_declined','interview_cancelled','interview_completed'))=(job_id is not null)
 and (kind not in ('job_match','application_received','application_screened','application_interview','application_offer','application_rejected','application_withdrawn','interview_invited','interview_accepted','interview_declined','interview_cancelled','interview_completed') or post_id is null));
alter table public.professional_notifications drop constraint sera_notification_activity_target;
alter table public.professional_notifications add constraint sera_notification_activity_target check(
 (kind='space_message')=(space_id is not null) and (kind='missed_call')=(conversation_id is not null)
 and (kind in ('space_message','missed_call','application_received','application_screened','application_interview','application_offer','application_rejected','application_withdrawn','interview_invited','interview_accepted','interview_declined','interview_cancelled','interview_completed'))=(source_event_id is not null));
-- Recipient RLS remains intact; recruitment alerts additionally respect reciprocal blocks.
create policy recruitment_notifications_block_guard on public.professional_notifications as restrictive for select to authenticated
 using(kind not in ('application_received','application_screened','application_interview','application_offer','application_rejected','application_withdrawn','interview_invited','interview_accepted','interview_declined','interview_cancelled','interview_completed') or not exists(select 1 from public.professional_blocks b
 where (b.blocker_id=recipient_id and b.blocked_id=actor_id) or (b.blocker_id=actor_id and b.blocked_id=recipient_id)));

create function private.sera_notify_application_event() returns trigger language plpgsql security definer set search_path='' as $notify$
declare employer uuid; recipient uuid; actor uuid; event text;
begin
 select j.employer_id into employer from public.jobs j where j.id=new.job_id;
 if employer is null or employer=new.candidate_id then return new;end if;
 if tg_op='INSERT' then
   event:='application_received';recipient:=employer;actor:=new.candidate_id;
 elsif new.stage is distinct from old.stage then
   event:=case new.stage when 'screened' then 'application_screened' when 'interview' then 'application_interview' when 'offer' then 'application_offer' when 'rejected' then 'application_rejected' when 'withdrawn' then 'application_withdrawn' else null end;
   if new.stage='withdrawn' then recipient:=employer;actor:=new.candidate_id;else recipient:=new.candidate_id;actor:=employer;end if;
 else return new;end if;
 if event is not null and not exists(select 1 from public.professional_blocks b where (b.blocker_id=recipient and b.blocked_id=actor) or (b.blocker_id=actor and b.blocked_id=recipient)) then
   insert into public.professional_notifications(recipient_id,actor_id,kind,job_id,source_event_id)
   values(recipient,actor,event,new.job_id,new.id) on conflict do nothing;
 end if;
 return new;
end;$notify$;
revoke all on function private.sera_notify_application_event() from public,anon,authenticated;
create trigger sera_notify_application_event after insert or update of stage on public.applications for each row execute function private.sera_notify_application_event();

create function private.sera_notify_interview_event() returns trigger language plpgsql security definer set search_path='' as $notify$
declare employer uuid; candidate uuid; job uuid; recipient uuid; actor uuid; event text;
begin
 select j.employer_id,a.candidate_id,j.id into employer,candidate,job from public.applications a join public.jobs j on j.id=a.job_id where a.id=new.application_id and a.stage<>'withdrawn';
 if employer is null or employer=candidate then return new;end if;
 if tg_op='INSERT' then
   if new.status<>'pending' then return new;end if;
   event:='interview_invited';recipient:=candidate;actor:=employer;
 elsif new.status is distinct from old.status then
   event:=case new.status when 'accepted' then 'interview_accepted' when 'declined' then 'interview_declined' when 'cancelled' then 'interview_cancelled' when 'completed' then 'interview_completed' else null end;
   if new.status in ('accepted','declined') then recipient:=employer;actor:=candidate;else recipient:=candidate;actor:=employer;end if;
 else return new;end if;
 if event is not null and not exists(select 1 from public.professional_blocks b where (b.blocker_id=recipient and b.blocked_id=actor) or (b.blocker_id=actor and b.blocked_id=recipient)) then
   insert into public.professional_notifications(recipient_id,actor_id,kind,job_id,source_event_id)
   values(recipient,actor,event,job,new.id) on conflict do nothing;
 end if;
 return new;
end;$notify$;
revoke all on function private.sera_notify_interview_event() from public,anon,authenticated;
create trigger sera_notify_interview_event after insert or update of status on public.sera_interviews for each row execute function private.sera_notify_interview_event();
-- Per-device durable delivery, created transactionally with each recruitment notice.
create table public.sera_recruitment_push_jobs(
 notification_id uuid not null references public.professional_notifications(id) on delete cascade,
 device_id uuid not null references public.professional_push_devices(id) on delete cascade,
 recipient_id uuid not null, state text not null default 'pending' check(state in ('pending','leased','accepted','skipped','failed')),
 attempts integer not null default 0, next_attempt_at timestamptz not null default now(),
 lease_id uuid, lease_until timestamptz, created_at timestamptz not null default now(),
 primary key(notification_id,device_id)
);
alter table public.sera_recruitment_push_jobs enable row level security;
revoke all on public.sera_recruitment_push_jobs from public,anon,authenticated;
grant select,insert,update,delete on public.sera_recruitment_push_jobs to service_role;
create index recruitment_push_due on public.sera_recruitment_push_jobs(next_attempt_at) where state in ('pending','leased');
create function private.sera_queue_recruitment_push() returns trigger language plpgsql security definer set search_path='' as $queue$
begin
 if new.kind in ('application_received','application_screened','application_interview','application_offer','application_rejected','application_withdrawn','interview_invited','interview_accepted','interview_declined','interview_cancelled','interview_completed') then
  insert into public.sera_recruitment_push_jobs(notification_id,device_id,recipient_id)
  select new.id,d.id,new.recipient_id from public.professional_push_devices d
  where d.user_id=new.recipient_id and d.enabled and d.platform='android'
  on conflict do nothing;
 end if;
 return new;
end;$queue$;
revoke all on function private.sera_queue_recruitment_push() from public,anon,authenticated;
create trigger sera_queue_recruitment_push after insert on public.professional_notifications for each row execute function private.sera_queue_recruitment_push();
create function public.sera_claim_recruitment_pushes() returns table(notification_id uuid,device_id uuid,recipient_id uuid,lease_id uuid) language plpgsql security invoker set search_path='' as $claim$
begin
 update public.sera_recruitment_push_jobs j set state='failed',lease_id=null,lease_until=null
 where j.state in ('pending','leased') and (j.created_at<now()-interval '1 day' or (j.attempts>=5 and (j.state='pending' or j.lease_until<=now())));
 return query with due as (
 select j.notification_id,j.device_id from public.sera_recruitment_push_jobs j
 where j.attempts<5 and j.created_at>now()-interval '1 day' and
 ((j.state='pending' and j.next_attempt_at<=now()) or (j.state='leased' and j.lease_until<=now()))
 order by j.next_attempt_at,j.notification_id,j.device_id limit 8 for update skip locked
 ), claimed as (
 update public.sera_recruitment_push_jobs j set state='leased',attempts=j.attempts+1,lease_id=gen_random_uuid(),lease_until=now()+interval '2 minutes'
 from due where j.notification_id=due.notification_id and j.device_id=due.device_id
 returning j.notification_id,j.device_id,j.recipient_id,j.lease_id
 ) select c.notification_id,c.device_id,c.recipient_id,c.lease_id from claimed c;
end;$claim$;
create function public.sera_finish_recruitment_push(p_notification uuid,p_device uuid,p_lease uuid,p_result text) returns void language plpgsql security invoker set search_path='' as $finish$
begin
 if p_result not in ('accepted','skipped','retry') then raise exception 'Invalid delivery result';end if;
 update public.sera_recruitment_push_jobs j set state=case when p_result='retry' and j.attempts>=5 then 'failed' when p_result='retry' then 'pending' else p_result end,
 next_attempt_at=now()+make_interval(mins=>least(30,2*j.attempts)),lease_id=null,lease_until=null
 where j.notification_id=p_notification and j.device_id=p_device and j.lease_id=p_lease and j.state='leased';
end;$finish$;
revoke all on function public.sera_claim_recruitment_pushes(),public.sera_finish_recruitment_push(uuid,uuid,uuid,text) from public,anon,authenticated;
grant execute on function public.sera_claim_recruitment_pushes(),public.sera_finish_recruitment_push(uuid,uuid,uuid,text) to service_role;
commit;
