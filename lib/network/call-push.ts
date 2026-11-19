import "server-only";
import type { SupabaseClient } from "@supabase/supabase-js";
import { notifyProfessionalDevices } from "@/lib/network/push-delivery";
import { validMessageId } from "@/lib/network/message-contract";
/** Claim once using the caller JWT. Never trust a client-supplied recipient or expiry. */
export async function sendIncomingCallPush(db:SupabaseClient,id:string){
  if(!validMessageId(id))return;
  const {data,error}=await db.rpc("sera_call_claim_push",{p_id:id});
  if(error||!data||!validMessageId(data.recipient)||!validMessageId(data.conversation_id)||!validMessageId(data.id)||typeof data.expires_at!=="string"||!(data.media_mode==="voice"||data.media_mode==="video")||Date.parse(data.expires_at)<=Date.now())return;
  const mediaMode=data.media_mode as "voice"|"video";
  await notifyProfessionalDevices(data.recipient,{
    title:mediaMode==="video"?"Incoming Sera video call":"Incoming Sera call",
    body:mediaMode==="video"?"Incoming video call. Open Sera to answer.":"Incoming voice call. Open Sera to answer.",
    url:"/network/messages?thread="+data.conversation_id,
    kind:"voice_call",callId:data.id,recipientId:data.recipient,expiresAt:data.expires_at,mediaMode
  });
}

/** Silent native dismissal after accept, decline or hangup. Database owns recipients and eligibility. */
export async function dismissIncomingCallPush(db:SupabaseClient,id:string){
  if(!validMessageId(id))return;
  const {data,error}=await db.rpc("sera_call_claim_dismissal",{p_id:id});
  if(error||!data||!Array.isArray(data.recipients)||typeof data.expires_at!=="string")return;
  const recipients=(data.recipients as unknown[]).filter((x):x is string=>typeof x==="string"&&validMessageId(x));
  await Promise.all(recipients.map(recipient=>notifyProfessionalDevices(recipient,{title:"Sera",body:"Call invitation closed",url:"/network/messages",kind:"voice_call_dismiss",callId:id,recipientId:recipient,expiresAt:data.expires_at})));
}
