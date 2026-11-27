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

## Acceptance and remaining engineering
Compare 1.0.190 and the final 1.0.191 candidate with identical account, fixtures, device and network conditions. Record cold/warm startup, cached navigation, frame timings, request count/bytes, memory, and first message appearance (local vs acknowledged). Targets are goals, not current measurements: cold startup <=1.5 s, cached navigation <=200 ms, 60 fps on reference 60 Hz hardware, local message appearance <=100 ms, data -40%, memory -25%. Report p50/p95, device and network parameters; include throttled and offline runs.
- Profile startup and Compose recomposition; introduce baseline profiles after measurement.
- Tune feed paging and cached navigation, media sizing/prefetch and network adaptation; preserve security for private media.
- Reconcile Cloudflare staging separately against current main; do not activate paid services or change DNS without approval. Preserve authenticated origin fallback.
- Test cache invalidation, offline recovery, sign-out/account switching, profile/feed/messaging/calling/video, languages and signed upgrade.
- Keep deferred video upload/comment media gates. Extend version-specific release preflight for 1.0.191 before staging versionCode 193. Only publish via the original signed stable update pipeline after all final checks.
