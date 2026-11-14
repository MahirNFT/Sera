# Sera fluid motion release verification

This is the acceptance protocol, not a performance result.

## Build gates
- Web: typecheck, lint, unit tests and production build; preview on mobile and desktop.
- Android: native compile, messaging visual regression, feed/dock and wrapper instrumentation. Test the production-signed upgrade only after these checks pass.

## Device measurements
Test the same signed build on a budget Android phone and a 90/120 Hz device where available. Record display refresh rate, Android version, build SHA, thermal condition and network. Repeat the same 30-second scroll/interaction sequence three times; compare against the previous release using the same device and data. Use Android Studio System Trace/Perfetto for frame timeline and touch-to-display analysis. For a quick repeatable frame summary:

```sh
adb shell dumpsys gfxinfo et.sera.nativeapp reset
# Perform the same feed/inbox/drag/keyboard scenario on the device.
adb shell dumpsys gfxinfo et.sera.nativeapp framestats
```

Confirm the actual application ID from the installed build before running commands. Measure frame deadline misses rather than asserting a fixed FPS. Aim for <=16.7 ms at 60 Hz, <=11.1 ms at 90 Hz and <=8.3 ms at 120 Hz, with no regression in p95 frame time or janky-frame rate relative to baseline. These are targets, not guarantees.

For web, use Chrome DevTools Performance with mobile emulation and an actual Android browser: inspect main-thread long tasks, layout/paint, scroll frame timing and interaction latency. Target INP <=200 ms at p75 with field data when available; do not treat a single lab trace as field INP.

## Functional scenarios
1. Fast feed scrolling, scroll back, open a post, return without losing position; switch Home/Explore/Jobs/Profile and back.
2. Open Inbox, scroll older history, open/dismiss keyboard; verify latest message remains visible when at bottom, and history browsing is not forced to bottom.
3. Drag messaging sheet through all anchors; fling up/down, cancel pointer, open keyboard while dragging and confirm no stuck state.
4. Drag post/comment sheets; confirm cancellation, dismissal confirmation, scrolling, keyboard and focus remain intact.
5. Verify one haptic per navigation and subtle send feedback; system reduced-motion and haptic settings remain respected.
6. Compare low-RAM Android and regular device behavior, including dark/light themes and English, Amharic, Afaan Oromo.

Do not mark production released until these checks and signed APK verification are complete. Existing signed performance comparison workflow measures cold-start feed rendering; it is not a substitute for physical-device motion profiling.
