-- STAGING SCHEMA DRAFT ONLY. Not a migration; do not apply to production.
-- Authenticated sellers can submit pending listings and close their own listings only.
begin;
create table public.sera_market_listings (
 id uuid primary key default gen_random_uuid(),
 owner_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
 title text not null check (char_length(btrim(title)) between 3 and 160),
 description text not null check (char_length(btrim(description)) between 3 and 4000),
 category text not null check (category in ('product','service','digital')),
 location text not null check (char_length(btrim(location)) between 2 and 160),
 price_etb bigint not null check (price_etb between 0 and 1000000000),
 photo_expected boolean not null default false,
 status text not null default 'pending' check (status in ('pending','active','closed','rejected')),
 created_at timestamptz not null default now()
);
alter table public.sera_market_listings enable row level security;
revoke all on public.sera_market_listings from public, anon, authenticated;
grant select on public.sera_market_listings to authenticated;
create policy market_read_active_or_owned on public.sera_market_listings
 for select to authenticated using (status='active' or owner_id=(select auth.uid()));
create index sera_market_active_recent on public.sera_market_listings (created_at desc) where status='active';
grant insert (id,title,description,category,location,price_etb,photo_expected) on public.sera_market_listings to authenticated;
grant update (status) on public.sera_market_listings to authenticated;
create policy market_submit_pending on public.sera_market_listings
 for insert to authenticated with check (owner_id=(select auth.uid()) and status='pending' and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false));
create policy market_owner_close on public.sera_market_listings
 for update to authenticated using (owner_id=(select auth.uid()) and status in ('pending','active'))
 with check (owner_id=(select auth.uid()) and status='closed');
create index sera_market_owner_recent on public.sera_market_listings(owner_id,created_at desc);
-- Only a trusted, audited moderator backend may move pending to active/rejected.
-- No authenticated approval, owner reassignment, delete or payment privileges.
grant select,insert,update,delete on public.sera_market_listings to service_role;
-- Reports: only a real authenticated non-owner may report an active listing.
-- No client can read other reports, amend reports, or impersonate another member.
create table public.sera_market_reports (
 id uuid primary key default gen_random_uuid(),
 listing_id uuid not null references public.sera_market_listings(id) on delete cascade,
 reporter_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
 reason text not null check (reason in ('fraud','prohibited','misleading','abuse','other')),
 details text not null default '' check (char_length(details)<=1000),
 created_at timestamptz not null default now(),
 resolved_at timestamptz,
 resolved_by uuid references auth.users(id) on delete set null,
 resolution text check(resolution in ('dismissed','listing_rejected')),
 unique(listing_id,reporter_id)
);
alter table public.sera_market_reports enable row level security;
revoke all on public.sera_market_reports from public,anon,authenticated;
grant insert(listing_id,reason,details) on public.sera_market_reports to authenticated;
create policy market_report_active_nonowner on public.sera_market_reports
 for insert to authenticated with check (
 reporter_id=(select auth.uid()) and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 and exists (select 1 from public.sera_market_listings l where l.id=listing_id and l.status='active' and l.owner_id<>(select auth.uid()))
 );
grant select,update(resolved_at,resolved_by,resolution) on public.sera_market_reports to service_role;
create index sera_market_reports_recent on public.sera_market_reports(listing_id,created_at desc);

-- Audit log for the trusted server's moderation transaction. No member access.
create table public.sera_market_review_log (
 id uuid primary key default gen_random_uuid(),
 listing_id uuid not null references public.sera_market_listings(id) on delete restrict,
 moderator_id uuid not null references auth.users(id) on delete restrict,
 old_status text not null check(old_status in ('pending','active')),
 new_status text not null check(new_status in ('active','rejected')),
 reason text not null check(char_length(btrim(reason)) between 3 and 1000),
 created_at timestamptz not null default now()
);
alter table public.sera_market_review_log enable row level security;
revoke all on public.sera_market_review_log from public,anon,authenticated,service_role;
grant select,insert on public.sera_market_review_log to service_role;
create index sera_market_review_recent on public.sera_market_review_log(listing_id,created_at desc);

-- Invoker function, executable exclusively by the trusted server role.
-- Server must verify the moderator's identity/authorization before calling.
-- Status update and review record are atomic; row lock prevents concurrent decisions.
create function public.sera_market_review(p_id uuid,p_moderator uuid,p_decision text,p_reason text)
 returns uuid language plpgsql security invoker set search_path='' as $review$
declare previous text; listing_owner uuid; needs_photo boolean; review_id uuid;
begin
 if p_moderator is null or p_decision is null or p_decision not in ('active','rejected')
    or p_reason is null or char_length(btrim(p_reason)) not between 3 and 1000 then
   raise exception 'Invalid moderation decision' using errcode='22023';
 end if;
 select status,owner_id,photo_expected into previous,listing_owner,needs_photo from public.sera_market_listings where id=p_id for update;
 if not found or previous not in ('pending','active') or (previous='active' and p_decision='active') then
   raise exception 'Listing cannot be reviewed in its current state' using errcode='22023';
 end if;
 if p_decision='active' and needs_photo and not exists (select 1 from storage.objects o where o.bucket_id='sera-market-private' and o.name=listing_owner::text||'/'||p_id::text||'/cover.jpg') then
   raise exception 'Listing cover image is missing' using errcode='22023';
 end if;
 if listing_owner=p_moderator then raise exception 'Cannot review own listing' using errcode='42501'; end if;
 update public.sera_market_listings set status=p_decision where id=p_id;
 insert into public.sera_market_review_log(listing_id,moderator_id,old_status,new_status,reason)
 values(p_id,p_moderator,previous,p_decision,btrim(p_reason)) returning id into review_id;
 if p_decision='rejected' then update public.sera_market_reports set resolved_at=now(),resolved_by=p_moderator,resolution='listing_rejected' where listing_id=p_id and resolved_at is null;end if;
 return review_id;
end;
$review$;
revoke all on function public.sera_market_review(uuid,uuid,text,text) from public,anon,authenticated;
grant execute on function public.sera_market_review(uuid,uuid,text,text) to service_role;
-- Provision bucket sera-market-private through the Storage API, not SQL.
-- Private, max 2 MiB, allowed MIME image/jpeg. Exactly one immutable cover per listing.
-- Restrictive policies prevent unrelated permissive storage policies from opening this bucket.
create policy market_cover_read_guard on storage.objects as restrictive for select to authenticated
 using (bucket_id <> 'sera-market-private' or exists (
   select 1 from public.sera_market_listings l where l.photo_expected
   and name=l.owner_id::text||'/'||l.id::text||'/cover.jpg'
   and (l.owner_id=(select auth.uid()) or l.status='active')
   and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 ));
create policy market_cover_read on storage.objects for select to authenticated
 using (bucket_id='sera-market-private' and exists (
   select 1 from public.sera_market_listings l where l.photo_expected
   and name=l.owner_id::text||'/'||l.id::text||'/cover.jpg'
   and (l.owner_id=(select auth.uid()) or l.status='active')
   and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 ));
create policy market_cover_insert_guard on storage.objects as restrictive for insert to authenticated
 with check (bucket_id <> 'sera-market-private' or exists (
   select 1 from public.sera_market_listings l where l.photo_expected and l.status='pending'
   and l.owner_id=(select auth.uid()) and name=l.owner_id::text||'/'||l.id::text||'/cover.jpg'
   and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 ));
create policy market_cover_insert on storage.objects for insert to authenticated
 with check (bucket_id='sera-market-private' and exists (
   select 1 from public.sera_market_listings l where l.photo_expected and l.status='pending'
   and l.owner_id=(select auth.uid()) and name=l.owner_id::text||'/'||l.id::text||'/cover.jpg'
   and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 ));
create policy market_cover_no_client_update on storage.objects as restrictive for update to authenticated
 using (bucket_id <> 'sera-market-private') with check (bucket_id <> 'sera-market-private');
create policy market_cover_no_client_delete on storage.objects as restrictive for delete to authenticated
 using (bucket_id <> 'sera-market-private');
create policy market_cover_no_anon on storage.objects as restrictive for all to anon
 using (bucket_id <> 'sera-market-private') with check (bucket_id <> 'sera-market-private');
-- Favorites are private and account-scoped; duplicate saves are idempotent.
create table public.sera_market_saved (
 member_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
 listing_id uuid not null references public.sera_market_listings(id) on delete cascade,
 created_at timestamptz not null default now(),
 primary key(member_id,listing_id)
);
alter table public.sera_market_saved enable row level security;
revoke all on public.sera_market_saved from public,anon,authenticated;
grant select,delete on public.sera_market_saved to authenticated;
grant insert(listing_id) on public.sera_market_saved to authenticated;
create policy market_saved_read on public.sera_market_saved for select to authenticated
 using(member_id=(select auth.uid()) and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false));
create policy market_saved_insert on public.sera_market_saved for insert to authenticated
 with check(member_id=(select auth.uid()) and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
   and exists(select 1 from public.sera_market_listings l where l.id=listing_id and l.status='active' and l.owner_id<>(select auth.uid())));
create policy market_saved_remove on public.sera_market_saved for delete to authenticated
 using(member_id=(select auth.uid()) and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false));
create index market_saved_recent on public.sera_market_saved(member_id,created_at desc);
-- Separate listing-scoped conversations: do not relax the professional inbox rules.
create table public.sera_market_threads (
 id uuid primary key default gen_random_uuid(),
 listing_id uuid not null references public.sera_market_listings(id) on delete cascade,
 buyer_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
 seller_id uuid not null references auth.users(id) on delete cascade,
 listing_title text not null check(char_length(btrim(listing_title)) between 3 and 160),
 created_at timestamptz not null default now(),
 unique(listing_id,buyer_id),
 check(buyer_id<>seller_id)
);
alter table public.sera_market_threads enable row level security;
revoke all on public.sera_market_threads from public,anon,authenticated;
grant select on public.sera_market_threads to authenticated;
grant insert(listing_id,seller_id,listing_title) on public.sera_market_threads to authenticated;
create policy market_thread_read on public.sera_market_threads for select to authenticated using (
 (buyer_id=(select auth.uid()) or seller_id=(select auth.uid()))
 and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 and not exists(select 1 from public.professional_blocks b where
 (b.blocker_id=buyer_id and b.blocked_id=seller_id) or (b.blocker_id=seller_id and b.blocked_id=buyer_id))
);
create policy market_thread_start on public.sera_market_threads for insert to authenticated with check (
 buyer_id=(select auth.uid()) and buyer_id<>seller_id
 and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 and exists(select 1 from public.sera_market_listings l where l.id=listing_id and l.status='active'
   and l.owner_id=seller_id and l.title=listing_title)
 and not exists(select 1 from public.professional_blocks b where
 (b.blocker_id=buyer_id and b.blocked_id=seller_id) or (b.blocker_id=seller_id and b.blocked_id=buyer_id))
);
create index market_thread_buyer on public.sera_market_threads(buyer_id,created_at desc);
create index market_thread_seller on public.sera_market_threads(seller_id,created_at desc);

create table public.sera_market_messages (
 id uuid primary key default gen_random_uuid(),
 thread_id uuid not null references public.sera_market_threads(id) on delete cascade,
 sender_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
 body text not null check(char_length(btrim(body)) between 1 and 4000),
 created_at timestamptz not null default now()
);
alter table public.sera_market_messages enable row level security;
revoke all on public.sera_market_messages from public,anon,authenticated;
grant select on public.sera_market_messages to authenticated;
grant insert(id,thread_id,body) on public.sera_market_messages to authenticated;
-- Thread RLS carries participant and reciprocal-block checks into message access.
create policy market_message_read on public.sera_market_messages for select to authenticated using (
 exists(select 1 from public.sera_market_threads t where t.id=thread_id)
);
create policy market_message_send on public.sera_market_messages for insert to authenticated with check (
 sender_id=(select auth.uid()) and not coalesce((auth.jwt()->>'is_anonymous')::boolean,false)
 and exists(select 1 from public.sera_market_threads t where t.id=thread_id)
);
create index market_message_thread_recent on public.sera_market_messages(thread_id,created_at desc,id);
-- Abuse prevention: verified accounts, per-account serialized rate checks.
create function private.sera_market_guard() returns trigger language plpgsql security definer set search_path='' as $guard$
declare u uuid:=auth.uid(); n bigint;
begin
 if u is null or not exists(select 1 from auth.users where id=u and email_confirmed_at is not null) then raise exception 'Verified account required' using errcode='42501';end if;
 perform pg_advisory_xact_lock(hashtextextended(u::text,972));
 if tg_table_name='sera_market_listings' then
  if new.owner_id<>u then raise exception 'Owner mismatch' using errcode='42501';end if;
  select count(*) into n from public.sera_market_listings where owner_id=u and created_at>now()-interval '1 day';
  if n>=10 then raise exception 'Daily listing limit' using errcode='22023';end if;
 elsif tg_table_name='sera_market_reports' then
  if new.reporter_id<>u then raise exception 'Reporter mismatch' using errcode='42501';end if;
  select count(*) into n from public.sera_market_reports where reporter_id=u and created_at>now()-interval '1 day';
  if n>=20 then raise exception 'Daily report limit' using errcode='22023';end if;
 elsif tg_table_name='sera_market_threads' then
  if new.buyer_id<>u then raise exception 'Buyer mismatch' using errcode='42501';end if;
  select count(*) into n from public.sera_market_threads where buyer_id=u and created_at>now()-interval '1 day';
  if n>=20 then raise exception 'Daily conversation limit' using errcode='22023';end if;
 elsif tg_table_name='sera_market_messages' then
  if new.sender_id<>u then raise exception 'Sender mismatch' using errcode='42501';end if;
  select count(*) into n from public.sera_market_messages where sender_id=u and created_at>now()-interval '1 hour';
  if n>=60 then raise exception 'Hourly message limit' using errcode='22023';end if;
 end if;
 return new;
end;$guard$;
revoke all on function private.sera_market_guard() from public,anon,authenticated;
create trigger market_listing_guard before insert on public.sera_market_listings for each row execute function private.sera_market_guard();
create trigger market_report_guard before insert on public.sera_market_reports for each row execute function private.sera_market_guard();
create trigger market_thread_guard before insert on public.sera_market_threads for each row execute function private.sera_market_guard();
create trigger market_message_guard before insert on public.sera_market_messages for each row execute function private.sera_market_guard();
create index market_message_sender_recent on public.sera_market_messages(sender_id,created_at desc);
create index market_reporter_recent on public.sera_market_reports(reporter_id,created_at desc);
-- Resolve reports without changing listing status; preserve audit on each report.
create function public.sera_market_dismiss_report(p_report uuid,p_moderator uuid) returns void language plpgsql security invoker set search_path='' as $dismiss$
begin
 update public.sera_market_reports r set resolved_at=now(),resolved_by=p_moderator,resolution='dismissed'
 where r.id=p_report and r.resolved_at is null and p_moderator is not null
 and exists(select 1 from public.sera_market_listings l where l.id=r.listing_id and l.owner_id<>p_moderator)
 and r.reporter_id<>p_moderator;
 if not found then raise exception 'Report unavailable' using errcode='22023';end if;
end;$dismiss$;
revoke all on function public.sera_market_dismiss_report(uuid,uuid) from public,anon,authenticated;
grant execute on function public.sera_market_dismiss_report(uuid,uuid) to service_role;
commit;
