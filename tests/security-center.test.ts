import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";

const securityPage = readFileSync("app/settings/security/page.tsx", "utf8");
const securityClient = readFileSync("components/security/security-center.tsx", "utf8");
const securityAction = readFileSync("lib/security/actions.ts", "utf8");
const androidScreen = readFileSync(
  "android-native/app/src/main/java/et/sera/nativeapp/SeraNativeSecurityCenter.kt",
  "utf8",
);

test("Sera Security requires an authenticated verified profile", () => {
  assert.match(securityPage, /requiredProfile\("\/settings\/security"\)/);
  assert.match(securityPage, /auth\.mfa\.listFactors\(\)/);
  assert.match(securityPage, /getAuthenticatorAssuranceLevel\(\)/);
});

test("remote session sign-out cannot claim instantaneous access-token revocation", () => {
  assert.match(securityAction, /auth\.signOut\(\{ scope: "others" \}\)/);
  assert.match(securityAction, /nextLevel === "aal2"/);
  assert.match(securityAction, /access tokens may remain valid until they expire/);
});

test("security settings are translated in English, Amharic and Afaan Oromo", () => {
  assert.match(securityClient, /en: \{/);
  assert.match(securityClient, /am: \{/);
  assert.match(securityClient, /om: \{/);
  assert.match(securityClient, /useSera\(\)/);
});

test("native device lock is real; unsupported remote protections remain unavailable", () => {
  assert.match(securityClient, /not yet available/);
  assert.match(securityClient, /not available here/);
  assert.match(androidScreen, /SeraDeviceSecuritySettings\(/);
  assert.doesNotMatch(androidScreen, /not active in this release/);
  assert.match(androidScreen, /SeraNativeChangePassword\(/);
});
