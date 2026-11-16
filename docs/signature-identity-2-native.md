# Sera Signature Identity 2.0 — native security rollout

## Implemented in this branch

- Opt-in native Android **strong biometric** app unlock, supporting enrolled Class 3 fingerprint and eligible face hardware through `androidx.biometric.BiometricPrompt`.
- Opt-in Android **system device credential** unlock (PIN/pattern/password). Android itself verifies the credential, controls lockouts and protects secrets. Android 11+ uses credential-only `BiometricPrompt`; Android 8–10 uses the system credential confirmation activity for compatibility.
- Full-screen, nontransparent app-lock surface that intercepts touches, remains above the retained Compose workspace and does **not** log out or clear feed, message or call state.
- Lock on background and on restored authenticated sessions when opted in.
- Device-only, Android Keystore-backed encrypted preferences bind unlock mode to the authenticated Supabase user. Sign-out clears local unlock configuration; a different user cannot inherit it.
- Security setup lives in **Settings → Sign-in & device security**. Enabling, switching or disabling the feature requires the OS verification prompt.
- Three-language Android UI: English, Amharic, Afaan Oromo. Account password and OAuth flows remain unchanged.
- Unit tests for local option normalization and user isolation.

## Security boundaries

Local device unlock is *not* a Supabase authentication method; it never mints tokens or bypasses server authorization. The canonical access/refresh tokens continue to be handled by the existing `SessionStore` and the Supabase Auth API. Sera does not collect or persist biometric images, Android PINs, system gestures or other secret material. The optional app-lock guards casual access to an already signed-in installation; it does **not** defend against a compromised OS or rooted device.

The native credential mode uses the user's **existing Android PIN, pattern or password**, not an independent four-digit Sera PIN or separate Sera-drawn 3×3 pattern. Do not market it as a bespoke lock until the separate secure credential design is audited and implemented.

Authentication failures do not automatically revoke a valid Supabase session. Users may choose full account sign-in as recovery, which clears local session credentials and app-lock preference.

No new backend tables, JWT privileges, public endpoints, auth-provider secrets, or Supabase RLS policies are introduced in this branch.

## Work still required before claiming the entire Signature Identity 2.0 scope

- **Web passkeys (experimental, gated)**: this branch now includes browser login and enrollment using Supabase Auth's experimental server-verified WebAuthn flow, with `SERA_PASSKEYS_EXPERIMENTAL=disabled` by default. Before enabling, configure **Authentication → Passkeys** in the correct Supabase project, set and permanently stabilize its relying-party ID and approved HTTPS origins, verify the actual deployed sign-in and authenticated registration paths, review security-sensitive account enrollment and user-visible recovery, and run production-like browser tests. This is not publicly released yet.
- **Native Android passkeys**: still need Credential Manager WebAuthn ceremony integration with signing-certificate app origin and server-verified Supabase challenge flows, plus cross-device and recovery testing. Do not treat Android biometric local unlock as a passkey.
- **Account recovery and step-up**: review server-side reauthentication for security changes, support multi-device session revocation, and audit OAuth PKCE/app links.
- **Optional standalone app PIN / pattern**: only after security review of hardware-backed key-release, brute-force limits, migration, forgotten-secret reset and accessibility. Do not store a PIN or gesture verifier that can be guessed offline.
- **Automatic lock timings (implemented in the next candidate)**: immediately (default), 30 seconds, 1 minute, or 5 minutes after backgrounding. Changes require fresh OS verification, persist only in encrypted Android preferences, and fail closed to immediate locking if corrupted. A process restart still starts with the app lock. Verify behavior through Android lifecycle/hardware tests before stable release.
- **System tests**: verify biometric enrollment/re-enrollment, strong/weak face hardware, devices with PIN versus pattern, API 26/28/29/30/35, activity lifecycle, calls, deep links, account switching, offline restore, device restart and update-in-place.
- **Release**: require successful native CI, signed APK build with existing production signing identity, real-device installation/upgrade verification, and review. Do not merge or publish just because compilation succeeds.

## Acceptance checks

1. With app lock **off**, the prior native sign-in and navigation remain unchanged.
2. With app lock **on**, backgrounding and returning displays the opaque lock screen, not a reconstructed feed.
3. Correct OS verification unlocks without refreshing the app or revealing any credential to Sera.
4. Cancellation, failed verification and unavailable hardware never unlock or unexpectedly log out.
5. Full account sign-in remains available if the local factor is unusable.
6. An account change cannot inherit another user's local unlock preference.
7. No old APK installation must be removed to use the next properly signed upgrade.

## Additional native privacy hardening (next signed candidate)

- Task-switcher snapshots: Android 13+ uses `Activity.setRecentsScreenshotEnabled(false)`, so Recents cannot display a capture of private messages or feed drafts. Android 8–12 temporarily sets `FLAG_SECURE` while the activity is paused, then clears it when foregrounded, preserving normal in-app screenshots.
- Unknown persisted unlock modes map to **device credential**, not an unlocked app. Missing or explicit `off` settings remain unprotected by design.
- Emulator instrumentation checks that account-bound preferences are encrypted at rest, survive re-creation, reject unsupported lock timings and clear on opt-out. They do not replace genuine fingerprint/face hardware QA.
- QA before promotion: background Sera while viewing a private conversation, enter Android Recents, verify previews are not readable; resume and test screenshots, calls, authentication prompts, and all supported Android versions.

Android platform reference: https://developer.android.com/reference/android/app/Activity#setRecentsScreenshotEnabled(boolean)
