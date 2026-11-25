// Trusted operator only. list | inspect KIND UUID | dismiss/remove KIND UUID REASON
import {createClient} from "@supabase/supabase-js";
import {createHash} from "node:crypto";
const [action,kind,id,reason]=process.argv.slice(2);
const operator=process.env.SERA_COMMENT_REVIEW_OPERATOR?.trim();
if(!process.env.SUPABASE_URL||!process.env.SUPABASE_SERVICE_ROLE_KEY||!operator||operator.length>120)throw Error("Trusted operator credentials required.");
const db=createClient(process.env.SUPABASE_URL,process.env.SUPABASE_SERVICE_ROLE_KEY,{auth:{persistSession:false,autoRefreshToken:false}});
if(action==="list"){const {data,error}=await db.rpc("sera_text_report_queue");if(error)throw Error("Queue unavailable.");console.log(JSON.stringify(data,null,2));}
else{
 if(!["inspect","dismiss","remove"].includes(action)||!["video_text","media_text"].includes(kind)||!/^[a-f0-9-]{36}$/i.test(id||""))throw Error("Invalid operation.");
 const {data:item,error}=await db.rpc("sera_text_report_inspect",{p_kind:kind,p_id:id});
 if(error||!item||!Number.isSafeInteger(Number(item.report_count))||Number(item.report_count)<1)throw Error("No unresolved reports.");
 const digest=createHash("sha256").update(JSON.stringify([kind,id,item.body,Number(item.report_count)])).digest("hex");
 if(action==="inspect")console.log(JSON.stringify({...item,confirmation:digest},null,2));
 else{
  if(process.env.SERA_COMMENT_CONFIRM_ID!==id||process.env.SERA_TEXT_REPORT_CONFIRM_HASH!==digest||!reason?.trim()||reason.length>500)throw Error("Inspect and confirm exact report snapshot and reason.");
  const result=await db.rpc("sera_text_report_decide",{p_kind:kind,p_id:id,p_body:item.body,p_count:Number(item.report_count),p_decision:action,p_operator:operator,p_reason:reason});
  if(result.error)throw Error("Review changed or failed. Inspect again.");
  console.log("Decision recorded",kind,id,action);
 }
}
