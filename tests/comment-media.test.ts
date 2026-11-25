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
