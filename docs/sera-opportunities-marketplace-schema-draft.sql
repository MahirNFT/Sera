-- STAGING SCHEMA DRAFT ONLY. Not a migration; do not apply to production.
-- No public writes or payment fields. Approved listings readable by signed-in users.
begin;
create table public.sera_market_listings (
 id uuid primary key default gen_random_uuid(),
 owner_id uuid not null references auth.users(id) on delete cascade,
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
-- Seller submission, report handling and moderator transition RPCs require a
-- separate reviewed authorization design. No authenticated insert/update grants yet.
commit;
