import test from "node:test";
import assert from "node:assert/strict";
import {voiceText} from "../lib/network/voice-i18n";
test("voice controls, lifecycle and summary are available in all three languages",()=>{
 for(const label of ["Voice call","Answer","Decline","Mute","End call","Connected","Reconnecting…","Call ended","Call again","Recent calls","Finding secure connection…","Enable call audio","Allow microphone access when you answer, if prompted.","Adaptive · Recommended","Tap to answer","Sera can ring while closed when call notifications are enabled and the phone has internet. If the phone is offline, the call appears as missed."]){
   assert.equal(voiceText("en",label),label);
   assert.notEqual(voiceText("am",label),label);
   assert.notEqual(voiceText("om",label),label);
 }
 assert.equal(voiceText("om","01:23"),"01:23");
 assert.equal(voiceText("am","unknown diagnostic"),"unknown diagnostic");
});
