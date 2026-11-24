// Internal server-to-server service. Never expose the secret to clients.
const headers={"Cache-Control":"private, no-store","X-Content-Type-Options":"nosniff"};
const reply=(status)=>new Response(null,{status,headers});
export default {async fetch(request,env){
 const url=new URL(request.url);
 if(!env.MEDIA_SERVICE_SECRET)return reply(503);
 const supplied=request.headers.get("Authorization")||"";
 const expected="Bearer "+env.MEDIA_SERVICE_SECRET;
 const enc=new TextEncoder();
 const a=enc.encode(supplied),b=enc.encode(expected);
 if(a.length!==b.length||!crypto.subtle.timingSafeEqual(a,b))return reply(401);
 const match=/^\/v1\/images\/([a-f0-9]{64})\/(480|800|1200)$/.exec(url.pathname);
 if(!match)return reply(404);
 const key="post-variants/"+match[1]+"/"+match[2]+".webp";
 if(request.method==="GET"){
 const object=await env.MEDIA.get(key);
 return object?new Response(object.body,{headers:{...headers,"Content-Type":"image/webp"}}):reply(404);
 }
 if(request.method==="PUT"){
 const size=Number(request.headers.get("Content-Length"));
 if(!Number.isSafeInteger(size)||size<12||size>2097152||request.headers.get("Content-Type")!=="image/webp")return reply(400);
 const reader=request.body?.getReader();if(!reader)return reply(400);
 const chunks=[];let total=0;
 while(true){const {done,value}=await reader.read();if(done)break;total+=value.length;if(total>size){await reader.cancel();return reply(413);}chunks.push(value);}
 if(total!==size)return reply(400);
 const bytes=new Uint8Array(total);let offset=0;for(const chunk of chunks){bytes.set(chunk,offset);offset+=chunk.length;}
 if(String.fromCharCode(...bytes.slice(0,4))!=="RIFF"||String.fromCharCode(...bytes.slice(8,12))!=="WEBP")return reply(415);
 await env.MEDIA.put(key,bytes,{httpMetadata:{contentType:"image/webp",cacheControl:"private, no-store"}});
 return reply(201);
 }
 if(request.method==="DELETE"){await env.MEDIA.delete(key);return reply(204);}
 return reply(405);
}};
