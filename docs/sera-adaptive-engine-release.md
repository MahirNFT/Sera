# Sera Adaptive Engine 1.0 — release qualification

Android API 26+; existing ARM32/ARM64/x86/x86_64 release variants, signing and in-app updater retained. Automatic policy uses app heap class, low-RAM status, total RAM, memory pressure, battery saver/level, API-guarded thermal status, free storage and display refresh-rate signal. No personal identifiers or content collected. Device estimates are hints, not throughput or FPS measurements.

Policy controls bounded image decode, memory-cache sizing, optional feed prefetch, secondary sync, media fallback, app transitions and disk-cache budgets. Existing account-scoped encrypted cache and authorization checks remain authoritative. Background maintenance is unique WorkManager work (battery/storage not low), with no network or account mutations. Existing push/call services and user-initiated requests are unchanged. Do not bypass OS background/permission restrictions. No offline write queue is introduced without idempotency and RLS verification.

## Verification
- Signed CI: authenticated feed, all Android instrumentation including adaptive policy tests, upgrade, calls and feed smoke, ABI/certificate checks.
- Starter ART baseline profile + ProfileInstaller; not generated/benchmarked Macrobenchmark output.
- On real devices run `bash android-native/scripts/measure_adaptive_device.sh` with a signed release installed. It records cold startup, gfxinfo and memory diagnostics; no user content.
- Compare release 1.0.160 with 1.0.161 on low-RAM Android 8/10, mid-range 12/14, Android 15/16 flagships, 60/90/120Hz, ARM32/ARM64, tablets and foldables. Test battery saver, weak/fast metered, Wi-Fi switching, low storage, memory trim, process death, rotation, font scale, calls and message notifications. Record p50/p95 startup and frame times, PSS, battery drain and ANRs; no measured improvement or universal compatibility claim until physical evidence.
- Follow-up: generate device-traced Baseline Profiles and Macrobenchmark suite; production telemetry requires explicit privacy review and distribution configuration.
