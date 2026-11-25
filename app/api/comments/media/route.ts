import {NextRequest,NextResponse} from "next/server";
import {createClient} from "@supabase/supabase-js";
import {serverClient} from "@/lib/supabase/server";
import {moderationWriter} from "@/lib/moderation/writer";
import {randomUUID,createHash} from "node:crypto";
import {uuid} from "@/lib/social/validation";
import {normalizeCommentMedia,isCommentMediaKind,COMMENT_MEDIA_MAX} from "@/lib/social/comment-media";
export const runtime="nodejs";
export const dynamic="force-dynamic";
// Hard gate remains closed until reviewed attachments can be delivered using target RLS.
function ready(){return false && process.env.SERA_COMMENT_MEDIA_REVIEW_READY==="true";}
export async function GET(){return NextResponse.json({available:ready()},{headers:{"Cache-Control":"no-store"}});}
const fail=(error:string,status:number)=>NextResponse.json({error},{status,headers:{"Cache-Control":"no-store"}});
export async function POST(request:NextRequest){
 // No user-facing activation until review, rendering, cleanup and deployment compatibility are verified.
 if(!ready())return fail("Media comments are not yet available.",503);
 const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
 const writer=moderationWriter();if(!url||!key||!writer)return fail("Media comments unavailable.",503);
 const auth=request.headers.get("authorization");
 if(auth&&!/^Bearer [A-Za-z0-9._~-]+$/.test(auth))return fail("Authentication required.",401);
 if(!auth&&request.headers.get("origin")!==request.nextUrl.origin)return fail("Invalid origin.",403);
 const client=auth?createClient(url,key,{global:{headers:{Authorization:auth}},auth:{persistSession:false,autoRefreshToken:false}}):await serverClient();
 const {data:{user},error:authError}=await client.auth.getUser(auth?auth.slice(7):undefined);
 if(authError||!user?.email_confirmed_at)return fail("Verified account required.",401);
 let form:FormData;
 try{
  const reader=request.body?.getReader();if(!reader)return fail("Empty request.",400);
  const chunks:Uint8Array[]=[];let total=0;
  try{while(true){const part=await reader.read();if(part.done)break;total+=part.value.byteLength;if(total>COMMENT_MEDIA_MAX+16000){await reader.cancel();return fail("Attachment exceeds limit.",413);}chunks.push(part.value);}}finally{reader.releaseLock();}
  const bytes=new Uint8Array(total);let offset=0;for(const chunk of chunks){bytes.set(chunk,offset);offset+=chunk.byteLength;}
  form=await new Response(bytes,{headers:{"content-type":request.headers.get("content-type")||""}}).formData();
 }catch{return fail("Invalid attachment request.",400);}
 const allowed=new Set(["post_id","video_id","parent_id","body","kind","media"]);
 const seen=new Set<string>();for(const [field] of form.entries()){if(!allowed.has(field)||seen.has(field))return fail("Invalid attachment fields.",400);seen.add(field);}
 const post=form.get("post_id"),video=form.get("video_id"),parent=form.get("parent_id")||null,kind=form.get("kind"),file=form.get("media"),body=form.get("body")??"";
 if((post===null)===(video===null)||(post!==null&&!uuid(post))||(video!==null&&!uuid(video))||(parent!==null&&!uuid(parent))||!isCommentMediaKind(kind)||!(file instanceof File)||typeof body!=="string"||body.length>1000||file.size>COMMENT_MEDIA_MAX)return fail("Choose one valid image, sticker or GIF.",400);
 if(post){
  const target=await client.from("posts").select("id").eq("id",post).eq("status","published").maybeSingle();if(target.error||!target.data)return fail("Post unavailable.",404);
  if(parent){const p=await client.from("post_comments").select("id").eq("id",parent).eq("post_id",post).maybeSingle();if(p.error||!p.data)return fail("Reply unavailable.",404);}
 }else{
  const target=await client.rpc("sera_video_media_comment_target",{p_video:video,p_parent:parent});if(target.error||target.data!==true)return fail("Video or reply unavailable.",404);
 }
 let media:Awaited<ReturnType<typeof normalizeCommentMedia>>;
 try{media=await normalizeCommentMedia(Buffer.from(await file.arrayBuffer()),kind,file.type);}catch{return fail("Unsupported or unsafe attachment. Video and other files are not permitted.",422);}
 const id=randomUUID(),path=user.id+"/"+id+"."+media.extension;
 const reservation=await writer.rpc("sera_comment_media_reserve",{p_id:id,p_owner:user.id,p_post:post,p_video:video,p_parent:parent,p_body:body.trim(),p_kind:kind,p_path:path,p_mime:media.mime,p_bytes:media.bytes.length});
 if(reservation.error)return fail("Media comment could not be reserved.",409);
 const bucket=writer.storage.from("sera-comment-media-private");
 try{
  const result=await bucket.upload(path,media.bytes,{contentType:media.mime,upsert:false});if(result.error)throw Error("Upload failed");
  const stored=await bucket.info(path);if(stored.error||Number(stored.data?.size)!==media.bytes.length)throw Error("Storage verification failed");
  const updated=await writer.from("sera_comment_media_queue").update({status:"pending_review",content_sha256:createHash("sha256").update(media.bytes).digest("hex")}).eq("id",id).eq("owner_id",user.id).eq("status","reserved").select("id").single();
  if(updated.error||!updated.data)throw Error("Review queue failed");
  return NextResponse.json({id,status:"pending_review"},{status:202,headers:{"Cache-Control":"no-store"}});
 }catch{
  const removed=await bucket.remove([path]);if(!removed.error)await writer.from("sera_comment_media_queue").delete().eq("id",id).eq("status","reserved");
  return fail("Attachment submission failed. Nothing was published.",503);
 }
}
