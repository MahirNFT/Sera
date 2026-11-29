import test from "node:test";
import assert from "node:assert/strict";
import {readVideoRequest,videoBearer,VIDEO_REQUEST_MAX} from "../lib/video/request";
test("video request accepts only object JSON",async()=>{
 const req=(body:string)=>new Request("https://example.test/api/videos",{method:"POST",body});
 assert.deepEqual(await readVideoRequest(req('{"action":"reserve","size":12}')),{action:"reserve",size:12});
 for(const invalid of ["[]","null","1","{"])await assert.rejects(readVideoRequest(req(invalid)));
 await assert.rejects(readVideoRequest(req("x".repeat(VIDEO_REQUEST_MAX+1))),/too_large/);
});
test("native bearer rejects malformed or excessive credentials",()=>{
 assert.equal(videoBearer("Bearer aaa.bbb.ccc"),"aaa.bbb.ccc");
 for(const value of [null,"","Basic aaa","Bearer aaa","Bearer aaa.bbb.ccc ","Bearer "+"a".repeat(8192)])assert.equal(videoBearer(value),null);
});
