import { NextResponse } from "next/server";
import { createClient } from "@supabase/supabase-js";
import { createHash } from "node:crypto";
import { androidAssetUrl, parseAndroidManifest, readAndroidManifest } from "@/lib/native-release-distribution";
import { verifySeraReleaseToken } from "@/lib/native-release-oidc";
export const runtime = "nodejs";
export const dynamic = "force-dynamic";
export const maxDuration = 60;
const BUCKET = "sera-android-releases";
const MIME = "application/vnd.android.package-archive";
const keys = ["universal","arm64-v8a","armeabi-v7a","x86","x86_64"] as const;
const response = (body: object, status=200) => NextResponse.json(body,{status,headers:{"Cache-Control":"no-store"}});
const filename = (version: string,key: string) => "releases/"+version+"/SERA-"+version+(key==="universal"?"":"-"+key)+".apk";
export async function POST(request: Request) {
  if (!await verifySeraReleaseToken(request.headers.get("authorization"))) return response({error:"Unauthorized"},401);
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL || process.env.SUPABASE_URL;
  const secret = process.env.SERA_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !secret) return response({error:"Storage not configured"},503);
  const client = createClient(url,secret,{auth:{persistSession:false,autoRefreshToken:false}});
  const bucket = client.storage.from(BUCKET);
  try {
    const raw = await request.text();
    if (raw.length>12000) return response({error:"Manifest too large"},413);
    const body = JSON.parse(raw);
    const manifest = parseAndroidManifest(body.manifest);
    if (!manifest || !["prepare","publish"].includes(body.action)) return response({error:"Invalid release request"},400);
    const {versionName,versionCode,assets} = manifest;
    const latest = await readAndroidManifest();
    if (latest && (versionCode < latest.versionCode || (versionCode === latest.versionCode && versionName !== latest.versionName))) return response({error:"Release version cannot regress"},409);
    const existing = await readAndroidManifest(versionName);
    if (existing && JSON.stringify(existing.assets)!==JSON.stringify(assets)) return response({error:"Immutable release mismatch"},409);
    if (body.action === "prepare") {
      const info = await client.storage.getBucket(BUCKET);
      if (info.error) {
        const created = await client.storage.createBucket(BUCKET,{public:true,fileSizeLimit:50_000_000,allowedMimeTypes:[MIME,"application/json"]});
        if (created.error) return response({error:"Release storage unavailable"},503);
      } else if (!info.data.public) return response({error:"Release bucket must allow public APK reads"},503);
      const uploads: Record<string,string> = {};
      for (const key of keys) {
        const result = await bucket.createSignedUploadUrl(filename(versionName,key),{upsert:false});
        if (result.error || !result.data) {
          // An immutable object may already exist after a retried distribution.
          const check = await fetch(androidAssetUrl(versionName,key),{method:"HEAD",cache:"no-store",signal:AbortSignal.timeout(10000)});
          if (!check.ok) return response({error:"Cannot prepare release asset"},503);
          continue;
        }
        uploads[key] = result.data.signedUrl;
      }
      return response({uploads});
    }
    // Verify every public APK byte before exposing the manifest to devices.
    for (const key of keys) {
      const asset = await fetch(androidAssetUrl(versionName,key),{cache:"no-store",redirect:"error",signal:AbortSignal.timeout(30000)});
      if (!asset.ok || !asset.body) return response({error:"APK not readable: "+key},409);
      const hash = createHash("sha256");
      let size=0;
      const reader=asset.body.getReader();
      try {
        while (true) {
          const {done,value}=await reader.read();
          if (done) break;
          size+=value.byteLength;
          if (size>assets[key].size) { await reader.cancel(); return response({error:"APK size mismatch: "+key},409); }
          hash.update(value);
        }
      } finally {reader.releaseLock();}
      if (size!==assets[key].size || hash.digest("hex")!==assets[key].sha256) return response({error:"APK integrity mismatch: "+key},409);
    }
    const content=JSON.stringify(manifest);
    if (!existing) {
      const saved=await bucket.upload("releases/"+versionName+"/manifest.json",content,{contentType:"application/json",cacheControl:"60",upsert:false});
      if (saved.error) return response({error:"Could not save immutable release manifest"},503);
    }
    const saved=await bucket.upload("latest.json",content,{contentType:"application/json",cacheControl:"0",upsert:true});
    if (saved.error) return response({error:"Could not activate update manifest"},503);
    return response({available:true,versionName,versionCode});
  } catch {return response({error:"Distribution temporarily unavailable"},503);}
}
