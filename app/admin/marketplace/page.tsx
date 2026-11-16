import {notFound} from "next/navigation";
import Link from "next/link";
import {requiredProfile} from "@/lib/auth/profile";
import {moderationWriter} from "@/lib/moderation/writer";
import {reviewMarketplaceListing,dismissMarketplaceReport} from "@/lib/moderation/marketplace-actions";
export const metadata={title:"Marketplace moderation | Sera",robots:{index:false,follow:false}};
export const dynamic="force-dynamic";
export default async function MarketplaceModeration(){
 const {user}=await requiredProfile("/admin/marketplace");
 if(!user.email_confirmed_at||!["admin","moderator"].includes(String(user.app_metadata?.role??"")))notFound();
 const db=moderationWriter();if(!db)return <main><h1>Marketplace moderation</h1><p>Moderation is unavailable.</p></main>;
 const [pending,reports]=await Promise.all([
  db.from("sera_market_listings").select("id,owner_id,title,description,category,location,price_etb,status,photo_expected").eq("status","pending").order("created_at",{ascending:true}).limit(50),
  db.from("sera_market_reports").select("id,listing_id,reason,details,created_at").is("resolved_at",null).order("created_at",{ascending:true}).limit(50)
 ]);
 const reportedIds=[...new Set((reports.data??[]).map(r=>r.listing_id))];
 const reported=reportedIds.length?await db.from("sera_market_listings").select("id,owner_id,title,description,category,location,price_etb,status,photo_expected").in("id",reportedIds):{data:[],error:null};
 const listings=[...new Map([...(pending.data??[]),...(reported.data??[])].map(j=>[j.id,j])).values()];
 return <main className="sera-network network-app sera-moderation">
  <h1>Marketplace moderation</h1><Link href="/admin/moderation">Trust &amp; safety workspace</Link>
  <p>Review pending listings and reported items. Each decision is recorded. Do not approve a listing you own.</p>
  {(pending.error||reports.error||reported.error)&&<p role="alert">Marketplace moderation data is unavailable. Verify the production schema before reviewing.</p>}
  <div style={{display:"grid",gap:16}}>
   {await Promise.all(listings.map(async j=>{
    const own=j.owner_id===user.id;
    const photo=j.photo_expected?await db.storage.from("sera-market-private").createSignedUrl(j.owner_id+"/"+j.id+"/cover.jpg",60):null;
    const related=(reports.data??[]).filter(r=>r.listing_id===j.id);
    return <article className="sera-moderation-report" key={j.id}>
     <strong>{j.title} · {j.status}</strong><p>{j.category} · {j.location} · {j.price_etb} ETB</p><p style={{whiteSpace:"pre-wrap"}}>{j.description}</p>
     {j.photo_expected&&(photo?.data?.signedUrl?<a href={photo.data.signedUrl} target="_blank" rel="noreferrer">Inspect private cover photo</a>:<p>Cover unavailable. Do not approve until it is uploaded.</p>)}
     {related.map(r=><section key={r.id}><strong>Report: {r.reason}</strong><p style={{whiteSpace:"pre-wrap"}}>{r.details}</p>{!own&&<form action={dismissMarketplaceReport}><input type="hidden" name="report" value={r.id}/><button className="network-button" type="submit">Dismiss report</button></form>}</section>)}
     {!own&&["pending","active"].includes(j.status)&&<form action={reviewMarketplaceListing} className="sera-moderation-form">
      <input type="hidden" name="listing" value={j.id}/><label htmlFor={"decision-"+j.id}>Decision</label>
      <select id={"decision-"+j.id} name="decision" defaultValue="rejected">{j.status==="pending"&&(!j.photo_expected||photo?.data?.signedUrl)&&<option value="active">Approve listing</option>}<option value="rejected">Reject listing</option></select>
      <label htmlFor={"reason-"+j.id}>Internal reason</label><textarea id={"reason-"+j.id} name="reason" required minLength={3} maxLength={1000} rows={3}/>
      <button className="network-button" type="submit">Apply decision</button>
     </form>}
    </article>;
   }))}
   {!listings.length&&!pending.error&&!reports.error&&<p>No pending listings or unresolved reports.</p>}
  </div>
 </main>;
}
