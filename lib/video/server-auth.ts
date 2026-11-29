import "server-only";
import {createClient} from "@supabase/supabase-js";
import {currentUser,serverClient} from "@/lib/supabase/server";
import {videoBearer} from "./request";

/** A supplied bearer must validate; never silently substitute a browser cookie identity. */
export async function videoRequestIdentity(request:Request){
  const header=request.headers.get("authorization");
  if(header===null){
    const user=await currentUser();
    return user?.email_confirmed_at?{user,db:await serverClient()}:null;
  }
  const token=videoBearer(header);
  const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
  if(!token||!url||!key)return null;
  const db=createClient(url,key,{global:{headers:{Authorization:`Bearer ${token}`}},auth:{persistSession:false,autoRefreshToken:false,detectSessionInUrl:false}});
  const {data,error}=await db.auth.getUser(token);
  return !error&&data.user?.email_confirmed_at?{user:data.user,db}:null;
}
