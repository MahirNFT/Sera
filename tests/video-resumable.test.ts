import test from "node:test";
import assert from "node:assert/strict";
import { transferVideo, VIDEO_CHUNK_BYTES, videoTusEndpoint, type VideoCheckpoint } from "../lib/video/resumable";
const endpoint=videoTusEndpoint("https://testproject.supabase.co");
const path="00000000-0000-0000-0000-000000000001/00000000-0000-0000-0000-000000000002.mp4";
test("resumes from server offset without overwriting accepted chunk",async()=>{
 const file=new Blob([new Uint8Array(VIDEO_CHUNK_BYTES+11)]);
 let checkpoint:VideoCheckpoint|undefined,offset=0, fail=true;
 const progress:number[]=[];
 const fetcher:typeof fetch=async(_url,init)=>{
   if(init?.method==="POST")return new Response(null,{status:201,headers:{Location:endpoint+"/upload-id"}});
   if(init?.method==="HEAD")return new Response(null,{headers:{"Upload-Length":String(file.size),"Upload-Offset":String(offset)}});
   const h=new Headers(init?.headers);
   assert.equal(h.get("Upload-Offset"),String(offset));
   offset+=(init?.body as Blob).size;
   if(fail){fail=false;throw new Error("response lost");}
   return new Response(null,{status:204,headers:{"Upload-Offset":String(offset)}});
 };
 const input={endpoint,file,path,signature:"test",fetcher,onCheckpoint:(c:VideoCheckpoint)=>{checkpoint=c},onProgress:(sent:number)=>progress.push(sent)};
 await assert.rejects(transferVideo(input),/response lost/);
 assert.equal(offset,VIDEO_CHUNK_BYTES);
 assert.ok(checkpoint);
 await transferVideo({...input,checkpoint});
 assert.equal(offset,file.size);
 assert.deepEqual(progress,[0,VIDEO_CHUNK_BYTES,file.size]);
});
test("rejects cross-host checkpoints before sending signature",async()=>{
 await assert.rejects(transferVideo({endpoint,file:new Blob(["x"]),path,signature:"secret",checkpoint:{url:"https://evil.example/a",size:1,path},onCheckpoint:()=>{},onProgress:()=>{},fetcher:async()=>{throw Error("unexpected network request")}}),/Invalid upload checkpoint/);
});
