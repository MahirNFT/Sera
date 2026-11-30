import test from "node:test";
import assert from "node:assert/strict";
import {AuthorizedVariantCache,UNCHANGED_VARIANT} from "../lib/social/authorized-variant-cache";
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

test("short-lived no-benefit decisions avoid repeat encoding without caching transient failures",async()=>{
 let clock=0,calls=0;
 const c=new AuthorizedVariantCache(100,2,300000,2,()=>clock);
 const unchanged=async()=>{calls++;return UNCHANGED_VARIANT;};
 assert.equal(await c.getOrCreate("a",unchanged),null);
 assert.equal(await c.getOrCreate("a",unchanged),null);
 assert.equal(calls,1);
 clock=60000;await c.getOrCreate("a",unchanged);assert.equal(calls,2);
 await c.getOrCreate("b",unchanged);await c.getOrCreate("c",unchanged);
 await c.getOrCreate("a",unchanged);assert.equal(calls,5);
 let retries=0;const transient=async()=>{retries++;return null;};
 await c.getOrCreate("retry",transient);await c.getOrCreate("retry",transient);assert.equal(retries,2);
});
