# Sera 1.0.191 — HyperSpeed Engine

Baseline: published Android 1.0.190 (versionCode 192). This branch is a development candidate, not a release.

## First slice
- Avoid redundant SQLite LRU writes within a 30-second touch window; unchanged encryption, TTL, logout invalidation, cache budgets and authorization.
- Run independent professional discovery and directory enrichment reads concurrently; cap enrichment at three requests per batch and preserve existing result/error semantics.
- JVM tests cover touch policy and actual overlapping execution.
- No schema, DNS, paid plan, signing identity or production release changes.

## Second slice
- Parallelize the three independent relationship reads in the directory only; retain existing synchronous callers and first-error ordering.
- Memoize directory filters and replace repeated invitation scans with an indexed first-match lookup; regression test overlapping invitation keys.
- Refresh avatar and cover concurrently, moving cache-generation access off the UI dispatcher and adding anonymous local timing events for profile/directory cache and fresh fetch. Timings are not benchmark results.
- No new libraries, data schema, or permissions.

## Third slice
- Preserve official Titanium logo geometry; reduce the fixed intro animation from 1700+230 ms to 750+150 ms, skip repeat intros in the same process and notification deep links, and wait for actual destination readiness without polling.
- Concurrent account metadata reads in three lanes; keep session restoration, push initialization, update security and authentication unchanged.
- Network-aware feed prefetch distance; skip empty presence reads and speculative offline appends; reuse author-ID derivation.
- Request existing 480/800/1200 authenticated image variants according to target size and shared network policy; maintain private cache controls and original fallback. Unit tests cover image sizing and feed distance.
- Actual startup/frame/data gains require device measurement. No baseline profiles generated yet.

## Fourth slice
- Back off optional unread counts, feed-head checks and visible-author presence queries on repeated failures; cap multiplier at 8 and reset after success or effect restart.
- Stop feed-head polling during active calls instead of waking a dormant loop. Explicit unread revisions and network/lifecycle changes restart polling normally.
- Preserve direct message transport, call signaling, presence heartbeat, user actions, authentication and release checks; no automatic write replay.
- Regression tests cover backoff and recovery. These policies reduce optional polling attempts during repeated failures, not measured total data consumption.

## Fifth slice — private media acceleration candidate
- Isolate the existing staged private R2 Worker from unrelated Cloudflare migration changes. Do not merge PR #81 wholesale.
- Add opt-in content-addressed resized variants with exact HTTPS service origin, timeouts, bounded WebP response validation and asynchronous population. Disabled by default.
- Retain user-scoped database and original-storage authorization on EVERY request, even cache hits; no shared CDN caching or direct private R2 URLs. Return private no-store responses including 404s.
- This first layer avoids repeated image encoding on a warm variant hit, but still downloads the authorized original; it is not yet a proven end-to-end latency or egress improvement. Compare warm/cold timings before enabling. Verify deletion, permissions, storage limits and stale variant cleanup in isolated staging.
- No Worker deployment, bucket creation, paid resources, DNS or production environment changes in this commit.

## Sixth slice — measurement foundation
- Add a disposable-emulator startup smoke to the existing visual CI run after the screenshot is retained, avoiding a new concurrent build job. Five measured cold-process launches after one warm-up; reinstall only the explicitly supplied debug APK on the verified isolated emulator. Report first-frame TotalTime, candidate destination-ready marker, settled PSS and startup frame counts where available; missing optional readings are null, never zero.
- Add parser/statistics unit tests and report JSON. Logs contain durations/status, not account identifiers or credentials.
- For baseline comparison, run the same script with --label baseline --apk pointing to the 1.0.190 debug APK in the same isolated emulator with the same ABI/build flags, and repeat with the candidate APK. The old build does not have the destination-ready marker; do not compare that metric across versions. The script is a smoke, not a Macrobenchmark or a measure of authenticated navigation, scrolling, messaging or total network consumption.
- Physical-device release-mode benchmarks, slow-network/offline scenarios and actual signed upgrade validation remain necessary. Do not treat code changes or emulator smoke timings as proof of all targets. No paid resource or production change.

## Seventh slice — release candidate preparation
- Stage versionName 1.0.191 / versionCode 193 only on the queued development branch, not main.
- Require five exact-source CI workflows (including Web/PWA) for 1.0.191, with a bounded ten-minute grace period for pending checks and no acceptance of failed or other-source checks. Start Web/PWA QA on main version-file changes.
- Keep legacy 1.0.88 signing compatibility checks and add 1.0.190 signed upgrade verification, preserving installation time through both upgrades. Retain signed call, feed, APK size, authentication, and updater publication checks.
- Do not merge the release candidate until cumulative CI, performance comparison and remaining physical-device/security acceptance are reviewed. R2 is disabled pending independent staging acceptance. No production or billing changes.

## Acceptance and remaining engineering
Compare 1.0.190 and the final 1.0.191 candidate with identical account, fixtures, device and network conditions. Record cold/warm startup, cached navigation, frame timings, request count/bytes, memory, and first message appearance (local vs acknowledged). Targets are goals, not current measurements: cold startup <=1.5 s, cached navigation <=200 ms, 60 fps on reference 60 Hz hardware, local message appearance <=100 ms, data -40%, memory -25%. Report p50/p95, device and network parameters; include throttled and offline runs.
- Profile startup and Compose recomposition; introduce baseline profiles after measurement.
- Tune feed paging and cached navigation, media sizing/prefetch and network adaptation; preserve security for private media.
- Reconcile Cloudflare staging separately against current main; do not activate paid services or change DNS without approval. Preserve authenticated origin fallback.
- Test cache invalidation, offline recovery, sign-out/account switching, profile/feed/messaging/calling/video, languages and signed upgrade.
- Keep deferred video upload/comment media gates. Extend version-specific release preflight for 1.0.191 before staging versionCode 193. Only publish via the original signed stable update pipeline after all final checks.

### CI correction
The first measurement run passed all 119 instrumentation tests but failed at `pm clear`. Reinstall the explicit debug fixture instead, on the verified emulator only, and re-run the full cumulative candidate including the release safeguards. Preserve all mandatory tests and do not mark measurement complete until it actually passes.
