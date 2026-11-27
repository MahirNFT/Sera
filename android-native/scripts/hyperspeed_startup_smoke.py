#!/usr/bin/env python3
"""Disposable-emulator startup smoke, not a physical-device Macrobenchmark.
Only run on an isolated test emulator; reinstalls the explicitly supplied test APK once.
"""
import argparse
import json
import math
import re
import statistics
import subprocess
import time
from pathlib import Path

PACKAGE = "et.sera.nativeapp"
COMPONENT = PACKAGE + "/.MainActivity"

def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True,
                          text=True, timeout=60).stdout

def metric(text, name):
    match = re.search(r"(?m)^\s*" + re.escape(name) + r":\s*(\d+)", text)
    return int(match.group(1)) if match else None

def launch_ms(text):
    if not re.search(r"(?m)^Status:\s*ok\s*$", text):
        raise RuntimeError("Activity did not launch successfully")
    value = metric(text, "TotalTime")
    if value is None or value <= 0:
        raise RuntimeError("No positive cold launch TotalTime")
    return value

def summary(values):
    if not values:
        return None
    ordered = sorted(values)
    return {"n": len(ordered), "p50": statistics.median(ordered),
            "p95": ordered[math.ceil(len(ordered)*.95)-1]}

def install_fixture(args):
    if not args.allow_reset:
        raise RuntimeError("Use --allow-reset on a disposable emulator only")
    if not adb("get-serialno").strip().startswith("emulator-") or adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Refusing to reset application data on a physical device")
    if not args.apk.is_file():
        raise RuntimeError("Test APK is missing")
    installed = adb("shell", "pm", "list", "packages", PACKAGE).splitlines()
    if "package:" + PACKAGE in installed:
        adb("shell", "am", "force-stop", PACKAGE)
        if adb("uninstall", PACKAGE).strip() != "Success":
            raise RuntimeError("Could not remove prior disposable test fixture")
    if "Success" not in adb("install", str(args.apk)).splitlines():
        raise RuntimeError("Could not install test APK")
    if "package:" + PACKAGE not in adb("shell", "pm", "list", "packages", PACKAGE).splitlines():
        raise RuntimeError("Expected application package is not installed")

def collect(args):
    install_fixture(args)
    rows = []
    # No authenticated session; the fixture deliberately excludes real accounts.
    for iteration in range(args.iterations+1):
        adb("shell", "am", "force-stop", PACKAGE)
        adb("logcat", "-c")
        launch = adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN",
                     "-c", "android.intent.category.LAUNCHER", "-n", COMPONENT)
        first_frame = launch_ms(launch)
        time.sleep(4)
        logs = adb("logcat", "-d", "-s", "SeraPerf:I", "*:S")
        ready = re.search(r"operation=launch_destination_ready elapsed_ms=(\d+) status=200", logs)
        mem = adb("shell", "dumpsys", "meminfo", PACKAGE)
        gfx = adb("shell", "dumpsys", "gfxinfo", PACKAGE)
        row = {"cold_first_frame_ms":first_frame,
               "destination_ready_ms":int(ready.group(1)) if ready else None,
               "settled_pss_kib":metric(mem,"TOTAL PSS"),
               "startup_rendered_frames":metric(gfx,"Total frames rendered"),
               "startup_janky_frames":metric(gfx,"Janky frames")}
        # Discard first run to reduce first-install initialization variation.
        if iteration:
            rows.append(row)
    fields = list(rows[0])
    return {"label":args.label,"scope":"logged-out debug emulator, cold process, not physical-device performance",
            "android_api":adb("shell","getprop","ro.build.version.sdk").strip(),
            "abi":adb("shell","getprop","ro.product.cpu.abi").strip(),
            "model":adb("shell","getprop","ro.product.model").strip(),
            "iterations":rows,
            "metrics":{key:summary([row[key] for row in rows if row[key] is not None]) for key in fields}}

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--label",required=True)
    parser.add_argument("--iterations",type=int,default=5,choices=range(3,21))
    parser.add_argument("--allow-reset",action="store_true")
    parser.add_argument("--apk",type=Path,required=True)
    parser.add_argument("--output",type=Path,required=True)
    args=parser.parse_args()
    result=collect(args)
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(result,indent=2)+"\n")
    print(json.dumps({k:v for k,v in result.items() if k!="iterations"},indent=2))

if __name__=="__main__":
    main()
