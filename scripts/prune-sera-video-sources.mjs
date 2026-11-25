/**
 * Sera video source retention cleanup (MANUAL / OPT-IN ONLY).
 *
 * Never runs as part of the web app, upload flow or ordinary worker loop.
 * Dry-run by default. Requires SERA_VIDEO_SOURCE_CLEANUP_ENABLED=true for deletion.
 * Deletes only a published video's original when the private processed copy has
 * been verified and the 30-day processed-media retention window has elapsed.
 */
import { createClient } from "@supabase/supabase-js";

const sourceBucket = "sera-video-media";
const processedBucket = "sera-video-processed";
const minAgeDays = 30;
const enabled = process.env.SERA_VIDEO_SOURCE_CLEANUP_ENABLED === "true";
const url = process.env.SUPABASE_URL;
const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
if (!url || !key) throw new Error("Missing server-only Supabase worker credentials.");
const db = createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false } });
const cutoff = new Date(Date.now() - minAgeDays * 86_400_000).toISOString();
const { data: candidates, error } = await db.from("sera_videos")
  .select("id,author_id,storage_path,processed_storage_path,processed_byte_size,processed_at")
  .eq("status", "published")
  .is("original_deleted_at", null)
  .lt("processed_at", cutoff)
  .not("processed_storage_path", "is", null)
  .limit(20);
if (error) throw new Error("Cannot inspect retained video sources. Check the processing migration.");

let deleted = 0;
for (const video of candidates || []) {
  const sourcePath = video.author_id + "/" + video.id + ".mp4";
  const processedPrefix = video.author_id + "/" + video.id + "/";
  if (
    video.storage_path !== sourcePath ||
    !video.processed_storage_path?.startsWith(processedPrefix) ||
    !/\/(?:720p|480p|original|attempt-[1-3])\.mp4$/.test(video.processed_storage_path) ||
    !Number.isSafeInteger(Number(video.processed_byte_size)) ||
    Number(video.processed_byte_size) < 1
  ) {
    console.error("Source cleanup skipped invalid video record:", video.id);
    continue;
  }
  const { data: processed, error: checkError } =
    await db.storage.from(processedBucket).info(video.processed_storage_path);
  if (checkError || Number(processed?.size) !== Number(video.processed_byte_size)) {
    console.error("Source cleanup skipped missing processed copy:", video.id);
    continue;
  }
  if (!enabled) {
    console.log("Dry run: eligible original retained:", video.id);
    continue;
  }
  // Re-read the row to reduce races with publication or moderator changes.
  const { data: current, error: refreshError } = await db.from("sera_videos")
    .select("status,storage_path,processed_storage_path,processed_byte_size,processed_at,original_deleted_at")
    .eq("id", video.id).maybeSingle();
  if (
    refreshError || !current || current.status !== "published" ||
    current.storage_path !== sourcePath ||
    current.processed_storage_path !== video.processed_storage_path ||
    Number(current.processed_byte_size) !== Number(video.processed_byte_size) ||
    !current.processed_at || current.processed_at >= cutoff ||
    current.original_deleted_at !== null
  ) continue;

  const { error: removeError } = await db.storage.from(sourceBucket).remove([sourcePath]);
  if (removeError) {
    console.error("Source cleanup deletion failed:", video.id);
    process.exitCode = 1;
    continue;
  }
  const { data: sourceStillPresent } = await db.storage.from(sourceBucket).info(sourcePath);
  if (sourceStillPresent) {
    console.error("Source cleanup could not verify removal:", video.id);
    process.exitCode = 1;
    continue;
  }
  const { error: updateError } = await db.from("sera_videos")
    .update({ original_deleted_at: new Date().toISOString() })
    .eq("id", video.id).eq("status", "published")
    .eq("processed_storage_path", video.processed_storage_path)
    .is("original_deleted_at", null);
  if (updateError) {
    console.error("Source removed but retention audit could not be updated:", video.id);
    process.exitCode = 1;
  } else {
    deleted += 1;
    console.log("Verified original removed after 30-day retention:", video.id);
  }
}
console.log(enabled ? "Sources removed: " + deleted : "Dry-run complete; no originals removed.");
