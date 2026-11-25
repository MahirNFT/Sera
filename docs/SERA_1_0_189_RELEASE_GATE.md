# Sera 1.0.189 release gate

## Source staged, not deployed
The Android hybrid library uses published-only RLS, device-local saves/resume, and private creator preparation. The processing integration includes a fail-closed worker heartbeat and operator switch, 40 MB / 120-second limit, private normalized H.264/AAC output, attempt-specific immutable rendition paths, service-only human review and audit, and compressed-only signed playback. No production migration or credential change. No upload UI activation yet.

## Zero-new-billing path
Use an existing trusted machine with Node 22, FFmpeg, FFprobe and server-only credentials to run the bounded worker loop. Do not deploy paid Cloudflare Stream, Containers, or paid compute. Existing storage and transfer quotas still apply. No automatic billing, recurring runner, or DNS cutover. Never expose service-role credentials to Android, web or public logs. A developer must validate on an isolated Supabase staging project before enabling intake.

1. Run repository migration replay/RLS and encoder tests, native debug/release/instrumentation CI.
2. Verify staging backend, run `node scripts/video-worker-loop.mjs` on an existing private host, then verify the heartbeat.
3. Operator can use `node scripts/review-sera-video.mjs enable-intake VERIFIED-STAGING` only in a verified test environment. No production enablement here.
4. Verify private reserve/upload/finish, decoding and output storage, blocked cross-account originals, failed transcode and stale claim recovery. 
5. Use `node scripts/review-sera-video.mjs list`, `inspect <uuid> <local-file>`, then `approve <uuid> REVIEWED <reason>` or `reject <uuid> REVIEWED <reason>` after a human checks actual media, audio, caption and rights. Set SERA_VIDEO_REVIEWER in the private host. No automatic approval.
6. Verify signed compressed-only playback on Android. Disable intake on any incident with `disable-intake`.

## Unfinished approval scope
Resumable background uploads and progress, true adaptive variants, on-device capture/trimming/thumbnails/drafts/scheduling, server engagement/analytics/retention, reports and copyright workflow, recommendations, playlists, chapters, learning, shoppable video, video jobs/CV, infrastructure-dependent Live, full multilingual visual QA. These are not silently removed. Keep version at 1.0.188 until release acceptance; no Vercel deployment.
