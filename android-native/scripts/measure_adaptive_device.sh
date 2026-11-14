#!/usr/bin/env bash
set -euo pipefail
# Dedicated test device with signed Sera installed. No account content or credentials.
pkg=et.sera.nativeapp
out="${1:-sera-adaptive-device-results}"
mkdir -p "$out"
adb get-state >/dev/null
adb shell getprop ro.build.version.sdk > "$out/android-api.txt"
adb shell getprop ro.product.cpu.abi > "$out/abi.txt"
adb shell dumpsys package "$pkg" | grep -E 'versionCode=|versionName=' > "$out/version.txt"
adb shell dumpsys gfxinfo "$pkg" reset >/dev/null
for i in 1 2 3; do
  adb shell am force-stop "$pkg"
  adb shell am start -W -n "$pkg/.MainActivity" > "$out/start-$i.txt"
  sleep 3
done
adb shell dumpsys gfxinfo "$pkg" framestats > "$out/frames.txt"
adb shell dumpsys meminfo "$pkg" > "$out/memory.txt"
printf 'Collected startup, frame and memory diagnostics in %s\n' "$out"
