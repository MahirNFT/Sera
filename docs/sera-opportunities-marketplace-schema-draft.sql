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
 status text not null default 'pending' check (status in ('pending','active','closed','rejected')),
 created_at timestamptz not null default now()
);
alter table public.sera_market_listings enable row level security;
revoke all on public.sera_market_listings from public, anon, authenticated;
grant select on public.sera_market_listings to authenticated;
create policy market_read_active_or_owned on public.sera_market_listings
 for select to authenticated using (status='active' or owner_id=(select auth.uid()));
create index sera_market_active_recent on public.sera_market_listings (created_at desc) where status='active';
grant insert (id,title,description,category,location,price_etb) on public.sera_market_listings to authenticated;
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
commit;
