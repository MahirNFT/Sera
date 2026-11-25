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
 if((post===null)===(video===null)||(post!==null&&!uuid(post))||(video!==null&&!uuid(video))||!uuid(parent)||!/^\d{1,4}$/.test(offset)||Number(offset)>1000)return fail(400);
 const {data,error}=await member.db.rpc("sera_comment_thread_page",{p_post:post,p_video:video,p_parent:parent,p_offset:Number(offset),p_limit:21});
 if(error||!Array.isArray(data)||!data.every(isThreadRow))return fail(404);
 return NextResponse.json({rows:data.slice(0,20),more:data.length>20&&Number(offset)<1000},{headers});
}
