import assert from "node:assert/strict";
import {randomUUID} from "node:crypto";
const base=process.env.API_URL;
const anon=process.env.ANON_KEY;
const service=process.env.SERVICE_ROLE_KEY;
assert(base&&/^http:\/\/(127\.0\.0\.1|localhost):\d+$/.test(base),"Only local Supabase is allowed");
assert(anon&&service,"Missing disposable local credentials");
const bucket="sera-market-private";
const jpeg=Buffer.from("/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/2wBDAQkJCQwLDBgNDRgyIRwhMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjL/wAARCAACAAIDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDm6KKK9U+NP//Z","base64");
async function req(path,token,method="GET",body,headers={}){
 return fetch(base+path,{method,headers:{apikey:token===service?service:anon,Authorization:"Bearer "+token,...(body!==undefined?{"Content-Type":"application/json"}:{}),...headers},body:body===undefined?undefined:Buffer.isBuffer(body)?body:JSON.stringify(body),signal:AbortSignal.timeout(15000)});
}
async function ok(response,label){assert(response.ok,label+" HTTP "+response.status+" "+(await response.clone().text()).slice(0,300));return response;}
async function account(){
 const email=randomUUID()+"@example.test",password="LocalQA-"+randomUUID();
 const created=await (await ok(await req("/auth/v1/admin/users",service,"POST",{email,password,email_confirm:true}),"Create local account")).json();
 const login=await (await ok(await req("/auth/v1/token?grant_type=password",anon,"POST",{email,password}),"Sign in")).json();
 return {id:created.id,token:login.access_token};
}
const seller=await account(),buyer=await account(),moderator=await account(),outsider=await account();
await ok(await req("/storage/v1/bucket",service,"POST",{id:bucket,name:bucket,public:false,file_size_limit:2*1024*1024,allowed_mime_types:["image/jpeg"]}),"Create private bucket");
const listing=randomUUID(),path=seller.id+"/"+listing+"/cover.jpg";
const draft={id:listing,title:"Local QA desk",description:"Synthetic test listing, no real users",category:"product",location:"QA city",price_etb:100,photo_expected:true};
await ok(await req("/rest/v1/sera_market_listings",seller.token,"POST",draft),"Create pending listing");
const upload="/storage/v1/object/"+bucket+"/"+path;
const download="/storage/v1/object/authenticated/"+bucket+"/"+path;
const review=decision=>req("/rest/v1/rpc/sera_market_review",service,"POST",{p_id:listing,p_moderator:moderator.id,p_decision:decision,p_reason:"Local QA review"});
assert(!(await review("active")).ok,"Approval without cover succeeded");
assert(!(await req(upload,buyer.token,"POST",jpeg,{"Content-Type":"image/jpeg","x-upsert":"false"})).ok,"Nonowner uploaded cover");
await ok(await req(upload,seller.token,"POST",jpeg,{"Content-Type":"image/jpeg","x-upsert":"false"}),"Seller uploaded cover");
assert(!(await req(upload,seller.token,"PUT",jpeg,{"Content-Type":"image/jpeg","x-upsert":"true"})).ok,"Cover overwritten");
assert(!(await req(download,buyer.token)).ok,"Pending cover leaked");
assert(!(await req("/storage/v1/object/public/"+bucket+"/"+path,anon)).ok,"Private bucket exposed");
const ownerBytes=Buffer.from(await (await ok(await req(download,seller.token),"Owner cover access")).arrayBuffer());
assert(ownerBytes.equals(jpeg),"Owner cover corrupted");
await ok(await review("active"),"Moderator approval");
const buyerBytes=Buffer.from(await (await ok(await req(download,buyer.token),"Approved cover access")).arrayBuffer());
assert(buyerBytes.equals(jpeg),"Approved cover corrupted");
await ok(await req("/rest/v1/sera_market_saved",buyer.token,"POST",{listing_id:listing}),"Save listing");
const leaked=await (await ok(await req("/rest/v1/sera_market_saved?select=listing_id",outsider.token),"Outsider favorites query")).json();
assert.equal(leaked.length,0,"Favorites leaked");
await ok(await req("/rest/v1/sera_market_threads",buyer.token,"POST",{listing_id:listing,seller_id:seller.id,listing_title:draft.title}),"Open seller thread");
const threads=await (await ok(await req("/rest/v1/sera_market_threads?select=id",buyer.token),"Buyer threads")).json();
assert.equal(threads.length,1);
await ok(await req("/rest/v1/sera_market_messages",buyer.token,"POST",{thread_id:threads[0].id,body:"Local synthetic question"}),"Send buyer message");
const sellerMessages=await (await ok(await req("/rest/v1/sera_market_messages?select=id",seller.token),"Seller messages")).json();
assert.equal(sellerMessages.length,1);
const outsiderMessages=await (await ok(await req("/rest/v1/sera_market_messages?select=id",outsider.token),"Outsider messages")).json();
assert.equal(outsiderMessages.length,0);
await ok(await req("/rest/v1/sera_market_reports",buyer.token,"POST",{listing_id:listing,reason:"other",details:"Local QA report"}),"Report listing");
await ok(await review("rejected"),"Moderator rejection");
assert(!(await req(download,buyer.token)).ok,"Rejected cover leaked");
console.log("PASS: real Supabase Auth, REST, private Storage, moderation, favorites and participant messaging");
