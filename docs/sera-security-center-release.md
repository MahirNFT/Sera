# Sera Security Center — initial production-safe integration

## Implemented in this change

- New account-level **Security & sign-in** destination on the Sera website.
- A multilingual, keyboard-accessible and responsive Security Center with English, Amharic, and Afaan Oromo strings, and dark-theme support.
- Read-only email-verification, current authenticator-enrollment, and authenticator-assurance indicators sourced from Supabase Auth. No simulated security state or score.
- A server action to revoke **other** Supabase Auth refresh sessions, with an assurance-level check when the account already uses MFA. Existing access tokens can survive until their expiry.
- Verified-email password-reset entry and sign out of the current session.
- Separate native Android Security Center, routed through Settings and invoking the existing in-app password-change flow.
- Account-recovery metadata brand correction: Sera, not Sera.et.

## Deliberately not enabled by this change

- TOTP enrollment/unenrollment: the native Android authentication path and all protected backend APIs must enforce AAL2 consistently before opt-in is exposed.
- Android biometric or PIN/pattern app lock: these require proper system biometric/Keystore integrations, lockout and recovery policy, and real-device tests.
- Passkeys: platform and beta-provider compatibility must be validated.
- A remote device **list** and a security activity timeline: no trustworthy account-scoped source has been validated yet.
- Recovery codes: the supported application MFA backend API does not provide them. The Supabase **dashboard user's** recovery-code feature is separate from application-user MFA.

## Release gates

1. `npm ci && npm run lint && npm run typecheck && npm test && npm run build`.
2. Android Gradle build and UI tests.
3. Verify auth and logout semantics against test accounts. Do not use customer accounts.
4. Verify the existing Android package name and signing certificate, with a monotonically increasing versionCode before publishing an update.
5. Verify actual Vercel production deployment rather than claiming an accepted Git commit is live.

## Security audit follow-ups

A 2026-11-17 Supabase advisor run reported several restricted RLS tables without policies, plus SECURITY DEFINER function execution warnings. Some no-policy tables may be intentionally private, so each requires a permission-by-permission review before any migration. This release makes no broad RLS permission changes.

## Compatibility

No database migration; no changes to user identity or profile data; no new authentication bypass; and existing messaging, jobs, feed and navigation infrastructure are preserved.
