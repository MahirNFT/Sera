import "server-only";
import {createClient} from "@supabase/supabase-js";
import {serverClient} from "@/lib/supabase/server";
export async function commentMediaMember(request:Request){
 const bearer=request.headers.get("authorization");
 const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
 if(!url||!key||bearer&&!/^Bearer [A-Za-z0-9._~-]+$/.test(bearer))return null;
 const db=bearer?createClient(url,key,{global:{headers:{Authorization:bearer}},auth:{persistSession:false,autoRefreshToken:false}}):await serverClient();
 const {data,error}=await db.auth.getUser(bearer?bearer.slice(7):undefined);
 return error||!data.user?.email_confirmed_at?null:{db,user:data.user};
}
