// Default audit. Exact-path removal only during explicitly offline maintenance.
import {createClient} from "@supabase/supabase-js";
const url=process.env.SUPABASE_URL,key=process.env.SUPABASE_SERVICE_ROLE_KEY;
if(!url||!key)throw Error("Private credentials required.");
const db=createClient(url,key,{auth:{persistSession:false,autoRefreshToken:false}});
const table=db.from("sera_comment_media_queue"),bucket=db.storage.from("sera-comment-media-private");
const uuid="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
const ownerPattern=new RegExp("^"+uuid+"$","i"),filePattern=new RegExp("^"+uuid+"\\.(webp|gif)$","i");
const cutoff=Date.now()-7*86400000,apply=process.env.SERA_COMMENT_MEDIA_ORPHAN_CONFIRM_PATH;
if(apply&&process.env.SERA_COMMENT_MEDIA_UPLOADS_OFFLINE!=="CONFIRMED")throw Error("Stop all upload writers before deletion.");
const {data:owners,error}=await bucket.list("",{limit:100,offset:Number(process.env.SERA_COMMENT_MEDIA_OWNER_OFFSET||0)});
if(error)throw Error("Cannot inspect private bucket.");
for(const owner of owners||[]){
 if(!ownerPattern.test(owner.name)||owner.id)continue;
 const {data:objects,error}=await bucket.list(owner.name,{limit:100,offset:Number(process.env.SERA_COMMENT_MEDIA_OBJECT_OFFSET||0)});
 if(error)throw Error("Cannot inspect owner prefix.");
 for(const object of objects||[]){
  if(!filePattern.test(object.name)||!object.id||!Number.isFinite(Date.parse(object.created_at))||Date.parse(object.created_at)>=cutoff)continue;
  const path=owner.name+"/"+object.name;
  const {data:row,error}=await table.select("id,status").eq("path",path).maybeSingle();
  if(error)throw Error("Queue verification failed; aborting.");
  if(row)continue;
  console.log("Unreferenced object older than seven days:",path);
  if(apply!==path)continue;
  const fresh=await table.select("id").eq("path",path).maybeSingle();
  const meta=await bucket.info(path);
  if(fresh.error||fresh.data||meta.error||!meta.data||String(meta.data.id)!==String(object.id)||!Number.isFinite(Date.parse(meta.data.createdAt))||Date.parse(meta.data.createdAt)>=cutoff)throw Error("Object or queue changed. No deletion.");
  const removed=await bucket.remove([path]);if(removed.error)throw Error("Cleanup failed.");
  console.log("Deleted explicitly confirmed orphan:",path);process.exit(0);
 }
}
if(apply)throw Error("Requested orphan not found in scanned page; nothing deleted.");
