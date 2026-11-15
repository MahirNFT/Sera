import { readFile } from "node:fs/promises";
import { createHash } from "node:crypto";
const version=process.argv[2];
const code=Number(process.argv[3]);
const dir=process.argv[4]||"release-output";
if (!/^\d+\.\d+\.\d+$/.test(version||"") || !Number.isSafeInteger(code)||code<2) throw new Error("Invalid release version");
const endpoint="https://sera.hisabtech.com/api/native/updates/publish";
const storage="https://okegwojigrtxadvgxpwm.supabase.co";
const keys=["universal","arm64-v8a","armeabi-v7a","x86","x86_64"];
const files={};const assets={};
for(const key of keys){
  const name="SERA-"+version+(key==="universal"?"":"-"+key)+".apk";
  const bytes=await readFile(dir+"/"+name);
  const digest=createHash("sha256").update(bytes).digest("hex");
  const expected=(await readFile(dir+"/"+name+".sha256","utf8")).trim().split(/\s+/)[0];
  if(expected!==digest)throw new Error("Release checksum mismatch: "+name);
  files[key]=bytes;assets[key]={sha256:digest,size:bytes.length};
}
const notes=process.env.SERA_RELEASE_NOTES||"";
const highlights=notes.split("\n").filter(x=>x.startsWith("Highlight: ")).map(x=>x.slice(11).trim()).filter(x=>x.length<=48&&x.split(/\s+/).length<=4&&/^[a-zA-Z0-9 &-]+$/.test(x)).slice(0,8);
const manifest={versionName:version,versionCode:code,assets,highlights};
async function authorize(){
 const u=new URL(process.env.ACTIONS_ID_TOKEN_REQUEST_URL);
 u.searchParams.set("audience","sera-android-release-storage");
 const r=await fetch(u,{headers:{Authorization:"Bearer "+process.env.ACTIONS_ID_TOKEN_REQUEST_TOKEN}});
 if(!r.ok)throw new Error("GitHub OIDC token unavailable");
 return (await r.json()).value;
}
async function call(action){
 const token=await authorize();
 const r=await fetch(endpoint,{method:"POST",headers:{Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify({action,manifest}),signal:AbortSignal.timeout(90000)});
 const body=await r.json();
 if(!r.ok)throw new Error("Distribution "+action+" failed: "+JSON.stringify(body));
 return body;
}
const {uploads}=await call("prepare");
for(const key of keys){
 if(!uploads[key])continue;
 const u=new URL(uploads[key]);
 if(u.origin!==storage||!u.pathname.startsWith("/storage/v1/object/upload/sign/sera-android-releases/releases/"+version+"/"))throw new Error("Unexpected storage URL");
 const r=await fetch(u,{method:"PUT",headers:{"Content-Type":"application/vnd.android.package-archive","Cache-Control":"max-age=31536000","x-upsert":"false"},body:files[key],signal:AbortSignal.timeout(120000)});
 if(!r.ok){
   // Retry may encounter the already uploaded immutable object. Verify exact bytes.
   const asset=await fetch(storage+"/storage/v1/object/public/sera-android-releases/releases/"+version+"/SERA-"+version+(key==="universal"?"":"-"+key)+".apk");
   if(!asset.ok||createHash("sha256").update(Buffer.from(await asset.arrayBuffer())).digest("hex")!==assets[key].sha256)throw new Error("APK upload failed: "+key+" ("+r.status+")");
 }
}
await call("publish");
for(const key of keys){
 const r=await fetch("https://sera.hisabtech.com/api/native/updates",{headers:{"X-Sera-Distribution":"first-party-v1","X-Sera-ABI":key},cache:"no-store"});
 const meta=await r.json();
 if(!r.ok||!meta.available||meta.versionCode!==code||meta.versionName!==version||meta.sha256!==assets[key].sha256)throw new Error("Update feed mismatch: "+key);
 const apk=await fetch(meta.apkUrl,{signal:AbortSignal.timeout(120000)});
 if(!apk.ok||createHash("sha256").update(Buffer.from(await apk.arrayBuffer())).digest("hex")!==assets[key].sha256)throw new Error("Public download mismatch: "+key);
}
console.log("Verified public in-app update "+version+" for all APK variants");
