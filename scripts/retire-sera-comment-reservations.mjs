// Dry run by default. Marks one confirmed stale reservation retired; the
// existing 30-day prune handles eventual byte deletion. No upload race deletion.
import {createClient} from "@supabase/supabase-js";
const url=process.env.SUPABASE_URL,key=process.env.SUPABASE_SERVICE_ROLE_KEY;
if(!url||!key)throw Error("Private credentials required.");
const db=createClient(url,key,{auth:{persistSession:false,autoRefreshToken:false}});
const table=db.from("sera_comment_media_queue");
const cutoff=new Date(Date.now()-7*86400000).toISOString();
const id=process.env.SERA_COMMENT_RETIRE_CONFIRM_ID;
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i;
if(id&&!uuid.test(id))throw Error("Invalid confirmation ID.");
let query=table.select("id,owner_id,path,mime_type,created_at").eq("status","reserved").is("removed_at",null).is("purged_at",null).lt("created_at",cutoff).order("created_at").limit(50);
if(id)query=query.eq("id",id);
const {data,error}=await query;if(error)throw Error("Reservation scan failed.");
for(const item of data||[]){
 if(!uuid.test(item.id)||!uuid.test(item.owner_id)||!["image/webp","image/gif"].includes(item.mime_type)||item.path!==item.owner_id+"/"+item.id+(item.mime_type==="image/gif"?".gif":".webp"))continue;
 console.log("Stale reservation:",item.id,item.created_at);
 if(id!==item.id)continue;
 const result=await db.rpc("sera_comment_media_retire_reservation",{p_id:id,p_path:item.path});
 if(result.error||result.data!==true)throw Error("Reservation changed; no retirement.");
 console.log("Retired; private bytes retained for normal 30-day cleanup.");process.exit(0);
}
if(id)throw Error("Confirmed reservation not eligible.");
