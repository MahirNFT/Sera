-- Sera profile pins: at most three published, owned original posts per member.
alter table public.posts add column if not exists pinned_at timestamptz;

create index if not exists sera_profile_pins_visible_idx
  on public.posts (author_id, pinned_at desc)
  where pinned_at is not null and deleted_at is null and status = 'published';

create or replace function private.sera_post_pin_guard()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  -- A post removed from the public profile never keeps its pin.
  if new.deleted_at is not null or new.status <> 'published' then
    new.pinned_at := null;
    return new;
  end if;
  if new.pinned_at is distinct from old.pinned_at and new.pinned_at is not null then
    if new.repost_of is not null then
      raise exception 'Only original posts can be pinned to a profile';
    end if;
    -- Serialize all pin operations for this author, even across devices.
    perform pg_catalog.pg_advisory_xact_lock(
      pg_catalog.hashtextextended(new.author_id::text, 61936)
    );
    if (
      select count(*) from public.posts p
      where p.author_id = new.author_id
        and p.id <> new.id
        and p.status = 'published'
        and p.deleted_at is null
        and p.pinned_at is not null
    ) >= 3 then
      raise exception 'You can pin up to three posts. Unpin one first.';
    end if;
  end if;
  return new;
end; $$;

revoke all on function private.sera_post_pin_guard() from public, anon, authenticated;
drop trigger if exists sera_post_pin_guard on public.posts;
create trigger sera_post_pin_guard before update of pinned_at, status, deleted_at
on public.posts for each row execute function private.sera_post_pin_guard();

create or replace function public.sera_set_profile_pin(p_id uuid, p_pinned boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare p public.posts%rowtype;
begin
  if auth.uid() is null or not private.account_verified() then
    raise exception 'Verified account required';
  end if;
  if p_pinned is null then raise exception 'Invalid pin state'; end if;
  select * into p from public.posts
    where id = p_id and author_id = auth.uid()
    for update;
  if not found or p.status <> 'published' or p.deleted_at is not null
     or p.repost_of is not null then
    raise exception 'Only your published original posts can be pinned';
  end if;
  if (p.pinned_at is not null) = p_pinned then return; end if;
  update public.posts
    set pinned_at = case when p_pinned then now() else null end
    where id = p_id and author_id = auth.uid();
end; $$;

revoke all on function public.sera_set_profile_pin(uuid,boolean) from public, anon, authenticated;
grant execute on function public.sera_set_profile_pin(uuid,boolean) to authenticated;
