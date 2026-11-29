import { NextResponse } from "next/server";
import { randomUUID } from "node:crypto";
import { videoRequestIdentity } from "@/lib/video/server-auth";
import { readVideoRequest,videoUuid } from "@/lib/video/request";
import { moderationWriter } from "@/lib/moderation/writer";
import { VIDEO_BUCKET, VIDEO_CAPTION_MAX, VIDEO_MIME, validDuration, validVideoInput, validVideoPath } from "@/lib/video/validation";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";
const headers = { "Cache-Control": "private, no-store" };
const fail = (error: string, status: number) => NextResponse.json({ error }, { status, headers });
const unavailable=()=>fail("Video processing is not available yet. Your draft remains private.",503);

export async function POST(request: Request) {
  const origin=request.headers.get("origin");
  if(origin&&origin!==new URL(request.url).origin)return fail("Invalid request origin.",403);
  if(!request.headers.get("content-type")?.toLowerCase().startsWith("application/json"))return fail("Expected JSON.",415);
  const identity=await videoRequestIdentity(request);
  if(!identity)return fail("Sign in with a verified account.",401);
  const {user}=identity;
  let payload:Record<string,unknown>;
  try{payload=await readVideoRequest(request);}
  catch(error){return fail("Invalid or oversized video details.",error instanceof Error&&error.message==="too_large"?413:400);}
  if(payload.action!=="reserve"&&payload.action!=="finish")return fail("Unknown video action.",400);
  // Two independent holds: server opt-in and database gate with fresh worker heartbeat.
  // Direct authenticated writes remain denied by the existing restrictive policies.
  if(process.env.SERA_VIDEO_PROCESSING_READY!=="true")return unavailable();
  const db=moderationWriter();
  if(!db)return unavailable();
  const {data:ready,error:readyError}=await db.rpc("sera_video_ingest_ready");
  if(readyError||ready!==true)return unavailable();

  if(payload.action==="reserve"){
    if(!validVideoInput(payload.size,payload.mime))return fail("Select an MP4 video no larger than 40 MB.",400);
    const id=randomUUID(),path=user.id+"/"+id+".mp4";
    const reserved=await db.rpc("sera_reserve_video_ingest",{p_owner:user.id,p_id:id,p_bytes:payload.size});
    if(reserved.error)return unavailable();
    if(reserved.data==="quota")return fail("Daily upload limit reached. Try again tomorrow.",429);
    if(reserved.data!=="reserved")return unavailable();
    const signed=await db.storage.from(VIDEO_BUCKET).createSignedUploadUrl(path,{upsert:false});
    // Retain the reservation on error: do not allow unlimited quota retries or orphan paths.
    if(signed.error||!signed.data?.token)return fail("Could not prepare secure video upload.",503);
    return NextResponse.json({id,path,token:signed.data.token},{headers});
  }
  const {id,path,size,mime,caption,duration}=payload;
  if(typeof id!=="string"||!videoUuid.test(id)||!validVideoPath(path,user.id)||
     path!==user.id+"/"+id+".mp4"||!validVideoInput(size,mime)||
     !validDuration(duration)||typeof caption!=="string"||caption.length>VIDEO_CAPTION_MAX)
    return fail("Invalid video details.",400);
  const row=await db.from("sera_videos").select("id,status,byte_size")
    .eq("id",id).eq("author_id",user.id).eq("storage_path",path).eq("mime_type",VIDEO_MIME).maybeSingle();
  if(row.error)return unavailable();
  if(!row.data||Number(row.data.byte_size)!==size)return fail("Video reservation not found.",404);
  if(row.data.status!=="reserved")return NextResponse.json({id,status:row.data.status},{headers});
  const stored=await db.storage.from(VIDEO_BUCKET).info(path);
  if(stored.error||!stored.data||Number(stored.data.size)!==size)return fail("Upload is incomplete or the size does not match.",409);
  const finished=await db.rpc("sera_finish_video_ingest",{p_owner:user.id,p_id:id,p_bytes:size,p_caption:caption.trim(),p_duration:duration});
  if(finished.error||typeof finished.data!=="string"||finished.data==="unavailable")return unavailable();
  if(finished.data==="missing")return fail("Video reservation not found.",404);
  return NextResponse.json({id,status:finished.data},{headers});
}
