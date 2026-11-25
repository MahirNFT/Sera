// Private operator tool: inspect UUID; after reviewing full clip, approve|reject UUID "reason".
import { createClient } from "@supabase/supabase-js";
const [action,id,reason] = process.argv.slice(2);
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const operator=process.env.SERA_VIDEO_REVIEW_OPERATOR?.trim();
if (!["inspect","approve","reject"].includes(action) || !uuid.test(id || "")) throw Error("Use inspect|approve|reject and an exact video UUID.");
if (!operator || operator.length>120 || !process.env.SUPABASE_URL || !process.env.SUPABASE_SERVICE_ROLE_KEY) throw Error("Trusted operator identity and private credentials required.");
if (action!=="inspect" && (!reason?.trim() || reason.length>500 || process.env.SERA_VIDEO_CONFIRM_REVIEW!==id)) throw Error("Provide review reason and confirm exact UUID using SERA_VIDEO_CONFIRM_REVIEW.");
const db=createClient(process.env.SUPABASE_URL,process.env.SUPABASE_SERVICE_ROLE_KEY,{auth:{persistSession:false,autoRefreshToken:false}});
const {data:v,error}=await db.from("sera_videos").select("id,author_id,status,processed_storage_path,processed_byte_size,processed_at,economy_storage_path,economy_byte_size,chapters,learning_topic,learning_level,metadata_revision,video_cv_title").eq("id",id).eq("status","pending_review").maybeSingle();
if(error||!v)throw Error("No review-ready record.");
const prefix=v.author_id+"/"+v.id+"/";
const path=v.processed_storage_path;
if(!v.processed_at||typeof path!=="string"||!path.startsWith(prefix)||!/^(?:720p|480p|original|attempt-[1-3])\.mp4$/.test(path.slice(prefix.length)))throw Error("Invalid processed rendition.");
const bucket=db.storage.from("sera-video-processed");
const {data:stored,error:storageError}=await bucket.info(path);
if(storageError||!stored||Number(stored.size)!==Number(v.processed_byte_size))throw Error("Rendition missing or changed.");
if(v.economy_storage_path){
 if(v.economy_storage_path!==path.replace(/\.mp4$/,"-economy.mp4"))throw Error("Economy path mismatch.");
 const {data:copy,error}=await bucket.info(v.economy_storage_path);
 if(error||Number(copy?.size)!==Number(v.economy_byte_size))throw Error("Economy rendition missing or changed.");
}
if(action==="inspect"){
 console.log("Review chapter and lesson metadata:",JSON.stringify({chapters:v.chapters,topic:v.learning_topic,level:v.learning_level,revision:v.metadata_revision,videoCV:v.video_cv_title}));
 const {data,error}=await bucket.createSignedUrl(path,300);
 if(error||!data?.signedUrl)throw Error("Cannot create private review URL.");
 console.log("Private 5-minute review URL (do not share):",data.signedUrl);
 if(v.economy_storage_path){const {data:low,error}=await bucket.createSignedUrl(v.economy_storage_path,300);if(error||!low?.signedUrl)throw Error("Economy review unavailable.");console.log("Review economy copy too:",low.signedUrl);}
}else{
 if(process.env.SERA_VIDEO_CONFIRM_METADATA_REVISION!==String(v.metadata_revision))throw Error("Review current metadata and confirm its exact revision.");
 const stamp=new Date().toISOString();
 const {data,error}=await db.from("sera_videos").update({status:action==="approve"?"published":"rejected",published_at:action==="approve"?stamp:null,reviewed_at:stamp,reviewed_by:operator,review_reason:reason.trim()}).eq("id",id).eq("status","pending_review").eq("processed_storage_path",path).eq("processed_at",v.processed_at).eq("metadata_revision",v.metadata_revision).select("id,status").maybeSingle();
 if(error||!data)throw Error("Review state changed; no decision recorded.");
 console.log("Decision recorded:",data.id,data.status);
}
