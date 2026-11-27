# Sera production domain validation

Source baseline: c3bc5b1411b0b0fb98f1ac585fdad487a217af11 (1.0.193 mainline). This is a validation-only branch, not a production release. The original Cloudflare migration branch diverged; do not merge it wholesale. Existing domain remains on Vercel until acceptance. Reuse existing Cloudflare resources; no new billable service, no DNS change, no secrets copied.

- Run current source checks, pinned experimental adapter compilation and staging-target prebuilt dry-run (never deploy).
- Anonymous public smoke compares official hostname and existing candidate; no redirects followed, no signed-in tests or writes. A successful anonymous smoke does not establish source SHA parity, live auth, or delivery performance.
- Candidate currently lacks production service-role/moderation, TURN, SMTP and cron credential bindings; inspect exact runtime requirements and arrange secure provisioning before acceptance. Staging worker's public subdomain intentionally disabled. Do not enable anonymous staging access merely for testing.
- After build validation: verify latest artifact on isolated existing worker; exercise two authorized test users, RLS and signed media, uploads, jobs, push, OAuth, email, TURN, Android API parity, PWA and rollback. Sharp and SMTP runtime compatibility must be demonstrated before moving live traffic. Do not remove the working Vercel alias or change wildcard DNS. Production cutover requires all gates green.
