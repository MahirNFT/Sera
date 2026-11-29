/**
 * Sera video processing worker (private backend only).
 *
 * Run on a worker host with ffmpeg + ffprobe installed, Node >= 20,
 * SUPABASE_URL, and SUPABASE_SERVICE_ROLE_KEY in server-only secrets.
 * The web app must NOT set SERA_VIDEO_PROCESSING_READY=true until this worker
 * has been deployed, migrations are applied, and end-to-end tests pass.
 *
 * This first pilot has a 40 MB MP4 input limit. Larger videos require a
 * separate resumable upload design, not an increase in Next.js body limits.
 */
import { createClient } from "@supabase/supabase-js";
import { mkdtemp, readFile, rm, stat, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { execFile } from "node:child_process";
import { promisify } from "node:util";

const exec = promisify(execFile);
const SOURCE = "sera-video-media";
const OUTPUT = "sera-video-processed";
const MAX_BYTES = 40_000_000;
const MAX_SECONDS = 120;
const url = process.env.SUPABASE_URL;
const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
const requestedBatch = Number(process.env.SERA_VIDEO_PROCESS_BATCH_SIZE || 2);
const maxBatch = Number.isSafeInteger(requestedBatch) ? Math.min(10, Math.max(1, requestedBatch)) : 2;
const MAX_PROCESSING_ATTEMPTS = 3;
const STALE_JOB_MINUTES = 20;
if (!url || !key) {
  throw new Error("Missing server-only Supabase worker credentials.");
}
const db = createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false } });

async function runTool(executable, args) {
  return exec(executable, args, { timeout: 120_000, maxBuffer: 128 * 1024 });
}

function validStoragePath(video) {
  return (
    typeof video.storage_path === "string" &&
    video.storage_path === video.author_id + "/" + video.id + ".mp4" &&
    /^[a-f0-9-]{36}\/[a-f0-9-]{36}\.mp4$/i.test(video.storage_path)
  );
}

async function transcode(video) {
  const workspace = await mkdtemp(join(tmpdir(), "sera-video-"));
  try {
    if (!validStoragePath(video)) throw new Error("Invalid source path.");
    const sourceFile = join(workspace, "source.mp4");
    const encodedFile = join(workspace, "encoded.mp4");
    const { data: blob, error: readError } = await db.storage.from(SOURCE).download(video.storage_path);
    if (readError || !blob) throw new Error("Source video could not be retrieved.");
    if (blob.size < 1 || blob.size > MAX_BYTES || blob.size !== Number(video.byte_size)) {
      throw new Error("Source video size validation failed.");
    }
    await writeFile(sourceFile, new Uint8Array(await blob.arrayBuffer()));
    const { stdout } = await runTool(process.env.FFPROBE_BIN || "ffprobe", [
      "-v", "error", "-protocol_whitelist", "file,pipe", "-f", "mov", "-show_streams", "-show_format", "-of", "json", sourceFile
    ]);
    const info = JSON.parse(stdout);
    const duration = Number(info?.format?.duration);
    if (!Number.isFinite(duration) || duration < 0.1 || Math.ceil(duration) > MAX_SECONDS) {
      throw new Error("Source video duration is not supported.");
    }
    if (!info?.streams?.some((s) => s.codec_type === "video")) {
      throw new Error("File contains no decodable video stream.");
    }

    await runTool(process.env.FFMPEG_BIN || "ffmpeg", [
      "-hide_banner", "-nostdin", "-loglevel", "error", "-y",
      "-protocol_whitelist", "file,pipe", "-f", "mov", "-i", sourceFile, "-map", "0:v:0", "-map", "0:a:0?",
      "-vf", "scale=720:1280:force_original_aspect_ratio=decrease:force_divisible_by=2",
      "-c:v", "libx264", "-threads", "2", "-preset", "veryfast", "-crf", "29",
      "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "96k",
      "-movflags", "+faststart", "-map_metadata", "-1", "-map_chapters", "-1", "-max_muxing_queue_size", "1024", encodedFile
    ]);
    const result = await stat(encodedFile);
    if (result.size < 1 || result.size > MAX_BYTES) {
      throw new Error("Compressed rendition is empty or exceeds the pilot size cap.");
    }
    // Never trust a successful FFmpeg exit alone. Probe the actual rendition
    // before accepting it as a playable, bounded H.264/AAC MP4.
    const { stdout: renditionProbe } = await runTool(process.env.FFPROBE_BIN || "ffprobe", [
      "-v", "error", "-protocol_whitelist", "file,pipe", "-f", "mov", "-show_streams", "-show_format", "-of", "json", encodedFile
    ]);
    const rendition = JSON.parse(renditionProbe);
    const encodedDuration = Number(rendition?.format?.duration);
    const encodedVideo = rendition?.streams?.find((s) => s.codec_type === "video");
    const encodedAudio = rendition?.streams?.filter((s) => s.codec_type === "audio") || [];
    if (
      !Number.isFinite(encodedDuration) || encodedDuration <= 0 ||
      encodedDuration > MAX_SECONDS + 1 ||
      Math.abs(encodedDuration - duration) > 2 ||
      encodedVideo?.codec_name !== "h264" ||
      encodedVideo?.pix_fmt !== "yuv420p" ||
      !Number.isInteger(encodedVideo.width) || encodedVideo.width < 2 ||
      encodedVideo.width > 720 ||
      !Number.isInteger(encodedVideo.height) || encodedVideo.height < 2 ||
      encodedVideo.height > 1280 ||
      encodedAudio.some((s) => s.codec_name !== "aac")
    ) {
      throw new Error("Compressed video failed playback and media validation.");
    }
    // Always use the normalized rendition; never reuse the source in the published feed.
    const finalFile = encodedFile;
    const finalSize = result.size;
    // A stale worker may finish late but must never overwrite another attempt.
    const storagePath = video.author_id + "/" + video.id + "/attempt-" +
      (Number(video.processing_attempts || 0) + 1) + ".mp4";
    const { error: uploadError } = await db.storage.from(OUTPUT).upload(
      storagePath, await readFile(finalFile),
      { contentType: "video/mp4", cacheControl: "3600", upsert: false }
    );
    if (uploadError) throw new Error("Processed media upload failed.");
    // Confirm that private storage actually contains the expected rendition.
    // Never mark a clip review-ready from a local FFmpeg success alone.
    const { data: storedRendition, error: storedError } =
      await db.storage.from(OUTPUT).info(storagePath);
    if (storedError || !storedRendition || Number(storedRendition.size) !== finalSize) {
      throw new Error("Processed media could not be verified in private storage.");
    }

    // Optional economy copy is derived from the already normalized video.
    // Default OFF: no additional storage/CPU consumption without operator opt-in.
    let economyPath=null, economyBytes=null;
    if(process.env.SERA_VIDEO_ECONOMY_ENABLED==="true"){
      const economyFile=join(workspace,"economy.mp4");
      await runTool(process.env.FFMPEG_BIN||"ffmpeg",[
        "-hide_banner","-nostdin","-loglevel","error","-y",
        "-protocol_whitelist","file,pipe","-f","mov","-i",encodedFile,"-map","0:v:0","-map","0:a:0?",
        "-vf","scale=360:640:force_original_aspect_ratio=decrease:force_divisible_by=2",
        "-c:v","libx264","-threads","2","-preset","veryfast","-crf","32","-pix_fmt","yuv420p",
        "-c:a","aac","-b:a","48k","-movflags","+faststart","-map_metadata","-1","-map_chapters","-1",economyFile
      ]);
      const bytes=(await stat(economyFile)).size;
      if(bytes>0&&bytes<finalSize){
        const {stdout:probe}=await runTool(process.env.FFPROBE_BIN||"ffprobe",[
          "-v","error","-protocol_whitelist","file,pipe","-f","mov","-show_streams","-show_format","-of","json",economyFile]);
        const meta=JSON.parse(probe), stream=meta.streams?.find(s=>s.codec_type==="video");
        if(stream?.codec_name!=="h264"||stream.pix_fmt!=="yuv420p"||stream.width<2||stream.width>360||stream.height<2||stream.height>640||
          !Number.isFinite(Number(meta.format?.duration))||Math.abs(Number(meta.format.duration)-duration)>2||
          meta.streams.some(s=>s.codec_type==="audio"&&s.codec_name!=="aac"))throw Error("Economy validation failed.");
        const candidate=storagePath.replace(/\.mp4$/,"-economy.mp4");
        const {error}=await db.storage.from(OUTPUT).upload(candidate,await readFile(economyFile),{contentType:"video/mp4",cacheControl:"3600",upsert:false});
        if(error)throw Error("Economy upload failed.");
        const {data:stored,error:verify}=await db.storage.from(OUTPUT).info(candidate);
        if(verify||Number(stored?.size)!==bytes)throw Error("Economy storage verification failed.");
        economyPath=candidate;economyBytes=bytes;
      }
    }

    // Processing is NOT moderation. Only the next, separately authorized
    // moderation phase can change pending_review to published.
    const { data, error } = await db.from("sera_videos")
      .update({
        status: "pending_review",
        duration_seconds: Math.ceil(duration),
        processed_storage_path: storagePath,
        processed_byte_size: finalSize,
        economy_storage_path: economyPath,
        economy_byte_size: economyBytes,
        processed_at: new Date().toISOString(),
        processing_error: null
      })
      .eq("id", video.id).eq("status", "transcoding")
      .eq("processing_attempts", Number(video.processing_attempts || 0) + 1)
      .select("id").maybeSingle();
    if (error || !data) throw new Error("Could not finalize processed media record.");
    return { id: video.id, savedBytes: blob.size - finalSize };
  } finally {
    await rm(workspace, { force: true, recursive: true });
  }
}

async function recoverStaleJobs() {
  // FFmpeg times out after 120 seconds. Twenty minutes gives slow hosts
  // headroom, then lets a later scheduled worker recover orphaned claims.
  const staleBefore = new Date(Date.now() - STALE_JOB_MINUTES * 60_000).toISOString();
  const { data: stale, error } = await db.from("sera_videos")
    .select("id,processing_attempts")
    .eq("status", "transcoding")
    .lt("processing_started_at", staleBefore)
    .limit(10);
  if (error) throw new Error("Cannot inspect expired video processing claims.");
  for (const video of stale || []) {
    const attempts = Number(video.processing_attempts || 0);
    const nextStatus = attempts >= MAX_PROCESSING_ATTEMPTS ? "processing_failed" : "processing";
    const { error: recoveryError } = await db.from("sera_videos")
      .update({
        status: nextStatus,
        processing_error: attempts >= MAX_PROCESSING_ATTEMPTS
          ? "Processing interrupted repeatedly; please contact support."
          : "Previous processing worker stopped; retry queued."
      })
      .eq("id", video.id)
      .eq("status", "transcoding")
      .eq("processing_attempts", attempts)
      .lt("processing_started_at", staleBefore);
    if (recoveryError) throw new Error("Cannot recover expired video processing claim.");
  }
}

async function main() {
  await recoverStaleJobs();
  const { data: videos, error } = await db.from("sera_videos")
    .select("id,author_id,storage_path,byte_size,processing_attempts")
    .eq("status", "processing")
    .order("created_at", { ascending: true })
    .limit(maxBatch);
  if (error) throw new Error("Cannot read video processing queue. Apply phase 1B migration first.");

  // Only a successfully queried, configured private worker can refresh its heartbeat.
  // The separate database activation flag remains false until acceptance is complete.
  if(process.env.SERA_VIDEO_INGEST_HEARTBEAT==="true"){
    const beat=await db.rpc("sera_video_worker_heartbeat");
    if(beat.error)throw new Error("Video worker heartbeat failed.");
  }
  for (const video of videos || []) {
    const { data: claimed, error: claimError } = await db.from("sera_videos")
      .update({
        status: "transcoding",
        processing_started_at: new Date().toISOString(),
        processing_attempts: Number(video.processing_attempts || 0) + 1,
        processing_error: null
      })
      .eq("id", video.id).eq("status", "processing")
      .eq("processing_attempts", Number(video.processing_attempts || 0))
      .lt("processing_attempts", MAX_PROCESSING_ATTEMPTS)
      .select("id").maybeSingle();
    if (claimError) throw new Error("Unable to claim video processing job.");
    if (!claimed) continue; // another worker claimed it
    try {
      const outcome = await transcode(video);
      console.log("Processed video", outcome.id, "saved bytes:", outcome.savedBytes);
    } catch (error) {
      const message = error instanceof Error ? error.message : "Unknown processing error.";
      await db.from("sera_videos").update({
        status: "processing_failed", processing_error: message.slice(0, 240)
      }).eq("id", video.id).eq("status", "transcoding")
        .eq("processing_attempts", Number(video.processing_attempts || 0) + 1);
      console.error("Video processing failed:", video.id, message);
      process.exitCode = 1;
    }
  }
}
await main();
