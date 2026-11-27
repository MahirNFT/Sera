import test from "node:test";
import assert from "node:assert/strict";
import {privateVariantKey,validPrivateVariantKey,privateVariantOrigin,validWebpVariant,readBoundedVariant,MAX_VARIANT_BYTES} from "../lib/social/private-media-variant-policy";
const webp=Uint8Array.from([82,73,70,70,4,0,0,0,87,69,66,80]);
test("private variants are keyed by source bytes, path and width",()=>{
 const key=privateVariantKey("a",webp,480);
 assert.equal(key,privateVariantKey("a",webp,480));assert.ok(validPrivateVariantKey(key));
 assert.notEqual(key,privateVariantKey("b",webp,480));
 assert.notEqual(key,privateVariantKey("a",webp,800));
 assert.notEqual(key,privateVariantKey("a",Uint8Array.of(1),480));
 assert.equal(validPrivateVariantKey("../secret/480"),false);
});
test("private media service is pinned to its exact HTTPS origin",()=>{
 const host="sera-private-media.eddieaman475.workers.dev";
 assert.equal(privateVariantOrigin("https://"+host),"https://"+host);
 for(const url of ["http://"+host,"https://"+host+".example.org","https://"+host+":444","https://"+host+"/other","https://"+host+"?q=x","https://x@"+host])assert.equal(privateVariantOrigin(url),null);
});
test("bounded variant reader rejects invalid MIME, magic, size and length",async()=>{
 const res=(data:Uint8Array,headers:Record<string,string>={})=>new Response(new Uint8Array(data),{headers:{"content-type":"image/webp",...headers}});
 assert.ok(validWebpVariant(webp));assert.deepEqual(await readBoundedVariant(res(webp)),webp);
 assert.equal(await readBoundedVariant(res(webp,{"content-type":"text/html"})),null);
 assert.equal(await readBoundedVariant(res(new Uint8Array(12))),null);
 assert.equal(await readBoundedVariant(res(webp,{"content-length":"13"})),null);
 assert.equal(await readBoundedVariant(res(new Uint8Array(MAX_VARIANT_BYTES+1))),null);
 assert.equal(await readBoundedVariant(res(webp,{"content-length":String(MAX_VARIANT_BYTES+1)})),null);
});
