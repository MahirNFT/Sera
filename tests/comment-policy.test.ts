import test from "node:test";
import assert from "node:assert/strict";
import { COMMENT_CONTENT_KINDS, COMMENT_IMAGE_MIME_TYPES, validNativeTextCommentPayload, validWebTextCommentPayload } from "../lib/social/comment-policy";
test("comment content allowlist excludes video audio and documents",()=>{
 assert.deepEqual([...COMMENT_CONTENT_KINDS],["text","image","sticker","gif","emoji"]);
 assert.ok(COMMENT_IMAGE_MIME_TYPES.every(m=>m.startsWith("image/")));
});
test("native comment endpoints reject unsupported attachment fields",()=>{
 const input={post_id:"post",body:"Hello ❤️"};
 assert.ok(validNativeTextCommentPayload(input));
 for(const field of ["video","video_url","attachments","media","file","mime_type","audio"])assert.equal(validNativeTextCommentPayload({...input,[field]:"clip.mp4"}),false);
 assert.equal(validNativeTextCommentPayload({...input,body:{video:"clip.mp4"}}),false);
});
test("web comment endpoints reject actual files and unexpected attachment metadata",()=>{
 const data=new FormData();data.set("post_id","post");data.set("body","Hello 👏");
 assert.ok(validWebTextCommentPayload(data));
 data.set("video",new Blob(["fake"],{type:"video/mp4"}),"clip.mp4");
 assert.equal(validWebTextCommentPayload(data),false);
 data.delete("video");data.set("attachment_url","clip.mp4");
 assert.equal(validWebTextCommentPayload(data),false);
});
