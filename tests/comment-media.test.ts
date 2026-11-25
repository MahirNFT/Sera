import test from "node:test";
import assert from "node:assert/strict";
import sharp from "sharp";
import {normalizeCommentMedia,isCommentMediaKind} from "../lib/social/comment-media";
test("normalizes actual image bytes to bounded WebP",async()=>{
 const input=await sharp({create:{width:30,height:20,channels:4,background:"#ff0000"}}).png().toBuffer();
 const image=await normalizeCommentMedia(input,"image","image/png");
 assert.equal(image.mime,"image/webp");
 assert.equal((await sharp(image.bytes).metadata()).format,"webp");
 const sticker=await normalizeCommentMedia(input,"sticker","image/png");
 assert.equal(sticker.mime,"image/webp");
 await assert.rejects(normalizeCommentMedia(input,"image","image/jpeg"));
 await assert.rejects(normalizeCommentMedia(input,"gif","image/gif"));
});
test("rejects video, disguised video and other non-image payloads",async()=>{
 assert.equal(isCommentMediaKind("video"),false);
 await assert.rejects(normalizeCommentMedia(Buffer.from("0000ftypmp42"),"image","image/png"));
 await assert.rejects(normalizeCommentMedia(Buffer.from("0000ftypmp42"),"image","video/mp4"));
 await assert.rejects(normalizeCommentMedia(Buffer.from("<svg/>"),"image","image/svg+xml"));
});

test("real two-frame GIF retains animation, timing and distinct frames after normalization",async()=>{
 const input=Buffer.from("R0lGODlhDAAMAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQADAAAACwAAAAADAAMAAAIFgABCBxIsKDBgwgTKlzIsKHDhxARBgQAIfkEARIAAQAsAAAAAAwADACBAAD/AAAAAAAAAAAACBYAAQgcSLCgwYMIEypcyLChw4cQEQYEADs=","base64");
 const output=await normalizeCommentMedia(input,"gif","image/gif");
 const meta=await sharp(output.bytes,{animated:true}).metadata();
 assert.equal(meta.format,"gif");assert.equal(meta.pages,2);assert.deepEqual(meta.delay,[120,180]);
 const first=await sharp(output.bytes,{page:0}).removeAlpha().raw().toBuffer();
 const second=await sharp(output.bytes,{page:1}).removeAlpha().raw().toBuffer();
 assert.notDeepEqual(first,second);
 await assert.rejects(normalizeCommentMedia(input,"image","image/gif"));
 const still=await sharp({create:{width:12,height:12,channels:3,background:"red"}}).gif().toBuffer();
 await assert.rejects(normalizeCommentMedia(still,"gif","image/gif"));
});
