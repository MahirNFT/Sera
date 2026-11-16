"use server";
import {serverClient} from "@/lib/supabase/server";
import {moderationWriter} from "@/lib/moderation/writer";
import {revalidatePath} from "next/cache";
const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
async function moderator(){
 const db=await serverClient();
 const {data:{user}}=await db.auth.getUser();
 if(!user?.email_confirmed_at||!["admin","moderator"].includes(String(user.app_metadata?.role??"")))throw new Error("Moderator access required");
 const writer=moderationWriter();
 if(!writer)throw new Error("Marketplace moderation unavailable");
 return {writer,id:user.id};
}
export async function reviewMarketplaceListing(form:FormData){
 const {writer,id}=await moderator();
 const listing=String(form.get("listing")??""),decision=String(form.get("decision")??""),reason=String(form.get("reason")??"").trim();
 if(!uuid.test(listing)||!["active","rejected"].includes(decision)||reason.length<3||reason.length>1000)throw new Error("Invalid decision");
 const {error}=await writer.rpc("sera_market_review",{p_id:listing,p_moderator:id,p_decision:decision,p_reason:reason});
 if(error)throw new Error("Review could not be applied. Check listing state and cover availability.");
 revalidatePath("/admin/marketplace");
}
export async function dismissMarketplaceReport(form:FormData){
 const {writer,id}=await moderator();
 const report=String(form.get("report")??"");
 if(!uuid.test(report))throw new Error("Invalid report");
 const {error}=await writer.rpc("sera_market_dismiss_report",{p_report:report,p_moderator:id});
 if(error)throw new Error("Report could not be resolved.");
 revalidatePath("/admin/marketplace");
}
