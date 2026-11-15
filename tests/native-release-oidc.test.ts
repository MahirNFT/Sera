import test from "node:test";
import assert from "node:assert/strict";
import { isSeraReleaseIdentity } from "../lib/native-release-oidc";
const now=100000;
const ref="refs/heads/release/sera-stable-integration";
const claims={iss:"https://token.actions.githubusercontent.com",aud:"sera-android-release-storage",repository:"Mahiruni/Sera",repository_id:"1449254410",ref,workflow_ref:"Mahiruni/Sera/.github/workflows/sera-native-release.yml@"+ref,sub:"repo:Mahiruni/Sera:ref:"+ref,event_name:"push",exp:now+300,iat:now-5,nbf:now-5};
test("only approved Sera release workflow identities",()=>{
  assert.equal(isSeraReleaseIdentity(claims,now),true);
  for (const patch of [{repository_id:"1"},{ref:"refs/heads/feature"},{aud:"wrong"},{event_name:"pull_request"},{workflow_ref:"bad"},{exp:now-1},{sub:"repo:Mahiruni/Sera:pull_request"}]) assert.equal(isSeraReleaseIdentity({...claims,...patch},now),false);
});
