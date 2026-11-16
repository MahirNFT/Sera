-- Minimal disposable fixture matching the relevant hosted notification constraints.
create role anon nologin;
create role authenticated nologin;
create role service_role nologin bypassrls;
create schema auth;
create schema private;
create function auth.uid() returns uuid language sql stable as $qa$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$qa$;
grant usage on schema auth to authenticated,anon;
create table public.jobs(id uuid primary key,employer_id uuid not null);
create table public.applications(id uuid primary key,job_id uuid not null references public.jobs(id),candidate_id uuid not null,stage text not null default 'applied');
create table public.sera_interviews(id uuid primary key,application_id uuid not null references public.applications(id),status text not null default 'pending');
create table public.professional_blocks(blocker_id uuid not null,blocked_id uuid not null,primary key(blocker_id,blocked_id));
alter table public.professional_blocks enable row level security;
grant select on public.professional_blocks to authenticated;
create policy block_read on public.professional_blocks for select to authenticated using(blocker_id=auth.uid() or blocked_id=auth.uid());
create table public.professional_notifications(
 id uuid primary key default gen_random_uuid(),recipient_id uuid not null,actor_id uuid not null,
 kind text not null,post_id uuid,job_id uuid,space_id uuid,conversation_id uuid,source_event_id uuid,
 created_at timestamptz not null default now(),read_at timestamptz,
 constraint no_self_notification check(recipient_id<>actor_id),
 constraint professional_notifications_kind_check check(kind in ('like','comment','share','follow','connection_request','connection_accepted','repost','reply','job_match','space_message','missed_call')),
 constraint professional_notifications_job_target check((kind='job_match')=(job_id is not null) and (kind<>'job_match' or post_id is null)),
 constraint sera_notification_activity_target check((kind='space_message')=(space_id is not null) and (kind='missed_call')=(conversation_id is not null) and (kind in ('space_message','missed_call'))=(source_event_id is not null))
);
create unique index notification_event_once on public.professional_notifications(recipient_id,kind,source_event_id) where source_event_id is not null;
alter table public.professional_notifications enable row level security;
grant select,update(read_at) on public.professional_notifications to authenticated;
create policy recipient_read on public.professional_notifications for select to authenticated using(recipient_id=auth.uid());
create policy recipient_mark on public.professional_notifications for update to authenticated using(recipient_id=auth.uid()) with check(recipient_id=auth.uid() and read_at is not null);

create table public.professional_push_devices(id uuid primary key,user_id uuid not null,platform text not null,enabled boolean not null default true);
