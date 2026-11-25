import {NextResponse} from "next/server";
import {commentMediaReady} from "@/lib/social/comment-media-ready";
import {commentMediaMember} from "@/lib/social/comment-media-member";
import {uuid} from "@/lib/social/validation";
import {isThreadRow} from "@/lib/social/comment-thread";
export const runtime="nodejs";
export const dynamic="force-dynamic";
const headers={"Cache-Control":"private, no-store","Vary":"Authorization, Cookie"};
const fail=(status:number)=>NextResponse.json({error:"Discussion unavailable."},{status,headers});
export async function GET(request:Request){
 if(!commentMediaReady())return fail(503);
 const member=await commentMediaMember(request);if(!member)return fail(401);
 const q=new URL(request.url).searchParams,post=q.get("post_id"),video=q.get("video_id"),parent=q.get("parent_id"),offset=q.get("offset")||"0";
 if((post===null)===(video===null)||(post!==null&&!uuid(post))||(video!==null&&!uuid(video))||(parent!==null&&!uuid(parent))||!/^\d{1,4}$/.test(offset)||Number(offset)>1000)return fail(400);
 const {data,error}=await member.db.rpc("sera_comment_thread_page",{p_post:post,p_video:video,p_parent:parent,p_offset:Number(offset),p_limit:21});
 if(error||!Array.isArray(data)||!data.every(isThreadRow))return fail(404);
 return NextResponse.json({rows:data.slice(0,20),more:data.length>20&&Number(offset)<1000},{headers});
}

export async function POST(request:Request){
 if(!commentMediaReady())return fail(503);
 if(!request.headers.get("authorization")&&request.headers.get("origin")!==new URL(request.url).origin)return fail(403);
 if(!request.headers.get("content-type")?.startsWith("application/json"))return fail(415);
 const member=await commentMediaMember(request);if(!member)return fail(401);
 let data;try{const raw=await request.text();if(raw.length>12000)return fail(413);data=JSON.parse(raw);}catch{return fail(400);}
 if(!data||typeof data!=="object"||Array.isArray(data))return fail(400);
 const {action,post_id:post=null,video_id:video=null,parent_id:parent=null,body,reply_id:id}=data;
 if(!["media_text_add","media_text_remove","media_text_report","video_text_add","video_text_remove","video_text_report"].includes(action))return fail(400);
 if(action.endsWith("_add")){
  if((post===null)===(video===null)||(post!==null&&!uuid(post))||(video!==null&&!uuid(video))||(parent!==null&&!uuid(parent))||typeof body!=="string"||!body.trim()||body.length>1000)return fail(400);
  if(action==="media_text_add"&&!uuid(parent)||action==="video_text_add"&&(post!==null||!uuid(video)))return fail(400);
  const target=await member.db.rpc("sera_comment_media_reply_target",{p_post:post,p_video:video,p_parent:parent});
  if(target.error||target.data!==true)return fail(404);
  const result=action==="media_text_add"?await member.db.rpc("sera_media_text_reply_add",{p_post:post,p_video:video,p_parent:parent,p_body:body.trim()}):await member.db.rpc("sera_video_comment_add",{p_video:video,p_body:body.trim(),p_parent:parent});
  return result.error?fail(409):NextResponse.json({success:true,id:result.data},{status:201,headers});
 }
 if(!uuid(id))return fail(400);
 const name=action==="media_text_remove"?"sera_media_text_reply_remove":action==="media_text_report"?"sera_media_text_reply_report":action==="video_text_remove"?"sera_video_comment_remove":"sera_video_comment_report";
 const result=await member.db.rpc(name,action.startsWith("media")?{p_reply:id}:{p_comment:id});
 return result.error?fail(404):NextResponse.json({success:true},{headers});
}
