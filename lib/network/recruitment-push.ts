import "server-only";
import {createClient} from "@supabase/supabase-js";
import {sendProfessionalPush} from "@/lib/network/firebase-push";
import {shouldSuppressMessage} from "@/lib/network/message-control-model";

const kinds=new Set(["application_received","application_screened","application_interview","application_offer","application_rejected","application_withdrawn","interview_invited","interview_accepted","interview_declined","interview_cancelled","interview_completed"]);
type Job={notification_id:string;device_id:string;recipient_id:string;lease_id:string};
function adminClient(){
 const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.SERA_SUPABASE_SERVICE_ROLE_KEY;
 if(!url||!key||!process.env.FIREBASE_SERVICE_ACCOUNT_JSON)throw new Error("Recruitment push unavailable");
 return createClient(url,key,{auth:{persistSession:false,autoRefreshToken:false}});
}
type Db=ReturnType<typeof adminClient>;
async function deliver(db:Db,j:Job):Promise<"accepted"|"skipped"|"retry">{
 const [notice,device,prefs]=await Promise.all([
 db.from("professional_notifications").select("id,kind,recipient_id,actor_id,job_id,read_at").eq("id",j.notification_id).eq("recipient_id",j.recipient_id).maybeSingle(),
 db.from("professional_push_devices").select("token,user_id,enabled,platform").eq("id",j.device_id).maybeSingle(),
 db.from("sera_message_preferences").select("notifications_enabled,quiet_enabled,quiet_start,quiet_end,quiet_timezone").eq("user_id",j.recipient_id).maybeSingle()
 ]);
 if(notice.error||device.error||prefs.error)throw new Error("Recruitment lookup failed");
 const n=notice.data,d=device.data;
 if(!n||n.read_at||!kinds.has(n.kind)||!n.job_id||!d||!d.enabled||d.user_id!==j.recipient_id||d.platform!=="android"||shouldSuppressMessage(prefs.data,null,new Date()))return "skipped";
 const block=await db.from("professional_blocks").select("blocker_id").or("and(blocker_id.eq."+n.actor_id+",blocked_id.eq."+j.recipient_id+"),and(blocker_id.eq."+j.recipient_id+",blocked_id.eq."+n.actor_id+")").limit(1);
 if(block.error)throw new Error("Recruitment block lookup failed");
 if(block.data?.length)return "skipped";
 // No recruitment decisions or candidate details in the FCM payload.
 const result=await sendProfessionalPush([d.token],{kind:"recruitment",title:"Sera",body:"You have a new professional update.",url:"/notifications?tab=opportunities",recipientId:j.recipient_id,messageId:n.id,conversationId:n.job_id,expiresAt:new Date(Date.now()+30*60*1000).toISOString()},true);
 if(result.delivered===1)return "accepted";
 if(result.invalidTokens.includes(d.token)){
  const update=await db.from("professional_push_devices").update({enabled:false,updated_at:new Date().toISOString()}).eq("id",j.device_id).eq("user_id",j.recipient_id).eq("token",d.token);
  if(update.error)throw new Error("Recruitment token cleanup failed");
  return "skipped";
 }
 return "retry";
}
export async function drainRecruitmentPushJobs(){
 const db=adminClient();
 const {data,error}=await db.rpc("sera_claim_recruitment_pushes");
 if(error)throw new Error("Recruitment push claim failed");
 const jobs=(data??[]) as Job[];
 const results=await Promise.allSettled(jobs.map(async j=>{
  let outcome:"accepted"|"skipped"|"retry"="retry";
  try{outcome=await deliver(db,j);}catch{/* bounded retry */}
  const {error}=await db.rpc("sera_finish_recruitment_push",{p_notification:j.notification_id,p_device:j.device_id,p_lease:j.lease_id,p_result:outcome});
  if(error)throw new Error("Recruitment push finalization failed");
 }));
 return {claimed:jobs.length,failed:results.filter(r=>r.status==="rejected").length};
}
