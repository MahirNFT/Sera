import test from "node:test";
import assert from "node:assert/strict";
import { clampSheetFraction, snapMessageSheet } from "../lib/sheet-motion";
test("sheet fraction stays inside supported anchors",()=>{assert.equal(clampSheetFraction(.1),.6);assert.equal(clampSheetFraction(2),1);});
test("slow drag uses nearest anchor",()=>{assert.equal(snapMessageSheet(.67,0),.6);assert.equal(snapMessageSheet(.83,0),.9);assert.equal(snapMessageSheet(.98,0),1);});
test("fling moves toward next anchor without overshooting",()=>{assert.equal(snapMessageSheet(.92,-.6),1);assert.equal(snapMessageSheet(.83,.6),.6);assert.equal(snapMessageSheet(1,-1),1);assert.equal(snapMessageSheet(.6,1),.6);});
