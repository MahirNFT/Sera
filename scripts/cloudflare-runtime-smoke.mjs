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
