import assert from "node:assert/strict";
import {readFileSync,writeFileSync,readdirSync,statSync} from "node:fs";
import {join} from "node:path";
const dir=".cloudflare/output/v1/workers";
assert.deepEqual(readdirSync(dir).sort(),["default"],"Expected exactly one generated Worker");
const path=join(dir,"default","worker.config.json");
const c=JSON.parse(readFileSync(path,"utf8"));
assert.ok(["sera-marketplace","sera-web-staging"].includes(c.name),"Unexpected Worker target");
assert.ok(c.manifest?.mainModule,"Missing Worker entrypoint");
assert.ok(!c.containers && !c.migrations && !c.durableObjects && !c.workflows,"Unexpected resource configuration");
const bindings=c.bindings??[];
assert.ok(Array.isArray(bindings),"Unknown binding schema; review manually");
for(const b of bindings){
  assert.ok(["plain_text","secret_text","assets"].includes(b.type),"Unexpected resource binding: "+String(b.type));
}
let bytes=0;
function walk(p){for(const x of readdirSync(p)){const f=join(p,x);const st=statSync(f);if(st.isDirectory())walk(f);else if(!f.endsWith(".map"))bytes+=st.size;}}
walk(join(dir,"default","bundle"));
assert.ok(bytes<=64*1024*1024,"Worker bundle exceeds conservative free-plan size check");
c.name="sera-web-staging";
delete c.routes;
delete c.workers_dev;
delete c.preview_urls;
// Build Output Specification expects an array, not a Wrangler triggers object.
c.triggers=[];
c.workersDev=false;
c.previewUrls=false;
writeFileSync(path,JSON.stringify(c,null,2));
console.log("Staging configuration guarded; bundle bytes excluding source maps:",bytes);
