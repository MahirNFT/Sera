import { NextResponse } from "next/server";
import { randomUUID } from "node:crypto";
import { currentUser, serverClient } from "@/lib/supabase/server";
import { VIDEO_BUCKET, VIDEO_CAPTION_MAX, VIDEO_MIME, validDuration, validVideoInput, validVideoPath } from "@/lib/video/validation";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";
const headers = { "Cache-Control": "private, no-store" };
const fail = (error: string, status: number) => NextResponse.json({ error }, { status, headers });

export async function POST(request: Request) {
  const origin = request.headers.get("origin");
  if (origin && origin !== new URL(request.url).origin) return fail("Invalid request origin.", 403);
  if (!request.headers.get("content-type")?.startsWith("application/json")) return fail("Expected JSON.", 415);
  const user = await currentUser();
  if (!user?.email_confirmed_at) return fail("Sign in with a verified account.", 401);
  const db = await serverClient();
  let payload: Record<string, unknown>;
  try {
    const raw = await request.text();
    if (raw.length > 5000) return fail("Request too large.", 413);
    payload = JSON.parse(raw) as Record<string, unknown>;
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) return fail("Invalid request.", 400);
  } catch { return fail("Invalid JSON.", 400); }
  if (payload.action === "reserve") {
    if (process.env.SERA_VIDEO_PROCESSING_READY !== "true") return fail("Video processing is not yet available. Please try again when the pilot opens.", 503);
    if (!validVideoInput(payload.size, payload.mime)) return fail("Select an MP4 video no larger than 40 MB.", 400);
    const since = new Date(Date.now() - 86_400_000).toISOString();
    const quota = await db.from("sera_videos").select("id", { count: "exact", head: true })
      .eq("author_id", user.id).gte("created_at", since);
    if (quota.error) return fail("Video uploads are not yet configured.", 503);
    if ((quota.count ?? 10) >= 10) return fail("Daily upload limit reached. Try again tomorrow.", 429);
    const id = randomUUID(), path = user.id + "/" + id + ".mp4";
    const row = await db.from("sera_videos").insert({
      id, author_id: user.id, storage_path: path, mime_type: VIDEO_MIME, byte_size: payload.size,
    }).select("id").single();
    if (row.error) return fail("Could not prepare your upload.", 503);
    const signed = await db.storage.from(VIDEO_BUCKET).createSignedUploadUrl(path);
    if (signed.error || !signed.data?.token) {
      await db.from("sera_videos").delete().eq("id", id).eq("author_id", user.id);
      return fail("Could not prepare secure video upload.", 503);
    }
    return NextResponse.json({ id, path, token: signed.data.token }, { headers });
  }
  if (payload.action === "finish") {
    const { id, path, size, mime, caption, duration } = payload;
    if (typeof id !== "string" || !/^[0-9a-f-]{36}$/i.test(id) || !validVideoPath(path, user.id) ||
        path !== user.id + "/" + id + ".mp4" || !validVideoInput(size, mime) ||
        !validDuration(duration) || typeof caption !== "string" || caption.length > VIDEO_CAPTION_MAX)
      return fail("Invalid video details.", 400);
    const stored = await db.storage.from(VIDEO_BUCKET).info(path);
    if (stored.error || !stored.data) return fail("Video upload has not finished.", 409);
    // Never trust the size reported by the browser. The future processor also
    // verifies the actual media bytes and duration using a decoder/ffprobe.
    if (stored.data.size !== size) return fail("Uploaded file size does not match. Please retry.", 409);
    const row = await db.from("sera_videos")
      .update({ caption: caption.trim(), duration_seconds: duration, status: "processing" })
      .eq("id", id).eq("author_id", user.id).eq("storage_path", path)
      .eq("mime_type", VIDEO_MIME).eq("byte_size", size).eq("status", "reserved")
      .select("id").maybeSingle();
    if (row.error || !row.data) return fail("Video could not be queued for processing. Please retry.", 409);
    return NextResponse.json({ id: row.data.id, status: "processing" }, { headers });
  }
  return fail("Unknown video action.", 400);
}
