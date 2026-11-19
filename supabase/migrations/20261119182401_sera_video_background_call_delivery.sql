-- Deliver video-call invitations through the same short-lived, authenticated push path as voice calls.
-- The client still fetches private signaling only after opening and authenticating in Sera.

create or replace function sera_call_private.video_premium(u uuid)
returns boolean
language sql
stable
security definer
set search_path=''
as $$
 select (select count(*) from auth.users) < 10000
   or exists(
     select 1 from sera_call_private.video_entitlements
     where member_id=u and valid_until>now()
   );
$$;

create or replace function sera_call_private.video_access(p_conversation uuid)
returns jsonb
language plpgsql
stable
security definer
set search_path=''
as $$
declare u uuid:=auth.uid(); v uuid; is_enabled boolean;
begin
 select case when member_a=u then member_b else member_a end
   into v
   from public.professional_conversations
   where id=p_conversation and u in(member_a,member_b);

 is_enabled:=sera_call_private.allowed(u,v)
   and exists(select 1 from sera_call_private.settings s where s.id and s.enabled and s.video_enabled);

 return jsonb_build_object(
   'enabled',is_enabled,
   'premium',is_enabled and sera_call_private.video_premium(u),
   'peer_ready',is_enabled and (
     exists(select 1 from sera_call_private.video_clients where member_id=v and seen_at>now()-interval '60 seconds')
     or exists(select 1 from public.professional_push_devices where user_id=v and enabled)
   )
 );
end;
$$;

create or replace function sera_call_private.start_video(p_conversation uuid,p_id uuid,p_offer text,p_quality text)
returns jsonb
language plpgsql
security definer
set search_path=''
as $$
declare u uuid:=auth.uid(); v uuid; r sera_call_private.sessions%rowtype;
begin
 select case when member_a=u then member_b else member_a end
   into v
   from public.professional_conversations
   where id=p_conversation and u in(member_a,member_b);

 if not sera_call_private.allowed(u,v) then raise exception 'Voice calling is unavailable'; end if;
 if not exists(select 1 from sera_call_private.settings where id and enabled and video_enabled) then
   raise exception 'Video calling is unavailable';
 end if;
 if p_quality is null or p_quality not in ('standard','hd','super_hd')
   or (p_quality<>'standard' and not sera_call_private.video_premium(u)) then
   raise exception 'Video subscription required';
 end if;
 if p_id is null or not sera_call_private.valid_media_sdp(p_offer,'video') then raise exception 'Invalid video offer'; end if;

 perform pg_advisory_xact_lock(hashtextextended(least(u,v)::text,20261113));
 perform pg_advisory_xact_lock(hashtextextended(greatest(u,v)::text,20261113));
 perform sera_call_private.expire(u);
 perform sera_call_private.expire(v);

 select * into r from sera_call_private.sessions where id=p_id and caller=u and conversation_id=p_conversation;
 if found then
   if r.media_mode<>'video' or r.caller_video_quality<>p_quality then raise exception 'Call ID conflict'; end if;
   return to_jsonb(r);
 end if;

 if exists(select 1 from sera_call_private.sessions where state in ('ringing','accepted') and (caller in(u,v) or callee in(u,v))) then
   raise exception 'Already in a call';
 end if;
 if (select count(*) from sera_call_private.sessions where caller=u and created_at>now()-interval '1 minute')>=4 then
   raise exception 'Too many call attempts';
 end if;

 insert into sera_call_private.sessions(
   id,conversation_id,caller,callee,state,offer,expires_at,media_mode,caller_video_quality,callee_video_quality
 ) values(p_id,p_conversation,u,v,'ringing',p_offer,now()+interval '45 seconds','video',p_quality,'standard')
 returning * into r;
 return to_jsonb(r);
end;
$$;

create or replace function sera_call_private.claim_push(p_id uuid)
returns jsonb
language plpgsql
security definer
set search_path=''
as $$
declare u uuid:=auth.uid(); r sera_call_private.sessions%rowtype;
begin
 select * into r from sera_call_private.sessions
 where id=p_id and caller=u and state='ringing' and expires_at>now()+interval '3 seconds'
 for update;
 if not found or not sera_call_private.allowed(r.caller,r.callee) then return null; end if;
 if r.push_claimed_at is not null then return null; end if;

 update sera_call_private.sessions set push_claimed_at=now() where id=r.id;
 return jsonb_build_object(
   'id',r.id,
   'conversation_id',r.conversation_id,
   'recipient',r.callee,
   'expires_at',r.expires_at,
   'media_mode',r.media_mode
 );
end;
$$;

create or replace function sera_call_private.incoming(p_id uuid)
returns jsonb
language plpgsql
security definer
set search_path=''
as $$
declare u uuid:=auth.uid(); r sera_call_private.sessions%rowtype;
begin
 select * into r from sera_call_private.sessions
 where id=p_id and callee=u and state='ringing' and expires_at>now();
 if not found or not sera_call_private.allowed(r.caller,r.callee) then return null; end if;
 return jsonb_build_object(
   'id',r.id,
   'conversation_id',r.conversation_id,
   'caller',r.caller,
   'expires_at',r.expires_at,
   'media_mode',r.media_mode
 );
end;
$$;
