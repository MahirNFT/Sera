# Sera 1.0.189 release gate

Staged Android hybrid library uses current published-only RLS, local saves and resume, creator private preview and validation. No public uploads are enabled. Before production: integrate and validate PR #73 processing lifecycle, actual processing capacity and moderation, signed rendition delivery, resumable background upload, compression and adaptive variants, creator analytics and engagement, reporting, playlists, recommendations, learning, chapters, video jobs/CV and commerce. Live is infrastructure-dependent. Do not enable paid resources or bypass RLS. Version file stays unchanged until release acceptance. No Vercel deployment.


Processing source, migrations, worker and review CLI integrated from PR #73. Android and web published playback use processed-only storage. Public uploads remain disabled until verified worker capacity, migration replay, two-account upload/review/playback tests and real moderation operations are verified. Remaining approved features are incomplete. Do not bump version or publish yet.

Database-level upload hold: restrictive RLS policies block authenticated reservations, processing transitions and source inserts until a separate reviewed activation migration. Existing private reads remain available. Do not remove the hold until a trusted worker, upload quotas and end-to-end review are operational.


Hardening integrated: FFmpeg/FFprobe restricted to MOV/MP4 local input and local protocols, sanitized immutable attempt-specific output, moderator and cleanup path compatibility, updated encoder and path constraint fixtures. Saved/resume queries now request the bookmarked IDs directly in bounded pages and still require published status. Existing upload hold remains. No production migration or deployment. Worker host, real upload/review/playback QA and remaining creator/community features are still required.


Staged creator/community layer: account-local caption draft, Android share links, private per-member reactions and client-reported progress milestones with creator-only aggregate statistics, and web signed TUS resumable transfer (6 MiB chunks, same-page in-memory checkpoint, confirmed offset progress). No new service or dependency. Existing database hold stays closed. This is not process-death/background resumption or verified watch time; native upload transport, creator drafts with media persistence, moderation staffing, production migration, reports/comments, adaptive renditions, recommendations and remaining approved features still need work. All new tests require CI.


Video reactions: single tap adds default heart or clears an existing reaction; long press opens Love, Clap, Like, Fire, Wow and Support. One reaction per member/video with explicit desired-state writes, published-only authorization and counts by kind; playback signals preserve chosen reactions. Added Android and isolated database regression tests. Web reaction parity remains outstanding. No production migration or release.


Web reaction parity staged: authenticated same-origin API, six-choice hold menu, single-tap heart/removal, keyboard menu access, persistent aggregate counts, narrow-screen layout and Android selection accessibility. No production deployment; browser gesture QA and new CI required.


Native Creator Studio media persistence: bounded 40 MB copy into account-private internal storage, actual video/duration probe, atomic draft replacement, recovery when revisiting Studio, deletion and private FileProvider preview. Native signed TUS transport prepared with 6 MiB chunks, host validation, checkpoint callbacks, authoritative HEAD offset and cancellation checks. No scheduling or credential persistence is enabled yet: a verified reservation service and durable encrypted job state, background job integration, finish verification and two-account end-to-end tests remain mandatory. No paid service or dependency introduced. Existing reaction source retained.


Background transfer preparation: encrypted owner-bound reservation and checkpoint state, explicit expiry and media identity bounds, Android JobScheduler network/storage constraints, cancellation with dedicated HTTP dispatcher, sign-out cancellation and transfer-only terminal state. Manifest service is explicitly disabled and hard readiness constant is false; no UI can schedule a transfer. The job does not rotate refresh tokens or publish media. Before activation: verified reservation/finish API, live private worker, network interruption and process-death tests, expiry renewal, progress UI, and signed release gate. No new dependency, billing, or production migration.


Community layer prepared: authenticated published-only comments, one-level replies, author removal, private report queue, bounded pages and rate limit; Android discussion dialog and a For You feed ranked by liked creator affinity and recency, excluding already reported-viewed clips. No paid ML or services. Comments show generic member labels until public profile integration, and report operator tooling, web parity, full thread grouping and live moderation QA remain outstanding. Existing upload gate and reactions preserved. CI and production release still required.


Quality/playlist layer: optional 360x640 economy MP4 derived from normalized media, verified and linked to the same processing attempt; private read policy and review CLI updated. Worker flag SERA_VIDEO_ECONOMY_ENABLED defaults OFF to avoid extra storage/CPU. Android selects economy at playback start when data saver is on and copy exists; standard fallback otherwise. This is two-rendition selection, not live bitrate-adaptive HLS. Private server-backed playlists (20 per owner, 100 published clips each) support create/add/remove/delete and ordered browsing. New SQL fixtures and language resources staged. Cross-device playlist QA, economy privacy/encoder tests, web parity, dynamic switching and moderation operator readiness remain required. No production activation.


Owner-approved comment policy: regular posts and video posts, including replies, may contain text, emojis, validated images, GIFs and stickers only. Video clips, audio/voice notes, documents and other attachments are forbidden. Existing comment composers and RPCs are text/emoji only; native JSON and web form validation now reject extra attachment fields and binary uploads instead of ignoring them. Video discussion RPCs retain text-only parameters and do not expose any comment media bucket. Image/GIF/sticker upload, validation of actual decoded format and safe storage/ownership still need implementation before enabling those types. Never enable video attachments via comment pickers, paste, drag/drop or API. Standalone video posts and six reactions unaffected. No production migration or billing.


Learning/chapter layer prepared: owner-only editing of pending-review metadata, ordered chapters with first timestamp zero and bounds within actual duration, up to 12 chapters; moderator inspection prints exact metadata revision and approval requires that revision, preventing review/metadata races. Native chapter selection seeks within signed playback; Learning tab shows published categorized lessons with beginner/intermediate/advanced labels and caller-reported progress. No claims of course accreditation or independently verified learning. No additional paid service. Web parity, course sequences, cross-device QA, live moderator workflow and upload activation remain pending. Fixed parent alias in discussion visibility query. No production changes.
