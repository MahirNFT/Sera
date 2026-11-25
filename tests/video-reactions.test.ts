import test from "node:test";
import assert from "node:assert/strict";
import {videoReactions,validVideoReaction,validVideoId,tapVideoReaction} from "../lib/video/reactions";
test("six reactions and heart default",()=>{assert.equal(videoReactions.length,6);assert.equal(new Set(videoReactions.map(r=>r.key)).size,6);assert.equal(tapVideoReaction(null),"love");for(const r of videoReactions){assert.equal(tapVideoReaction(r.key),null);assert.ok(validVideoReaction(r.key));}assert.equal(validVideoReaction("unknown"),false);assert.equal(validVideoReaction(null),false);});
test("validates exact video UUID",()=>{assert.ok(validVideoId("00000000-0000-0000-0000-000000000001"));assert.equal(validVideoId("abc"),false);assert.equal(validVideoId(null),false);});
