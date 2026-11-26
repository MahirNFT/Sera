import assert from "node:assert/strict";
import {mkdir} from "node:fs/promises";
import {chromium,webkit,devices} from "@playwright/test";
const base=process.env.SERA_E2E_BASE_URL||"http://127.0.0.1:3000";
await mkdir("test-results/pwa-device",{recursive:true});
const scenarios=[
 ["compact-android",chromium,{viewport:{width:320,height:640},isMobile:true,hasTouch:true,deviceScaleFactor:2}],
 ["android",chromium,devices["Pixel 7"]],
 ["iphone",webkit,devices["iPhone 13"]],
 ["ipad",webkit,devices["iPad Mini"]],
 ["desktop",chromium,{viewport:{width:1440,height:900}}]
];
for(const [name,engine,options] of scenarios){
 const browser=await engine.launch();
 try{
  const page=await browser.newPage(options);
  for(const route of ["/","/sign-in"]){
   const response=await page.goto(base+route,{waitUntil:"domcontentloaded"});
   assert.ok(response?.ok(),name+" "+route+" response");
   await page.locator("body").waitFor();
   await page.evaluate(()=>document.fonts.ready);
   assert.equal(await page.locator('meta[name="viewport"]').count(),1);
   assert.equal(await page.locator('link[rel="manifest"]').getAttribute("href"),"/manifest.webmanifest");
   const width=await page.evaluate(()=>({scroll:document.documentElement.scrollWidth,client:document.documentElement.clientWidth}));
   assert.ok(width.scroll<=width.client+2,name+" "+route+" horizontal overflow: "+JSON.stringify(width));
   const install=page.locator(".sera-pwa-install:visible").first();
   await install.waitFor({state:"visible"});
   const button=install.locator("button").first();
   const bounds=await button.boundingBox();
   assert.ok(bounds&&bounds.height>=44,name+" install target too small");
   await button.click();
   await page.screenshot({path:"test-results/pwa-device/"+name+(route==="/"?"-home":"-signin")+".png",fullPage:true});
  }
  const manifest=await page.request.get(base+"/manifest.webmanifest");
  assert.ok(manifest.ok());const body=await manifest.json();
  assert.equal(body.display,"standalone");
  for(const path of ["/pwa/icon-192.png","/pwa/icon-512.png","/pwa/apple-touch-icon.png","/sera-firebase-sw.js","/pwa/offline.html"]){
   const response=await page.request.get(base+path);assert.ok(response.ok(),name+" "+path);
  }
  if(engine===chromium){
   await page.waitForFunction(async()=>!!(await navigator.serviceWorker.getRegistration())?.active,{},{timeout:20000});
   await page.context().setOffline(true);
   await page.goto(base+"/offline-check",{waitUntil:"domcontentloaded"});
   assert.match(await page.locator("body").innerText(),/Sera is offline/);
   await page.context().setOffline(false);
  }
  console.log("PASS",name);
 }finally{await browser.close();}
}
