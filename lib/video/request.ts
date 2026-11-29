/** Bound memory before parsing; clients upload binary media directly to private storage. */
export const VIDEO_REQUEST_MAX=16000;
export const videoUuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export async function readVideoRequest(request:Request):Promise<Record<string,unknown>> {
  const reader=request.body?.getReader();
  if(!reader) throw new Error("invalid");
  const decoder=new TextDecoder("utf-8",{fatal:true});
  let bytes=0,raw="";
  try{
    while(true){
      const {done,value}=await reader.read();
      if(done)break;
      bytes+=value.byteLength;
      if(bytes>VIDEO_REQUEST_MAX){await reader.cancel();throw new Error("too_large");}
      raw+=decoder.decode(value,{stream:true});
    }
    raw+=decoder.decode();
    const result:unknown=JSON.parse(raw);
    if(!result||typeof result!=="object"||Array.isArray(result))throw new Error("invalid");
    return result as Record<string,unknown>;
  }finally{reader.releaseLock();}
}
export function videoBearer(header:string|null):string|null {
  if(!header||header.length>8192)return null;
  return /^Bearer ([A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)$/.exec(header)?.[1]??null;
}
