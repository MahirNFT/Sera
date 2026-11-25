import test from "node:test";
import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync, statSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const installed = (command: string) =>
  spawnSync(command, ["-version"], { encoding: "utf8", timeout: 5000 }).status === 0;

const ffmpegReady = installed("ffmpeg") && installed("ffprobe");
if (process.env.SERA_REQUIRE_FFMPEG_TEST === "true") {
  assert.ok(ffmpegReady, "Release verification requires installed ffmpeg and ffprobe binaries");
}

test("FFmpeg produces a smaller, valid H.264/AAC rendition", {
  skip: !ffmpegReady ? "FFmpeg binaries unavailable on this runner" : false,
  timeout: 120_000,
}, () => {
  const temp = mkdtempSync(join(tmpdir(), "sera-compression-test-"));
  try {
    const source = join(temp, "source.mp4");
    const output = join(temp, "compressed.mp4");

    execFileSync("ffmpeg", [
      "-hide_banner", "-loglevel", "error", "-y",
      "-f", "lavfi", "-i", "testsrc2=size=960x540:rate=24:duration=2",
      "-f", "lavfi", "-i", "sine=frequency=440:duration=2",
      "-c:v", "libx264", "-preset", "ultrafast", "-crf", "23",
      "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "128k", source,
    ], { timeout: 60_000 });

    // Keep this command in sync with scripts/process-sera-videos.mjs.
    execFileSync("ffmpeg", [
      "-hide_banner", "-nostdin", "-loglevel", "error", "-y",
      "-protocol_whitelist", "file,pipe", "-f", "mov", "-i", source, "-map", "0:v:0", "-map", "0:a:0?",
      "-vf", "scale=720:1280:force_original_aspect_ratio=decrease:force_divisible_by=2",
      "-c:v", "libx264", "-threads", "2", "-preset", "veryfast", "-crf", "29",
      "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "96k",
      "-movflags", "+faststart", "-map_metadata", "-1", "-map_chapters", "-1", "-max_muxing_queue_size", "1024", output,
    ], { timeout: 60_000 });

    assert.ok(statSync(output).size > 0, "produced a non-empty video");
    assert.ok(statSync(output).size < statSync(source).size, "compresses a source suitable for compression");

    const info = JSON.parse(execFileSync("ffprobe", [
      "-v", "error", "-show_streams", "-show_format", "-of", "json", output,
    ], { encoding: "utf8", timeout: 15_000 })) as {
      format: { duration: string };
      streams: { codec_type: string; codec_name: string; width?: number; height?: number }[];
    };
    const video = info.streams.find(stream => stream.codec_type === "video");
    const audio = info.streams.find(stream => stream.codec_type === "audio");
    assert.equal(video?.codec_name, "h264");
    assert.ok((video?.width ?? Infinity) <= 720);
    assert.ok((video?.height ?? Infinity) <= 1280);
    assert.equal(audio?.codec_name, "aac");
    assert.ok(Number(info.format.duration) > 1.5);
    // An MP4 must have real media payload, not simply an output filename.
    assert.ok(readFileSync(output).includes(Buffer.from("mdat")));
  } finally {
    rmSync(temp, { recursive: true, force: true });
  }
});
