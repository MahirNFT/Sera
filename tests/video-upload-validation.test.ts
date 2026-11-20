import test from "node:test";
import assert from "node:assert/strict";
import { validDuration, validVideoInput, validVideoPath, VIDEO_MAX_BYTES } from "../lib/video/validation";
test("video validation requires MP4, nonzero bytes, and upload cap",()=>{
  assert.equal(validVideoInput(500,"video/mp4"),true);
  assert.equal(validVideoInput(0,"video/mp4"),false);
  assert.equal(validVideoInput(VIDEO_MAX_BYTES+1,"video/mp4"),false);
  assert.equal(validVideoInput(300,"video/webm"),false);
});
test("video path may reference only the signed-in creator folder",()=>{
 const a="11111111-1111-4111-8111-111111111111";
 const b="22222222-2222-4222-8222-222222222222";
 assert.equal(validVideoPath(a+"/"+b+".mp4",a),true);
 assert.equal(validVideoPath(b+"/"+a+".mp4",a),false);
 assert.equal(validVideoPath(a+"/../"+b+".mp4",a),false);
});
test("video duration is bounded",()=>{
 assert.equal(validDuration(1),true);
 assert.equal(validDuration(120),true);
 assert.equal(validDuration(121),false);
 assert.equal(validDuration(NaN),false);
});
