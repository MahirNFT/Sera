// Dry-run by default. Only rejected or explicitly removed media older than 30 days.
// Do not delete pending, reserved, or approved visible media; audit orphans separately.
import {createClient} from "@supabase/supabase-js";
const url=process.env.SUPABASE_URL,key=process.env.SUPABASE_SERVICE_ROLE_KEY;
if(!url||!key)throw Error("Private credentials required.");
const apply=process.env.SERA_COMMENT_MEDIA_PRUNE_CONFIRM==="DELETE_REJECTED_OR_REMOVED_30D";
const db=createClient(url,key,{auth:{persistSession:false,autoRefreshToken:false}});
const cutoff=new Date(Date.now()-30*86400000).toISOString();
const table=db.from("sera_comment_media_queue"),bucket=db.storage.from("sera-comment-media-private");
const {data,error}=await table.select("id,owner_id,path,mime_type,status,reviewed_at,removed_at").is("purged_at",null).or("and(status.eq.rejected,reviewed_at.lt."+cutoff+"),removed_at.lt."+cutoff).limit(50);
if(error)throw Error("Cannot inspect cleanup candidates.");
for(const item of data||[]){
 const uuid=/^[a-f0-9-]{36}$/i;
 if(!uuid.test(item.id)||!uuid.test(item.owner_id)||!["image/webp","image/gif"].includes(item.mime_type)||item.path!==item.owner_id+"/"+item.id+(item.mime_type==="image/gif"?".gif":".webp"))continue;
 console.log(apply?"Eligible cleanup":"Dry-run candidate",item.id);
 if(!apply)continue;
 // Terminal rejection or removal is irreversible in member APIs. Retain audit row.
 const fresh=await table.select("id,path,status,reviewed_at,removed_at").eq("id",item.id).is("purged_at",null).maybeSingle();
 if(fresh.error||!fresh.data||fresh.data.path!==item.path)continue;
 const row=fresh.data;
 if(!(row.status==="rejected"&&row.reviewed_at&&row.reviewed_at<cutoff||row.removed_at&&row.removed_at<cutoff))continue;
 const removal=await bucket.remove([item.path]);if(removal.error){console.error("Cleanup retry needed",item.id);continue;}
 const stamp=await table.update({purged_at:new Date().toISOString()}).eq("id",item.id).is("purged_at",null);
 if(stamp.error)console.error("Audit stamp retry needed",item.id);
}
