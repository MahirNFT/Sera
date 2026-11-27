import "server-only";
import {privateVariantOrigin,validPrivateVariantKey,validWebpVariant,readBoundedVariant} from "./private-media-variant-policy";

function config(){
 if(process.env.SERA_R2_MEDIA_ENABLED!=="true")return null;
 const secret=process.env.SERA_R2_MEDIA_SECRET;
 const origin=privateVariantOrigin(process.env.SERA_R2_MEDIA_ORIGIN||"");
 return secret&&origin?{secret,origin}:null;
}
export function privateVariantEnabled():boolean{return config()!==null;}
// Only call after successful user-scoped storage authorization and original download.
export async function readPrivateVariant(key:string):Promise<Uint8Array|null>{
 const c=config();if(!c||!validPrivateVariantKey(key))return null;
 try{
   const response=await fetch(c.origin+"/v1/images/"+key,{
     headers:{Authorization:"Bearer "+c.secret},cache:"no-store",redirect:"error",signal:AbortSignal.timeout(1200)
   });
   return await readBoundedVariant(response);
 }catch{return null;}
}
export async function writePrivateVariant(key:string,data:Uint8Array):Promise<boolean>{
 const c=config();if(!c||!validPrivateVariantKey(key)||!validWebpVariant(data))return false;
 try{
   const response=await fetch(c.origin+"/v1/images/"+key,{
     method:"PUT",headers:{Authorization:"Bearer "+c.secret,"Content-Type":"image/webp","Content-Length":String(data.length)},
     body:new Uint8Array(data),cache:"no-store",redirect:"error",signal:AbortSignal.timeout(2000)
   });
   return response.status===201;
 }catch{return false;}
}
