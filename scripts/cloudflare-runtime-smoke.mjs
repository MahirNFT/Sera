import assert from "node:assert/strict";
const base="http://127.0.0.1:8787";
const get=path=>fetch(base+path,{redirect:"manual",signal:AbortSignal.timeout(15000)});
let ready=false;
for(let attempt=0;attempt<60;attempt++){
  try{const r=await get("/manifest.webmanifest");await r.arrayBuffer();if(r.ok){ready=true;break;}}catch{}
  await new Promise(resolve=>setTimeout(resolve,1000));
}
assert.ok(ready,"Built Worker did not serve manifest");
for(const path of ["/","/sign-in"]){
  const r=await get(path);
  assert.equal(r.status,200,path);
  assert.match(r.headers.get("content-type")??"",/text\/html/i,path);
  const html=await r.text();
  assert.match(html,/Sera/i,path);
  assert.match(html,/manifest\.webmanifest/i,path);
}
const manifest=await get("/manifest.webmanifest");
assert.equal(manifest.status,200);
assert.equal((await manifest.json()).display,"standalone");
for(const path of ["/pwa/icon-192.png","/pwa/icon-512.png","/pwa/apple-touch-icon.png","/sera-firebase-sw.js","/pwa/offline.html"]){
  const r=await get(path);
  assert.equal(r.status,200,path);
  const bytes=await r.arrayBuffer();
  assert.ok(bytes.byteLength>0,path);
}
console.log("PASS local built Worker read-only public route and PWA smoke");

/* Fail-closed checks use no credentials, no user IDs, and no write requests.
 * The malformed bearer prevents calls to the production authentication service.
 * Cron requests carry no authorization, so cleanup cannot execute.
 */
const denyCases=[
  {path:"/api/native/feed",status:401,body:"Authentication required.",cache:true},
  {path:"/api/native/feed",status:401,body:"Authentication required.",headers:{authorization:"NotBearer invalid"},cache:true},
  {path:"/api/native/message-preview",status:401,headers:{authorization:"NotBearer invalid"},cache:true,empty:true},
  {path:"/api/post-media/not-a-uuid?w=480",status:404,cache:true,empty:true},
  {path:"/api/cron/post-bin",status:401,cache:true,empty:true}
];
for(const test of denyCases){
  const r=await fetch(base+test.path,{redirect:"manual",signal:AbortSignal.timeout(15000),headers:test.headers});
  assert.equal(r.status,test.status,test.path+" must fail closed");
  if(test.cache)assert.match(r.headers.get("cache-control")??"",/\bno-store\b/i,test.path+" private response must not be cached");
  if(test.empty)assert.equal((await r.arrayBuffer()).byteLength,0,test.path+" must not expose a body");
  else if(test.body)assert.equal((await r.json()).error,test.body,test.path);
}
console.log("PASS local Worker authentication denial, private cache policy and cron protection");
