import {createHash} from "node:crypto";

export type VariantWidth=480|800|1200;
export const MAX_VARIANT_BYTES=2*1024*1024;

// Content-addressed: changing original bytes never reuses an earlier variant.
export function privateVariantKey(path:string,bytes:Uint8Array,width:VariantWidth):string{
 const contentHash=createHash("sha256").update(bytes).digest("hex");
 const hash=createHash("sha256").update("sera-post-media:"+path+":"+contentHash).digest("hex");
 return hash+"/"+width;
}
export function validPrivateVariantKey(key:string):boolean{
 return /^[a-f0-9]{64}\/(480|800|1200)$/.test(key);
}
export function validWebpVariant(bytes:Uint8Array):boolean{
 return bytes.length>=12&&bytes.length<=MAX_VARIANT_BYTES&&
   bytes[0]===82&&bytes[1]===73&&bytes[2]===70&&bytes[3]===70&&
   bytes[8]===87&&bytes[9]===69&&bytes[10]===66&&bytes[11]===80;
}
export function privateVariantOrigin(value:string):string|null{
 try{
   const u=new URL(value);
   if(u.protocol!=="https:"||u.hostname!=="sera-private-media.eddieaman475.workers.dev"||
      u.port||u.username||u.password||u.pathname!=="/"||u.search||u.hash)return null;
   return u.origin;
 }catch{return null;}
}

/** Bound response bytes during streaming; never trust Content-Length alone. */
export async function readBoundedVariant(response:Response):Promise<Uint8Array|null>{
 if(!response.ok||response.headers.get("content-type")!=="image/webp")return null;
 const length=response.headers.get("content-length");
 if(length!==null&&(!/^\d+$/.test(length)||Number(length)>MAX_VARIANT_BYTES||Number(length)<12)){
   await response.body?.cancel();return null;
 }
 const reader=response.body?.getReader();if(!reader)return null;
 const chunks:Uint8Array[]=[];let size=0;
 try{
   while(true){
     const {done,value}=await reader.read();if(done)break;
     size+=value.byteLength;
     if(size>MAX_VARIANT_BYTES){await reader.cancel();return null;}
     chunks.push(value);
   }
   if(length!==null&&size!==Number(length))return null;
   const data=new Uint8Array(size);let at=0;
   for(const chunk of chunks){data.set(chunk,at);at+=chunk.byteLength;}
   return validWebpVariant(data)?data:null;
 }finally{reader.releaseLock();}
}
