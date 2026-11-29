/**
 * Sera Video worker scheduler. Runs one bounded batch at a time.
 * Deploy as a *private* background worker (never as an HTTP endpoint).
 * Requires SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, ffmpeg and ffprobe.
 */
import { spawn, execFileSync } from "node:child_process";
import { setTimeout as sleep } from "node:timers/promises";

const configuredDelay = Number(process.env.SERA_VIDEO_WORKER_INTERVAL_MS || 30000);
const intervalMs = Number.isSafeInteger(configuredDelay)
  ? Math.min(600_000, Math.max(10_000, configuredDelay))
  : 30_000;
const shutdown = new AbortController();
let stopping = false;
let worker;

function stop() {
  stopping = true;
  shutdown.abort();
  if (worker) worker.kill("SIGTERM");
}
process.once("SIGTERM", stop);
process.once("SIGINT", stop);

async function processBatch() {
  return new Promise((resolve) => {
    worker = spawn(process.execPath, ["scripts/process-sera-videos.mjs"], {
      stdio: "inherit",
      env: process.env
    });
    worker.on("error", (error) => {
      console.error("Unable to start Sera compression batch:", error.message);
      worker = undefined;
      resolve(1);
    });
    worker.on("exit", (code, signal) => {
      worker = undefined;
      resolve(code ?? (signal ? 1 : 0));
    });
  });
}

if (!process.env.SUPABASE_URL || !process.env.SUPABASE_SERVICE_ROLE_KEY) {
  throw new Error("Video worker credentials are not configured. Refusing to start.");
}
// Do not emit readiness from a host that cannot actually encode a supported file.
execFileSync(process.execPath, ["scripts/check-sera-video-worker.mjs"], {
  stdio: "inherit", timeout: 240_000
});
console.log("Sera private video worker started.");
while (!stopping) {
  const exitCode = await processBatch();
  if (exitCode !== 0 && !stopping) console.error("Video batch failed:", exitCode);
  if (!stopping) {
    try {
      await sleep(intervalMs, undefined, { signal: shutdown.signal });
    } catch (error) {
      if (!stopping) throw error;
    }
  }
}
console.log("Sera private video worker shut down.");
