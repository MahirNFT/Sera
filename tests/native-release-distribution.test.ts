import test from "node:test";
import assert from "node:assert/strict";
import { androidAssetUrl, firstPartyAndroidUpdate, parseAndroidManifest } from "../lib/native-release-distribution";
const asset = {sha256: "a".repeat(64), size: 10_000_000};
const valid = {versionName:"1.0.169",versionCode:171,assets:{universal:asset,"arm64-v8a":asset,"armeabi-v7a":asset,x86:asset,x86_64:asset},highlights:["Camera Studio","<invalid>"]};
test("first-party manifest and ABI selection",()=>{
  const m=parseAndroidManifest(valid); assert.ok(m); assert.deepEqual(m.highlights,["Camera Studio"]);
  const a=firstPartyAndroidUpdate(m,"arm64-v8a");
  assert.equal(a.apkUrl,"https://sera.hisabtech.com/downloads/sera-android.apk?version=1.0.169&abi=arm64-v8a");
  assert.equal(a.sha256,asset.sha256);
  assert.equal(firstPartyAndroidUpdate(m,"unknown").apkUrl,"https://sera.hisabtech.com/downloads/sera-android.apk?version=1.0.169");
});
test("invalid manifests fail closed",()=>{
  assert.equal(parseAndroidManifest({...valid,versionName:"../"}),null);
  assert.equal(parseAndroidManifest({...valid,assets:{universal:asset}}),null);
  assert.equal(parseAndroidManifest({...valid,versionCode:0}),null);
  assert.equal(parseAndroidManifest({...valid,assets:{...valid.assets,x86:{...asset,sha256:"bad"}}}),null);
  assert.throws(()=>androidAssetUrl("1.0.169","../"));
});
