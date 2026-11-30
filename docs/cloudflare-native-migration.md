# Sera 1.0.197 — Cloudflare Native Architecture

Baseline: signed Android 1.0.196, main dce84f72df54fd9bf1a381836bc897800e3e4f78.

## Slice 1 — fresh compatibility build
- Port only the known experimental compatibility workflow from historical PR #81, not its unrelated code or older web surfaces. Keep the existing Next.js app, lockfile, Android update and production domain intact.
- Use the previously tested vinext 1.4.6 in a disposable CI checkout; generate the adapter configuration there. Do not install it permanently until compatibility and dependency review are complete.
- Build prerequisites, adapter check and build must pass on the current source. CI has no Cloudflare deployment credentials, no provisioning, no publish step.
- Historical PR #81 workflow 45806355045 passed including its staging deployment step. A later read of the account owning the production Sera Worker did not find sera-web-staging. Treat staging location/ownership as unresolved rather than assume prior success means live staging exists.

## Acceptance sequence
1. Verify current exact-source Cloudflare compilation and review unsupported APIs, dependencies, asset manifest and deployment size. Sharp native processing, Nodemailer transport, PDF generation, Next server actions, authenticated cookies and after() jobs require actual runtime acceptance, not merely compilation.
2. Confirm correct Cloudflare account and staging Worker ownership. Prepare isolated staging deployment with explicit no-provisioning, no routes, no public registration, no indexing and test-only environment/secrets. Validate free-plan resource limits before any remote deployment; never auto-upgrade. Keep R2 disabled.
3. Test authenticated flows using controlled test accounts and non-production data: sign-in, OAuth callbacks, session restoration, feed, media privacy and deletion, messages, jobs, video gate, call signaling, Firebase notification delivery, updater metadata and installable PWA.
4. Compare production and staging; verify rollback, DNS zone identifier, current record and TLS ownership. No DNS changes or retirement of existing origin until all checks pass.
5. Preserve Supabase PostgreSQL/Auth, RLS, Firebase and signed Android updater. No schema migration or new paid resources. Native FFmpeg video worker remains separately deferred.

This first slice is not a live deployment or proof of runtime compatibility. No production traffic has been changed.

## Slice 2 — local runtime and deployment target validation
- Verified live zone is active on the Free Website plan and belongs to the same account as the existing sera Worker. Its deployed version is 62d91414-781b-4662-9a6f-bd455d225660 (rollback reference); no staging Worker was found. No ordinary DNS record was returned for the production subdomain; inspect Worker custom domains/routes separately before cutover.
- Run the built application using local Vite preview and check unauthenticated home, sign-in, manifest and PWA assets. No account creation, authenticated requests, user data changes or privileged secrets in the smoke test.
- A separate dry-run step checks that the repository's configured Cloudflare account matches the verified account, validates token access to its existing sera Worker, and targets sera-web-staging only. No upload, provisioning, DNS change or billing upgrade. Do not consider the dry-run proof of remote runtime acceptance or actual free-tier eligibility.
- Cloudflare's current Workers Free limits include 100,000 requests/day and a 64 MiB uncompressed Worker limit (November 19, 2026 documentation); verify the actual Workers subscription and generated upload size before remote deployment. The Free Website zone plan alone does not establish Workers subscription status.

## Slice 3 — isolated staging deployment
- Deploy only from the named same-repository feature PR after local runtime and dry-run checks succeed. Target is a new sera-web-staging Worker; refuse any preexisting target, paid resource provisioning, unexpected bindings, multiple Workers, or excessive bundle size. No production credentials other than the existing publishable Supabase configuration, no production service-role key, no SMTP, no Firebase private key.
- Disable all public routes, workers.dev and preview URLs; verify endpoint isolation after deploy. No production DNS, no account upgrades, no public invocation or authenticated test on the deployed Worker until protected access and an isolated test-data strategy are established. Existing billing-read access remains unavailable; do not claim verified Workers subscription status.
- Current official limits: https://developers.cloudflare.com/workers/platform/limits/ . Remote deployment and protected runtime acceptance remain separate verification gates.

## Slice 4 — fail-closed acceptance foundation (queued)
- Extend the existing local Worker smoke script with malformed or missing native feed authorization, malformed native message preview authorization, invalid post media ID, and an unauthenticated cron request. Verify exact denial codes, absence of sensitive response bodies and no-store cache directives on these routes.
- No real credentials, data lookup IDs, authenticated write operations, new resources or public staging endpoints are required for these checks.
- Keep this patch off the active staging branch until the deployment attempt is settled. If staging is present, reconcile the deployment workflow's create-only guard before integrating; never overwrite an existing Worker merely to make CI pass.
- Full remote acceptance still requires verified protected access, an isolated test data strategy, and authenticated flows. These checks do not establish authenticated runtime readiness or migration completion.

### Staging configuration correction
Run 46359355781 passed account authorization, local runtime and bundle checks (6,510,437 bytes excluding source maps), but rejected the generated Worker config because `triggers` was an object rather than an array. The deployment step was skipped. Correct the configuration to an empty trigger array; preserve the no-route, no-provisioning and create-only safeguards. Include the queued fail-closed tests in the next candidate.

## Slice 6 — read-only deployment metadata audit (queued)
- Run `node --test tests/cloudflare-staging-audit.test.mjs` for synthetic isolation checks. Run `node scripts/audit-cloudflare-staging.mjs` with the existing deployment token/account only after the isolated Worker exists. Audit expected bindings, public endpoint flags, custom domains and the active version; output no binding values or tokens.
- Do not confuse metadata with runtime acceptance. Verify zone routes independently, then establish protected access and test-data isolation. No writes or changes to production.

### Slice 7 — post-media runtime recovery
Run 46359772075 passed public routes, PWA assets and native feed/message authorization denial but returned 500 rather than the required private 404 for an invalid media ID. Suspect eager native Sharp initialization under Workers; move its import into the existing authorized resize callback so denial, original delivery and authorized cache hits do not require native module initialization. Keep the exact 404 and no-store assertions; no weakening of tests. This hypothesis requires runtime CI confirmation. If Sharp cannot load, authorized originals remain the fallback; authenticated uploads and image processing parity remain unverified. Run the metadata audit fixture tests before deployment.

### Slice 8 — isolate repeated asset-upload authorization failures
Attempt 4 still returned HTTP 403 at asset upload despite dashboard permission changes. The account inventory, local security checks and dry run passed; do not repeat credential edits blindly. Verify the credential used by Actions via user/account token verification, logging only the token ID suffix (not the secret), and make a direct empty-manifest asset-upload-session request for the isolated staging target. Report HTTP status and Cloudflare error codes only; never print the response because success can include a temporary upload JWT. An empty session uploads no files or deployment. If direct authorization fails, stop before the CLI; otherwise continue the guarded deployment. Connector token-policy inspection is unavailable and GitHub secret values cannot be inspected. No production Worker or DNS changes.

### Slice 9 — isolated bootstrap recovery
Cloudflare connector successfully created the dedicated inert `sera-web-staging` Worker in the verified Yenedeen account. It serves only a private-cache 404, has no bindings, and both workers.dev and preview endpoints were confirmed disabled. Deployment 69d526f4-59f0-4afc-9a77-f7d810b4be4d, version 5482fef6-9777-4403-a454-8eb0cd05e6b9. Replace the create-only guard with an exact bootstrap identity and isolation check; refuse to overwrite any other version. The same direct asset-session diagnostic must succeed before upload. Run metadata audit after publication. No change to production Worker, DNS, subscription, or paid resource bindings. This is only a bootstrap, not the deployed Sera application; successful upload and protected runtime remain pending.

### Slice 10 — verified staging bootstrap replacement
Run 46377352642 confirmed HTTP 200 from the direct asset-session endpoint after creation of the inert Worker. The CLI stopped at its script API conflict guard before uploading. The exact bootstrap deployment and version and disabled endpoints were independently reverified. Permit `--force` solely in the isolated staging workflow after immediately rechecking that exact remote version and the local target configuration; all resource provisioning remains disabled. This does not authorize overwriting production or another staging version. Actual upload, metadata verification, protected runtime, and release remain pending.

### Signed Android 1.0.197 release scope
PR #94 passed all four checks and deployed the isolated staging application; staging version 731f9198-3276-4e7e-b7ae-c7dcec193479, public endpoints disabled. Production migration is NOT complete. Cloudflare Access is not enabled; protected runtime and authenticated web acceptance remain required before a separate cutover. At the user's request to publish now, release 1.0.197 as the staging-foundation checkpoint, retaining the native application's current production backend, disabled video upload and existing Android functionality. No new native UX feature is claimed. Require the existing five exact-source CI gates, live production read-only contracts, signed upgrade from 1.0.196, authenticated feed verification and signed public in-app publication. No DNS, production Worker or paid resource changes authorized by this release.
