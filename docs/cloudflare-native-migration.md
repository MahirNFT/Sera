# Sera Cloudflare native staging

Do not change production DNS or retire Vercel before acceptance.

## Observed dependencies
- Next.js 16.4.5, React 19.2.4
- Supabase SSR and Auth: preserve existing sessions and RLS.
- Sharp 0.34.5: native image processing must be replaced or isolated before Workers deployment.
- Nodemailer 10.3.1: verify transport compatibility or use an HTTPS email provider.
- Existing prebuild TURN validation must remain effective.
- PDF generation, server actions (4 MB), redirects and background after() tasks require staging tests.

## Acceptance gates
1. Select a Workers adapter verified against the pinned Next.js version; lock dependencies and run typecheck, lint, tests and build.
2. Deploy isolated staging Worker with node compatibility where required, private R2 binding and server-side secrets. No production DNS changes.
3. Verify sign-in, callback URLs, session cookies, feed, media access, messaging, jobs, calls, notifications and Android API parity.
4. Verify image deletion and RLS, fallback, and performance before enabling R2 variants.
5. Compare staging against production and document rollback before cutover.

Keep Firebase push and Supabase PostgreSQL/Auth until independently validated replacements exist.
