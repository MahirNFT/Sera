# Sera Video — additive first release

This change introduces a **review-gated video pilot**, not a complete TikTok/YouTube replacement.

- Authenticated `/videos` presents an immersive, snap-scrolling MP4 feed with visibility-based pause/play, manual sound control, share and creator profile links.
- `/videos/create` lets verified members upload an MP4 up to 40 MB and 120 seconds through a private signed Storage upload token. New submissions remain `pending_review` and **never self-publish**.
- `/api/videos` reserves an upload with a 10/day cap, verifies the file exists, and moves the associated database row to `pending_review`.
- The new table and private bucket use owner-bound row security; clients cannot set `published`.
- No previous posts, profiles, jobs, messaging or calling schemas are modified.

**Before opening this pilot to everyone:** implement a media processing/transcoding service, video frame and audio moderation, an approval queue with audit trail, orphan cleanup, resumable uploads, media streaming variants, deep-link clip targeting, full localization, and metrics. Test database migration in a nonproduction project before release. A published clip must be approved through a trusted server-side moderation workflow (not a client update). Signed video URLs currently live for 30 minutes; this is a first-stage solution, not adaptive streaming. No video notifications or monetization are included.

If the migration has not been applied, `/videos` shows a graceful unavailable state. Do not deploy the UI as a functional video service until the schema, storage and review process are ready.
