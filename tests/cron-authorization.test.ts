import test from "node:test";
import assert from "node:assert/strict";
import {hasCronAuthorization} from "../lib/security/cron-authorization";

test("cron authentication accepts only the exact configured bearer credential", () => {
  assert.equal(hasCronAuthorization("Bearer test-secret","test-secret"),true);
  for(const input of [null,"","test-secret","Bearer wrong","Bearer test-secret ","bearer test-secret","Bearer "+"x".repeat(8192)]) {
    assert.equal(hasCronAuthorization(input,"test-secret"),false);
  }
});
test("cron authentication fails closed for missing or blank configuration", () => {
  for(const secret of [undefined,"","   "]) {
    assert.equal(hasCronAuthorization("Bearer "+(secret??""),secret),false);
  }
});
