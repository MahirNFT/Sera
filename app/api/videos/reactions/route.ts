import { NextResponse } from "next/server";
import { currentUser, serverClient } from "@/lib/supabase/server";
import { validVideoId, validVideoReaction } from "@/lib/video/reactions";
export const dynamic="force-dynamic";
const headers={"Cache-Control":"private, no-store"};
const fail=(error:string,status:number)=>NextResponse.json({error},{status,headers});
export async function GET(request:Request){
 const id=new URL(request.url).searchParams.get("id");
 if(!validVideoId(id))return fail("Invalid video.",400);
 if(!await currentUser())return fail("Sign in required.",401);
 const db=await serverClient();
 const {data,error}=await db.rpc("sera_video_metrics",{p_video:id});
 if(error)return fail("Reactions unavailable.",503);
 return NextResponse.json(data,{headers});
}
export async function POST(request:Request){
 const origin=request.headers.get("origin");
 if(origin!==new URL(request.url).origin)return fail("Invalid origin.",403);
 if(!request.headers.get("content-type")?.startsWith("application/json"))return fail("Expected JSON.",415);
 if(!await currentUser())return fail("Sign in required.",401);
 let body:Record<string,unknown>;
 try{const raw=await request.text();if(raw.length>512)return fail("Request too large.",413);body=JSON.parse(raw);if(!body||typeof body!=="object"||Array.isArray(body))return fail("Invalid request.",400);}
 catch{return fail("Invalid request.",400);}
 if(!validVideoId(body.id)||(body.reaction!==null&&!validVideoReaction(body.reaction)))return fail("Invalid reaction.",400);
 const db=await serverClient();
 const {data,error}=await db.rpc("sera_video_react",{p_video:body.id,p_reaction:body.reaction});
 if(error)return fail("Reaction not saved. Try again.",503);
 return NextResponse.json(data,{headers});
}
