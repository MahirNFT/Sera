# Secure video ingest candidate
2026-11-29. This branch is not deployed. Both production buckets are private MP4-only (40 MB); the three restrictive upload holds are active and there are no video rows. Preserve the holds. Existing H.264/AAC FFmpeg worker and separate operator moderation remain authoritative.

## Staged design
Browser cookie or verified Android bearer -> bounded JSON -> verified account -> server-only reservation RPC -> atomic per-owner quota (10/day) -> non-overwriting signed private upload -> resumable TUS -> storage size + ownership validation -> locked processing transition -> existing encoder -> separate moderation -> published feed. The route checks both the server flag and a database gate with fresh heartbeat; both remain off by default. The service role stays server-side.

The SQL in scripts/staged-sera-video-ingest.sql is a review/staging draft, not migration history. Generate a tracked migration in the project's migration workflow after review. Do not apply it to the live project or open the gate in this PR. Heartbeat is evidence of worker access, not evidence of successful encoding. Test actual media and moderation separately.

## Required acceptance
- Private staging database: apply the draft and verify grants, invalid/expired sessions, direct REST denial, disabled and stale-worker gates, concurrent quota, wrong owner and path, oversized/malformed request, non-overwrite signature, interrupted TUS and wrong byte size.
- Confirm the real private worker host, its credentials and FFmpeg acceptance; submit a permitted synthetic test clip, verify normalized bytes in private storage and no public access before review. Validate failed decode, stale claims and repeated finish.
- Test review approval/rejection, private source and rendition access; verify no direct publishing by Android or web clients.
- Establish bounded cleanup of expired reservations and orphan objects, hosting capacity/quotas and monitoring. No paid service without approval.
- Integrate the native client with Creator Studio draft state and progress, preserve disabled button until end-to-end acceptance. Confirm signing/update and device tests.
- Only then separately activate database and server gates; verify rollback by disabling gate and server flag. Existing signed upload tokens cannot individually be revoked; allow them to expire and retain cleanup.

The prepared Android reservation/finalization client validates the owner and exact returned path, sends bearer credentials only to the fixed HTTPS production endpoint without redirects, and rejects unexpected finalization states. It is not wired into the public publishing button yet.

## Worker host preflight
Connected Render workspace inspected: no existing Sera worker; unrelated services must remain untouched. Use an existing always-on Linux/Docker host with authorized access (or explicitly approve a new host). Build `docker build -f Dockerfile.video-worker -t sera-video-worker .` then configure SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY in a private host secret store. The startup loop now requires the local FFmpeg acceptance script before it starts. Do not enable heartbeat or ingest until staged SQL is installed on the intended test project. No production gate change or deployment in this commit.

## Free hosting decision
Keep Cloudflare Workers Free and self-host the private encoder on an existing trusted computer. See docs/sera-free-video-host.md and compose.video-worker.yaml. The compose service has no inbound ports and runs a bounded single-job batch. Initial deployment is staging-only; no production activation or recurring spend is authorized.
