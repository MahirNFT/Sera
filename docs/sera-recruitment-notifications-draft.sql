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
commit;
