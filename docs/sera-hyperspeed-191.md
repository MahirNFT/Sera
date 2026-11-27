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

## Acceptance and remaining engineering
Compare 1.0.190 and the final 1.0.191 candidate with identical account, fixtures, device and network conditions. Record cold/warm startup, cached navigation, frame timings, request count/bytes, memory, and first message appearance (local vs acknowledged). Targets are goals, not current measurements: cold startup <=1.5 s, cached navigation <=200 ms, 60 fps on reference 60 Hz hardware, local message appearance <=100 ms, data -40%, memory -25%. Report p50/p95, device and network parameters; include throttled and offline runs.
- Profile startup and Compose recomposition; introduce baseline profiles after measurement.
- Tune feed paging and cached navigation, media sizing/prefetch and network adaptation; preserve security for private media.
- Reconcile Cloudflare staging separately against current main; do not activate paid services or change DNS without approval. Preserve authenticated origin fallback.
- Test cache invalidation, offline recovery, sign-out/account switching, profile/feed/messaging/calling/video, languages and signed upgrade.
- Keep deferred video upload/comment media gates. Extend version-specific release preflight for 1.0.191 before staging versionCode 193. Only publish via the original signed stable update pipeline after all final checks.
