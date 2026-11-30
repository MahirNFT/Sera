import {serverClient} from "@/lib/supabase/server";
import {uuid} from "@/lib/social/validation";
import {createClient} from "@supabase/supabase-js";
import {after} from "next/server";
import {privateVariantEnabled,readPrivateVariant,writePrivateVariant} from "@/lib/social/private-r2-media";
import {authorizedVariants,UNCHANGED_VARIANT} from "@/lib/social/authorized-variant-cache";
import {privateVariantKey} from "@/lib/social/private-media-variant-policy";
export const dynamic="force-dynamic";
export const runtime="nodejs";
const sizes=new Set([480,800,1200]);
const privateHeaders={"Cache-Control":"private, no-store","X-Content-Type-Options":"nosniff","Vary":"Authorization, Cookie"};
export async function GET(request:Request,{params}:{params:Promise<{id:string}>}){
 const {id}=await params;if(!uuid(id))return new Response(null,{status:404,headers:privateHeaders});
 const bearer=request.headers.get("authorization");
 let db=await serverClient();
 if(bearer){
   const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
   if(!url||!key||!/^Bearer [A-Za-z0-9._~-]+$/.test(bearer))return new Response(null,{status:404,headers:privateHeaders});
   db=createClient(url,key,{global:{headers:{Authorization:bearer}},auth:{persistSession:false,autoRefreshToken:false}});
 }
 const {data:user}=await db.auth.getUser(bearer?bearer.slice(7):undefined);if(!user.user)return new Response(null,{status:404,headers:privateHeaders});
 const {data:row,error}=await db.from("post_images").select("path").eq("id",id).maybeSingle();if(error||!row)return new Response(null,{status:404,headers:privateHeaders});
 const {data,error:downloadError}=await db.storage.from("sera-post-media").download(row.path);
 if(downloadError||!data)return new Response(null,{status:404,headers:privateHeaders});
 const w=Number(new URL(request.url).searchParams.get("w"));
 // Resized variants are never public or shared-cached; original access checks still apply.
 if(sizes.has(w)){
   try{
     const original=new Uint8Array(await data.arrayBuffer());
     const width=w as 480|800|1200;
     // The original is downloaded with the caller's RLS permissions before any variant lookup.
     const key=privateVariantKey(row.path,original,width);
     const variant=await authorizedVariants.getOrCreate(key,async()=>{
       const remote=privateVariantEnabled();
       if(remote){
         const hit=await readPrivateVariant(key);
         if(hit&&hit.byteLength<data.size)return hit;
       }
       // Workers may not load the native encoder; defer it until after RLS checks.
       // If unavailable, the existing catch serves only the authorized original.
       const {default:sharp}=await import("sharp");
       const image=await sharp(original,{limitInputPixels:16000000,animated:false})
         .rotate().resize({width:w,height:w,fit:"inside",withoutEnlargement:true}).webp({quality:w===480?75:82}).toBuffer();
       if(image.byteLength>=data.size)return UNCHANGED_VARIANT;
       const resized=new Uint8Array(image);
       if(remote)after(async()=>{await writePrivateVariant(key,resized);});
       return resized;
     });
     if(variant&&variant.byteLength<data.size){
       return new Response(new Uint8Array(variant),{headers:{...privateHeaders,"Content-Type":"image/webp"}});
     }
   }catch{/* Keep the original available if a preview cannot be produced. */}
 }
 return new Response(data,{headers:{...privateHeaders,"Content-Type":data.type||"image/webp"}});
}
