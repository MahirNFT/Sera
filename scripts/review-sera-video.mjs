/** Trusted local operator only. Not an HTTP endpoint. No automatic approval. */
import { createClient } from "@supabase/supabase-js";
import { writeFile } from "node:fs/promises";
import { resolve } from "node:path";
const [action, id, ...rest] = process.argv.slice(2);
if (!process.env.SUPABASE_URL || !process.env.SUPABASE_SERVICE_ROLE_KEY)
  throw new Error("Server-only worker credentials required.");
const db = createClient(process.env.SUPABASE_URL, process.env.SUPABASE_SERVICE_ROLE_KEY,
  {auth:{persistSession:false,autoRefreshToken:false}});
const fail = error => { if(error) throw new Error(error.message || String(error)); };
if (action === "list") {
  const {data,error}=await db.from("sera_videos").select("id,caption,duration_seconds,processed_byte_size,processed_at")
    .eq("status","pending_review").order("processed_at").limit(20);
  fail(error); console.log(JSON.stringify(data,null,2));
} else if (action === "disable-intake") {
  fail((await db.rpc("sera_video_set_intake",{p_enabled:false})).error);
  console.log("Video intake disabled.");
} else if (action === "enable-intake") {
  if (!process.stdin.isTTY || id !== "VERIFIED-STAGING")
    throw new Error("Enable only from an interactive, verified staging environment.");
  fail((await db.rpc("sera_video_set_intake",{p_enabled:true})).error);
  console.log("Intake enabled while worker heartbeat is fresh.");
} else {
  if (!/^[a-f0-9-]{36}$/i.test(id || "")) throw new Error("Valid video UUID required.");
  const {data:row,error}=await db.from("sera_videos")
    .select("id,status,processed_storage_path,processed_byte_size").eq("id",id).maybeSingle();
  fail(error);
  if(!row || row.status!=="pending_review" || !row.processed_storage_path)throw new Error("No review-ready clip.");
  if(action==="inspect"){
    if(!process.stdin.isTTY || !rest[0])throw new Error("Use an interactive operator terminal and local output filename.");
    const {data:blob,error:downloadError}=await db.storage.from("sera-video-processed").download(row.processed_storage_path);
    fail(downloadError);
    if(!blob||blob.size!==Number(row.processed_byte_size))throw new Error("Rendition size mismatch.");
    await writeFile(resolve(rest[0]),new Uint8Array(await blob.arrayBuffer()),{mode:0o600,flag:"wx"});
    console.log("Private review file downloaded. Review video, audio, caption and rights before deciding; remove local copy afterward.");
  } else if(action==="approve" || action==="reject"){
    const reviewer=process.env.SERA_VIDEO_REVIEWER?.trim();
    const reason=rest.slice(1).join(" ").trim();
    if(!process.stdin.isTTY || rest[0]!=="REVIEWED" || !reviewer || !reason)
      throw new Error("Interactive human review, named operator and reason required.");
    fail((await db.rpc("sera_video_review",{p_id:id,p_decision:action==="approve"?"published":"rejected",p_reviewer:reviewer,p_reason:reason})).error);
    console.log("Decision recorded with audit trail.");
  } else throw new Error("Use list, inspect, approve, reject, enable-intake or disable-intake.");
}
