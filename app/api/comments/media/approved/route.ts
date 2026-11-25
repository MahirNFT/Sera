import {NextResponse} from "next/server";
import {commentMediaReady} from "@/lib/social/comment-media-ready";
import {commentMediaMember} from "@/lib/social/comment-media-member";
import {uuid} from "@/lib/social/validation";
export const runtime="nodejs";
export const dynamic="force-dynamic";
const headers={"Cache-Control":"private, no-store","Vary":"Authorization, Cookie"};
const fail=(status:number)=>NextResponse.json({error:"Attachment unavailable."},{status,headers});
export async function GET(request:Request){
 if(!commentMediaReady())return fail(503);
 const member=await commentMediaMember(request);if(!member)return fail(401);
 const query=new URL(request.url).searchParams,post=query.get("post_id"),video=query.get("video_id"),parent=query.get("parent_id"),raw=query.get("offset")||"0";
 if((post===null)===(video===null)||(post!==null&&!uuid(post))||(video!==null&&!uuid(video))||(parent!==null&&!uuid(parent))||!/^\d{1,4}$/.test(raw)||Number(raw)>1000)return fail(400);
 const {data,error}=await member.db.rpc("sera_comment_media_thread",{p_post:post,p_video:video,p_parent:parent,p_offset:Number(raw)});
 return error?fail(404):NextResponse.json(Array.isArray(data)?data:[],{headers});
}
export async function POST(request:Request){
 if(!commentMediaReady())return fail(503);
 if(!request.headers.get("authorization")&&request.headers.get("origin")!==new URL(request.url).origin)return fail(403);
 if(!request.headers.get("content-type")?.startsWith("application/json"))return fail(415);
 const member=await commentMediaMember(request);if(!member)return fail(401);
 let body;try{const raw=await request.text();if(raw.length>512)return fail(413);body=JSON.parse(raw);}catch{return fail(400);}
 if(!body||!uuid(body.id)||!["remove","report"].includes(body.action))return fail(400);
 const {error}=await member.db.rpc(body.action==="remove"?"sera_comment_media_remove":"sera_comment_media_report",{p_id:body.id});
 return error?fail(404):NextResponse.json({success:true},{headers});
}
