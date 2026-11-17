-- Launch promotion: all supported video quality tiers are free for eligible pilot users.
-- Switch the flag off only after a separately approved premium launch.
alter table sera_call_private.settings add column if not exists video_quality_free boolean not null default true;
create or replace function sera_call_private.video_premium(u uuid) returns boolean language sql stable security definer set search_path='' as $$
 select u is not null and (
   exists(select 1 from sera_call_private.settings s where s.id and s.enabled and s.video_enabled and s.video_quality_free and u=any(s.pilot_members))
   or exists(select 1 from sera_call_private.video_entitlements e where e.member_id=u and e.valid_until>now())
 );
$$;
create or replace function sera_call_private.video_access(p_conversation uuid) returns jsonb language plpgsql stable security definer set search_path='' as $$
declare u uuid:=auth.uid(); v uuid; is_enabled boolean; free_quality boolean;
begin
 select case when member_a=u then member_b else member_a end into v from public.professional_conversations where id=p_conversation and u in(member_a,member_b);
 is_enabled:=sera_call_private.allowed(u,v) and exists(select 1 from sera_call_private.settings s where s.id and s.enabled and s.video_enabled and u=any(s.pilot_members) and v=any(s.pilot_members));
 free_quality:=is_enabled and exists(select 1 from sera_call_private.settings s where s.id and s.video_quality_free);
 return jsonb_build_object('enabled',is_enabled,'premium',is_enabled and sera_call_private.video_premium(u),'quality_free',free_quality,'peer_ready',is_enabled and exists(select 1 from sera_call_private.video_clients where member_id=v and seen_at>now()-interval '60 seconds'));
end;$$;
revoke all on function sera_call_private.video_premium(uuid) from public,anon,authenticated;
revoke all on function sera_call_private.video_access(uuid) from public,anon;
grant execute on function sera_call_private.video_access(uuid) to authenticated;
