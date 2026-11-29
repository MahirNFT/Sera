import test from "node:test";
import assert from "node:assert/strict";
import {createTokenCache,safePushDestination,pushTtlSeconds} from "../lib/network/push-transport-policy";

test("notification links reject external and normalized cross-origin paths",()=>{
  for(const url of ["https://evil.test","//evil.test","/\\evil.test","/%2f%2fevil.test","/%5cevil.test","/\n/evil.test"]) assert.equal(safePushDestination(url),"/notifications");
  assert.equal(safePushDestination("/notifications?tab=opportunities"),"/notifications?tab=opportunities");
});
test("notification expiry is bounded and malformed deadlines are rejected",()=>{
  const now=Date.parse("2026-11-28T00:00:00Z");
  const future=new Date(now+3600000).toISOString();
  assert.equal(pushTtlSeconds(future,false,now),45);
  assert.equal(pushTtlSeconds(future,true,now),1800);
  assert.equal(pushTtlSeconds("bad",true,now),0);
  assert.equal(pushTtlSeconds("",true,now),0);
  assert.equal(pushTtlSeconds(new Date(now).toISOString(),false,now),0);
  assert.equal(pushTtlSeconds(undefined,false,now),null);
});
test("concurrent token requests share one refresh and credentials never share cached tokens",async()=>{
  let calls=0;
  const cache=createTokenCache(()=>0);
  const load=async()=>({token:"a-"+ ++calls,expiresAt:100000});
  assert.deepEqual(await Promise.all([cache.get("a",load),cache.get("a",load)]),["a-1","a-1"]);
  assert.equal(await cache.get("a",load),"a-1");
  assert.equal(await cache.get("b",async()=>({token:"b",expiresAt:100000})),"b");
  assert.equal(await cache.get("a",load),"a-2");
});
test("failed token refresh is retryable; old in-flight refresh cannot overwrite rotated cache",async()=>{
  const cache=createTokenCache(()=>0);
  await assert.rejects(cache.get("old",async()=>{throw Error("unavailable")}));
  let resolve!:(v:{token:string;expiresAt:number})=>void;
  const old=cache.get("old",()=>new Promise(r=>{resolve=r}));
  await Promise.resolve();
  assert.equal(await cache.get("new",async()=>({token:"new",expiresAt:100000})),"new");
  resolve({token:"old",expiresAt:100000});
  assert.equal(await old,"old");
  assert.equal(await cache.get("new",async()=>{throw Error("unexpected refresh")}),"new");
});
