import test from "node:test";
import assert from "node:assert/strict";
import {AuthorizedVariantCache} from "../lib/social/authorized-variant-cache";
const image=Uint8Array.from([82,73,70,70,4,0,0,0,87,69,66,80]);
test("coalesces identical derivatives and expires cached entries",async()=>{
 let clock=0,calls=0;const c=new AuthorizedVariantCache(100,4,100,2,()=>clock);
 const load=async()=>{calls++;return image;};
 await Promise.all([c.getOrCreate("a",load),c.getOrCreate("a",load)]);
 assert.equal(calls,1);await c.getOrCreate("a",load);assert.equal(calls,1);
 clock=100;await c.getOrCreate("a",load);assert.equal(calls,2);
});
test("evicts entries within byte budget and isolates revision keys",async()=>{
 const c=new AuthorizedVariantCache(12,4);let calls=0;const load=async()=>{calls++;return image;};
 await c.getOrCreate("a:480",load);await c.getOrCreate("b:480",load);await c.getOrCreate("a:480",load);
 assert.equal(calls,3);
});
test("failed and malformed variants are not cached; pending work is bounded",async()=>{
 const c=new AuthorizedVariantCache(100,4,100,1);
 let finish:(value:Uint8Array)=>void=()=>{};
 const first=c.getOrCreate("a",()=>new Promise(resolve=>{finish=resolve;}));
 assert.equal(await c.getOrCreate("b",async()=>image),null);
 finish(image);await first;
 assert.equal(await c.getOrCreate("b",async()=>new Uint8Array(12)),null);
 await assert.rejects(c.getOrCreate("b",async()=>{throw Error("resize failed");}));
 assert.deepEqual(await c.getOrCreate("b",async()=>image),image);
});
