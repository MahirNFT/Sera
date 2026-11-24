import "server-only";
import {createHash} from "node:crypto";
type Width=480|800|1200;
function config(){
 if(process.env.SERA_R2_MEDIA_ENABLED!=="true")return null;
 const secret=process.env.SERA_R2_MEDIA_SECRET;
 const origin=process.env.SERA_R2_MEDIA_ORIGIN;
 if(!secret||!origin)return null;
 try{const u=new URL(origin);if(u.protocol!=="https:"||u.hostname!=="sera-private-media.eddieaman475.workers.dev"||u.username||u.password)return null;return {origin:u.origin,secret};}catch{return null;}
}
function endpoint(origin:string,path:string,width:Width){
 const hash=createHash("sha256").update("sera-post-media:"+path).digest("hex");
 return origin+"/v1/images/"+hash+"/"+width;
}
// Call only after the existing user-scoped storage authorization succeeds.
export async function readPrivateVariant(path:string,width:Width):Promise<Uint8Array|null>{
 const c=config();if(!c)return null;
 try{const r=await fetch(endpoint(c.origin,path,width),{headers:{Authorization:"Bearer "+c.secret},cache:"no-store",redirect:"error",signal:AbortSignal.timeout(1500)});
 if(!r.ok||r.headers.get("content-type")!=="image/webp")return null;
 const data=new Uint8Array(await r.arrayBuffer());return data.length<=2097152?data:null;
 }catch{return null;}
}
export async function writePrivateVariant(path:string,width:Width,data:Uint8Array):Promise<boolean>{
 const c=config();if(!c||data.length>2097152)return false;
 try{const r=await fetch(endpoint(c.origin,path,width),{method:"PUT",headers:{Authorization:"Bearer "+c.secret,"Content-Type":"image/webp","Content-Length":String(data.length)},body:new Uint8Array(data),cache:"no-store",redirect:"error",signal:AbortSignal.timeout(2000)});return r.status===201;}catch{return false;}
}
