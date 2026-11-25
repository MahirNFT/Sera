// Trusted operator only. No client credentials, no public storage, no auto-publication.
// list | inspect UUID | approve UUID "reason" | reject UUID "reason"
import {createClient} from "@supabase/supabase-js";
import {createHash} from "node:crypto";
const [action,id,reason]=process.argv.slice(2);
const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const operator=process.env.SERA_COMMENT_REVIEW_OPERATOR?.trim();
if(!["list","reports","inspect","approve","reject","remove-reported"].includes(action)||!["list","reports"].includes(action)&&!uuid.test(id||""))throw Error("Choose list, inspect, approve or reject; use exact UUID.");
if(!operator||operator.length>120||!process.env.SUPABASE_URL||!process.env.SUPABASE_SERVICE_ROLE_KEY)throw Error("Trusted operator and private credentials required.");
const db=createClient(process.env.SUPABASE_URL,process.env.SUPABASE_SERVICE_ROLE_KEY,{auth:{persistSession:false,autoRefreshToken:false}});
const queue=db.from("sera_comment_media_queue");
if(action==="reports"){
 const {data,error}=await db.rpc("sera_comment_media_report_queue");if(error)throw Error("Cannot inspect reports.");console.log(JSON.stringify(data,null,2));
}else if(action==="list"){
 const {data,error}=await queue.select("id,kind,created_at,bytes").eq("status","pending_review").order("created_at").limit(30);
 if(error)throw Error("Cannot inspect review queue.");console.log(JSON.stringify(data,null,2));
}else{
 const {data:row,error}=await queue.select("id,owner_id,post_id,video_id,parent_id,body,kind,path,mime_type,bytes,content_sha256").eq("id",id).in("status",action==="remove-reported"?["approved"]:action==="inspect"?["pending_review","approved"]:["pending_review"]).is("removed_at",null).maybeSingle();
 if(error||!row)throw Error("No pending review item.");
 const ext=row.mime_type==="image/gif"?"gif":"webp";
 if(!["image/gif","image/webp"].includes(row.mime_type)||row.path!==row.owner_id+"/"+row.id+"."+ext||row.bytes<1||row.bytes>2000000)throw Error("Invalid attachment record.");
 const bucket=db.storage.from("sera-comment-media-private");
 const {data:blob,error:readError}=await bucket.download(row.path);
 if(readError||!blob||blob.size!==row.bytes)throw Error("Attachment missing or changed.");
 const digest=createHash("sha256").update(Buffer.from(await blob.arrayBuffer())).digest("hex");
 if(digest!==row.content_sha256)throw Error("Attachment integrity mismatch.");
 if(action==="inspect"){
  const {data,error}=await bucket.createSignedUrl(row.path,180);
  if(error||!data?.signedUrl)throw Error("Cannot create private review URL.");
  console.log(JSON.stringify({id:row.id,kind:row.kind,body:row.body,post_id:row.post_id,video_id:row.video_id,parent_id:row.parent_id,sha256:digest,privateReviewUrl:data.signedUrl},null,2));
  console.log("Review the complete animation if GIF. Do not share the private URL.");
 }else{
  if(!reason?.trim()||reason.length>500||process.env.SERA_COMMENT_CONFIRM_ID!==id||process.env.SERA_COMMENT_CONFIRM_SHA256!==digest)throw Error("Confirm exact ID, inspected SHA-256 and reason.");
  if(action==="approve"){
   const {data:target,error}=row.post_id?await db.from("posts").select("id").eq("id",row.post_id).eq("status","published").maybeSingle():await db.from("sera_videos").select("id").eq("id",row.video_id).eq("status","published").maybeSingle();
   if(error||!target)throw Error("Target unavailable.");
   if(row.parent_id&&row.post_id){
    const {data:p,error}=await db.from("post_comments").select("id").eq("id",row.parent_id).eq("post_id",row.post_id).maybeSingle();
    if(error||!p)throw Error("Parent unavailable.");
   }
  }
  const now=new Date().toISOString();
  const changes=action==="remove-reported"?{removed_at:now,reviewed_at:now,reviewed_by:operator,review_reason:reason.trim()}:{status:action==="approve"?"approved":"rejected",reviewed_at:now,reviewed_by:operator,review_reason:reason.trim()};
  const {data,error}=await queue.update(changes).eq("id",id).eq("status",action==="remove-reported"?"approved":"pending_review").is("removed_at",null).eq("content_sha256",digest).select("id,status").maybeSingle();
  if(error||!data)throw Error("Review state changed; no decision recorded.");
  console.log("Internal decision recorded:",data.id,data.status,"(not published)");
 }
}
