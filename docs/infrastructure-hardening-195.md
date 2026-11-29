# Sera 1.0.195 infrastructure hardening — initial baseline
Read-only production audit, 2026-11-28. Android 1.0.194 remains independently release-gated; no version bump or deployment in this candidate.

## Observed
- Supabase ACTIVE_HEALTHY, PostgreSQL 17.11; 75 public ordinary/partitioned tables with RLS, 0 without. Health advisor returned no findings.
- Security advisor: 40 RLS-without-policy informational findings (may be intentional deny-by-default); 1 anonymous and 117 authenticated SECURITY DEFINER callable-function warnings; leaked-password protection warning. Review function grants and internal authorization individually; never add broad policies or revoke needed application RPCs blindly.
- Performance advisor: 60 unindexed foreign keys, 22 auth RLS initplan findings, 20 unused indexes, 3 multiple permissive policy findings. Prioritize measured hot-path indexes and policy equivalence tests; do not drop indexes based only on advisor output.
- Cloudflare hisabtech.com zone active; exact-name DNS record query returned zero records for sera.hisabtech.com. Inspect Worker custom domains, DNS routing and actual production origin before any DNS edits.
- FCM implementation present, with service account on server and bounded per-request timeouts. Actual credential validity and device delivery have not been verified.
- GitHub exact-source 1.0.194 signed release running independently.

## First hardening change
Shared constant-time bearer credential comparison for all four cron endpoints, fail-closed configuration, no-store unauthorized responses and negative unit tests. Preserve each endpoint's existing secret and authorization contract.

## Acceptance backlog
1. Read-only RPC grant inventory, threat model and isolated RLS/role regression tests; review anonymous username resolution and rate limiting.
2. Prioritize measured foreign-key indexes; reconcile migration history and stage reversible migrations with lock/time budgets.
3. Verify FCM authenticated test device delivery and token invalidation, retry queue, call expiry and notification recovery.
4. Validate production hostname, TLS, Cloudflare origin and private-media permissions without touching unrelated domains.
5. Verify backup availability and isolated restore; do not restore over production or enable paid retention without approval.
6. Verify credential presence without values, API limits, CI sequencing and exact-source signed upgrade gates.
7. No merge or release until 1.0.194 publication and this candidate's QA are confirmed. No added billing without approval.

No production mutations or secrets disclosed in this audit.

## Second engineering increment
FCM token refresh single-flight, credential-rotation isolation, strict internal notification navigation and bounded expiry validation. Regression tests cover rotation, failed-refresh retry, concurrent calls, malformed deadlines and unsafe URLs. No live credentials or device tokens used. Signed 1.0.194 feed smoke failed after APK build; failed release job requested again with unchanged gates.
