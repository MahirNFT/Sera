import { NextRequest, NextResponse } from "next/server";
import { createClient } from "@supabase/supabase-js";
import { moderationEnabled, screenSubmission } from "@/lib/moderation/screen";
import { moderationWriter, securePublishingConfigured } from "@/lib/moderation/writer";
import { uuid } from "@/lib/social/validation";
import { COMMENT_ATTACHMENT_ERROR, validNativeTextCommentPayload } from "@/lib/social/comment-policy";

export const runtime = "nodejs";

export async function POST(request: NextRequest) {
  const bearer = request.headers.get("authorization") || "";
  if (!/^Bearer [A-Za-z0-9._~-]+$/.test(bearer))
    return NextResponse.json({ error: "Authentication required." }, { status: 401 });
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const key = process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
  if (!url || !key || (moderationEnabled() && !securePublishingConfigured()))
    return NextResponse.json({ error: "Secure commenting is temporarily unavailable." }, { status: 503 });
  const client = createClient(url, key, {
    global: { headers: { Authorization: bearer } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: authError } = await client.auth.getUser(bearer.slice(7));
  if (authError || !user?.email_confirmed_at)
    return NextResponse.json({ error: "A verified account is required." }, { status: 401 });
  let payload: unknown;
  try { payload = await request.json(); } catch {
    return NextResponse.json({ error: "Invalid request." }, { status: 400 });
  }
  if (!payload || typeof payload !== "object" || Array.isArray(payload))
    return NextResponse.json({ error: "Invalid request." }, { status: 400 });
  const input = payload as Record<string, unknown>;
  if (!validNativeTextCommentPayload(input))
    return NextResponse.json({ error: COMMENT_ATTACHMENT_ERROR }, { status: 400 });
  const postId = input.post_id;
  const parentId = input.parent_id ?? null;
  const action=input.action??"create";
  const body = typeof input.body === "string" ? input.body.trim() : "";
  if (!uuid(postId) || (parentId !== null && !uuid(parentId)) || !["create","edit","delete"].includes(String(action)) || (action!=="create"&&!uuid(input.comment_id)) || (action!=="delete"&&(!body||body.length>2000)))
    return NextResponse.json({ error: "Check the comment (1–2,000 characters)." }, { status: 400 });
  const { data: post, error: postError } = await client.from("posts").select("id").eq("id", postId).eq("status", "published").maybeSingle();
  if (postError || !post)
    return NextResponse.json({ error: "This post is unavailable." }, { status: 404 });
  if(action==="delete"){const result=await client.from("post_comments").delete().eq("id",input.comment_id).eq("post_id",postId).eq("author_id",user.id).select("id").maybeSingle();return result.error||!result.data?NextResponse.json({error:"Comment unavailable."},{status:403}):NextResponse.json({success:true});}
  if(action==="edit"){const owned=await client.from("post_comments").select("id").eq("id",input.comment_id).eq("post_id",postId).eq("author_id",user.id).maybeSingle();if(!owned.data||owned.error)return NextResponse.json({error:"Comment unavailable."},{status:403});}
  if (parentId) {
    const { data: parent, error: parentError } = await client.from("post_comments").select("id").eq("id", parentId).eq("post_id", postId).maybeSingle();
    if (parentError || !parent)
      return NextResponse.json({ error: "Parent comment is unavailable." }, { status: 404 });
  }
  const verdict = await screenSubmission({ kind: "idea", title: "", body, quote_source: "", category: "", skills: [] }, []);
  if (verdict.verdict !== "approved")
    return NextResponse.json({ error: verdict.verdict === "rejected" ? "Comment may violate community guidelines." : "Safety screening is unavailable. Nothing was published." }, { status: verdict.verdict === "rejected" ? 422 : 503 });
  const writer = moderationEnabled() ? moderationWriter() : client;
  if (!writer) return NextResponse.json({ error: "Secure commenting unavailable." }, { status: 503 });
  if(action==="edit"){const r=await writer.from("post_comments").update({body}).eq("id",input.comment_id).eq("post_id",postId).eq("author_id",user.id).select("id").maybeSingle();return r.error||!r.data?NextResponse.json({error:"Could not save comment."},{status:409}):NextResponse.json({success:true});}
  const { error } = await writer.from("post_comments").insert({ post_id: postId, parent_id: parentId, body, ...(moderationEnabled()?{author_id:user.id}:{}) });
  if (error) return NextResponse.json({ error: "Unable to publish comment. Please retry." }, { status: 409 });
  return NextResponse.json({ success: true }, { status: 201, headers: { "Cache-Control": "no-store" } });
}
