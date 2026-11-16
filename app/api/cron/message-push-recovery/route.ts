import {drainRecruitmentPushJobs} from "@/lib/network/recruitment-push";
import {drainMessagePushJobs} from "@/lib/network/message-push-recovery";
export const runtime="nodejs";
export const maxDuration=60;
export async function GET(request:Request){
 const secret=process.env.SERA_MESSAGE_RECOVERY_SECRET;
 if(!secret||request.headers.get("authorization")!==`Bearer ${secret}`)return new Response(null,{status:401});
 try{const [messages,recruitment]=await Promise.all([drainMessagePushJobs(),drainRecruitmentPushJobs().catch(()=>({claimed:0,failed:1}))]);return Response.json({...messages,recruitment},{headers:{"Cache-Control":"no-store"}});}
 catch{return Response.json({error:"Notification recovery unavailable"},{status:503,headers:{"Cache-Control":"no-store"}});}
}
