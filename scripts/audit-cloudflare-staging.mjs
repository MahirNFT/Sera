import assert from "node:assert/strict";
import {pathToFileURL} from "node:url";
const account="37e54394b554f4b7a9f03b7e2b0672f4";
const worker="sera-web-staging";
const allowed=new Set(["NEXT_PUBLIC_SUPABASE_URL","NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY","SERA_ACCOUNT_REGISTRATION","SERA_SEO_INDEXING","ASSETS"]);
export function validateStaging({settings,subdomain,deployments,domains}){
  assert.equal(subdomain.enabled,false,"Public workers.dev must be disabled");
  assert.equal(subdomain.previews_enabled,false,"Public previews must be disabled");
  assert.ok(Array.isArray(settings.bindings),"Missing binding inventory");
  const seen=new Set();
  for(const b of settings.bindings){
    assert.ok(allowed.has(b.name),"Unexpected staging binding: "+b.name);
    assert.ok(!seen.has(b.name),"Duplicate binding");seen.add(b.name);
    assert.ok(b.name==="ASSETS"?b.type==="assets":["plain_text","secret_text"].includes(b.type),"Unexpected staging binding type");
  }
  for(const name of allowed)assert.ok(seen.has(name),"Missing expected staging binding: "+name);
  assert.ok(Array.isArray(domains),"Missing domain inventory");
  assert.ok(!domains.some(x=>x.service===worker),"Unexpected custom domain on staging");
  assert.ok(Array.isArray(deployments.deployments)&&deployments.deployments.length>0,"No active deployment");
  const current=deployments.deployments[0];
  assert.equal(current.versions?.length,1,"Unexpected split deployment");
  assert.equal(current.versions[0].percentage,100,"Staging deployment must be a single version");
  assert.match(current.versions[0].version_id,/^[0-9a-f-]{36}$/i);
  return {worker,version:current.versions[0].version_id,deployment:current.id,bindingCount:seen.size,publicEndpointsDisabled:true,customDomains:0};
}
async function main(){
  const token=process.env.CLOUDFLARE_API_TOKEN;
  assert.ok(token,"Missing Cloudflare API token");
  assert.equal(process.env.CLOUDFLARE_ACCOUNT_ID,account,"Wrong Cloudflare account");
  const base="https://api.cloudflare.com/client/v4/accounts/"+account;
  const get=async path=>{
    const response=await fetch(base+path,{headers:{Authorization:"Bearer "+token},signal:AbortSignal.timeout(15000),redirect:"error"});
    assert.ok(response.ok,"Cloudflare audit request failed (HTTP "+response.status+") for "+path);
    const payload=await response.json();assert.equal(payload.success,true,"Cloudflare API rejected audit");
    return payload.result;
  };
  const prefix="/workers/scripts/"+worker;
  const [settings,subdomain,deployments,domains]=await Promise.all([get(prefix+"/settings"),get(prefix+"/subdomain"),get(prefix+"/deployments?per_page=1"),get("/workers/domains?service="+worker)]);
  console.log(JSON.stringify(validateStaging({settings,subdomain,deployments,domains}),null,2));
  console.log("Metadata audit only: zone routes, source identity, protected runtime and authenticated acceptance still required.");
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href)await main();
