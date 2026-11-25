# Sera Video — Phase 1B: compression before review

**Status:** development branch / draft PR #73. **Not a production release.**

## What is implemented in this branch

1. Client uploads a short MP4 into the private `sera-video-media` bucket, not PostgreSQL.
2. API verifies stored byte size, then moves the record from `reserved` to `processing`. A server-side readiness flag prevents accepting uploads before the processor is deployed.
3. Private Node/FFmpeg worker claims the job, probes/decodes the source, checks the actual duration, and transcodes to H.264/AAC with an upper bound of 720×1280.
4. The worker stores a browser-compatible MP4 in private `sera-video-processed`. Every accepted rendition is normalized; originals are never reused. Attempt-specific immutable keys prevent stale workers from replacing another rendition. The output is probed and the uploaded object size is verified before review.
5. The processed path, byte size and processing timestamp are recorded; the status becomes `pending_review`. This **does not approve or publish** the video.
6. The web feed reads **only** `published` rows, signing URLs for processed media exclusively.

## State machine

`reserved → processing → transcoding → pending_review → published`

Failures during probing, encoding, or output upload move to `processing_failed`. Publication requires a **future trusted moderation flow**. Database constraints reject `published` videos without processed output.

## Requirements before enabling uploads

- Apply `20261120213000_sera_video_processing_lifecycle.sql` after the foundational migration in a **nonproduction test environment** first; verify constraints and RLS.
- Run the worker on a **private backend** with Node 20+, `ffmpeg` and `ffprobe` installed, plus **server-side only** `SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY`. Never send that key to a phone, browser, frontend build or `NEXT_PUBLIC_` variable. The optional `Dockerfile.video-worker` bundles FFmpeg and the isolated loop for deployment as a background worker (without an HTTP port).
- For an isolated one-shot batch run `node scripts/process-sera-videos.mjs`. For a private continuously running service, run `node scripts/video-worker-loop.mjs` (or deploy `Dockerfile.video-worker`). Set `SERA_VIDEO_PROCESS_BATCH_SIZE` conservatively for CPU and memory; the loop uses `SERA_VIDEO_WORKER_INTERVAL_MS` (minimum 10 seconds, default 30 seconds). Stale claims can be recovered after 20 minutes with a maximum of three claims. Processing-claim updates are guarded by attempt number so a stale worker cannot overwrite a newer job.
- The pre-release workflow installs FFmpeg, requires `tests/video-compression.test.ts` to run without skips, and syntax-checks both worker scripts. The most recent fully verified run had 111 passing tests and zero skips (later commits require their own verification). Separately verify end-to-end successful processing, bad media rejection, interrupted uploads, worker restarts, ownership checks, bucket access, failures, and moderate/reject paths on staging.
- Set **`SERA_VIDEO_PROCESSING_READY=true` on the web server only after** the worker is active and end-to-end integration tests pass. Until then the API returns 503 instead of accumulating unprocessed clips.

## Limits and next work

- Pilot accepts **MP4, at most 40 MB and 120 seconds**. Large uploads over 40 MB are **not supported yet**. Safe large-file uploads will require resumable/chunked transfer, separate storage limits, robust cleanup, quotas, and cost safeguards.
- Current output is a single browser-playable compressed MP4, **not yet adaptive HLS**. A dedicated video provider or more sophisticated transcoding pipeline should generate adaptive renditions and CDN-delivered playlists before broader rollout.
- Add an explicit controlled retry path for ordinary failed transcodes, private orphan media cleanup, moderation UI and audit logs, media abuse scanning, and a release rollback plan. Crash recovery already handles stale claims but does not automatically requeue every processing failure.
- **Original-file retention:** originals are retained during the pilot. A manual, dry-run-first script `scripts/prune-sera-video-sources.mjs` identifies published videos whose verified processed copy is at least 30 days old. It deletes an original only when explicitly run with `SERA_VIDEO_SOURCE_CLEANUP_ENABLED=true` on a trusted backend, and writes an `original_deleted_at` audit timestamp. It is **not scheduled or enabled by default**. Test the dry-run and live removal against a staging environment before enabling it anywhere; ensure moderation/appeals retention policy permits 30-day deletion. Until cleanup is enabled, storage usage includes original plus processed files.

**Scope:** Sera messages, calls, jobs, professional accounts, established branding and existing feed remain unchanged.

## Trusted manual review
The private CLI `scripts/moderate-sera-video.mjs` supports inspect, approve and reject for processed pending-review clips. Set SERA_VIDEO_REVIEW_OPERATOR to a trusted operator identity. Inspect returns a five-minute private URL; a moderator must watch the complete clip and assess safety, rights and policy compliance. Decisions require a reason and SERA_VIDEO_CONFIRM_REVIEW matching the exact video ID. The database records moderator, time and reason atomically. No automatic approvals or public moderation endpoint. Keep credentials and review URLs out of logs and clients. Production requires a staffed process and verified worker.
