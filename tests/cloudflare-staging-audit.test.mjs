import {test} from "node:test";
import assert from "node:assert/strict";
import {validateStaging} from "../scripts/audit-cloudflare-staging.mjs";
const fixture=()=>({settings:{bindings:[{name:"ASSETS",type:"assets"},...["NEXT_PUBLIC_SUPABASE_URL","NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY","SERA_ACCOUNT_REGISTRATION","SERA_SEO_INDEXING"].map(name=>({name,type:"secret_text"}))]},subdomain:{enabled:false,previews_enabled:false},domains:[],deployments:{deployments:[{id:"fixture",versions:[{version_id:"00000000-0000-4000-8000-000000000001",percentage:100}]}]}});
test("isolated deployment passes metadata audit",()=>assert.equal(validateStaging(fixture()).publicEndpointsDisabled,true));
test("public worker or preview fails",()=>{for(const key of ["enabled","previews_enabled"]){const x=fixture();x.subdomain[key]=true;assert.throws(()=>validateStaging(x));}});
test("unexpected privileged binding or custom domain fails",()=>{const x=fixture();x.settings.bindings.push({name:"SUPABASE_SERVICE_ROLE_KEY",type:"secret_text"});assert.throws(()=>validateStaging(x));const y=fixture();y.domains.push({service:"sera-web-staging"});assert.throws(()=>validateStaging(y));});
test("missing expected binding or traffic split fails",()=>{const x=fixture();x.settings.bindings.pop();assert.throws(()=>validateStaging(x));const y=fixture();y.deployments.deployments[0].versions[0].percentage=50;assert.throws(()=>validateStaging(y));});
