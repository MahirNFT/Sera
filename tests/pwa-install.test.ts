import test from "node:test";
import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
test("install manifest has root identity, standalone display and required platform icons",()=>{
 const manifest=JSON.parse(readFileSync("public/manifest.webmanifest","utf8"));
 assert.equal(manifest.id,"/");assert.equal(manifest.scope,"/");assert.equal(manifest.display,"standalone");
 assert.ok(manifest.icons.some((i:{sizes:string})=>i.sizes==="192x192"));
 assert.ok(manifest.icons.some((i:{sizes:string;purpose:string})=>i.sizes==="512x512"&&i.purpose.includes("maskable")));
});
test("one service worker and no private response caching",()=>{
 const worker=readFileSync("public/sera-pwa-worker.js","utf8");
 assert.match(worker,/request.method!=="GET"/);assert.match(worker,/request.mode!=="navigate"/);assert.doesNotMatch(worker,/cache\.put/);
 const route=readFileSync("app/sera-firebase-sw.js/route.ts","utf8");assert.match(route,/sera-pwa-worker.js/);assert.match(route,/sera-notification-worker.js/);
});
