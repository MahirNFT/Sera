#!/usr/bin/env python3
"""Read-only production contract check. No service-role secrets or writes."""
import json
import os
from pathlib import Path
import re
import time
import urllib.error
import urllib.request
from feed_qa_auth import login

BASE = "https://okegwojigrtxadvgxpwm.supabase.co"
DUMMY = "00000000-0000-0000-0000-000000000000"

def exact_ci_status(runs, sha, required):
    latest = {}
    passed = set()
    for run in runs:
        path = run.get("path", "").split("@", 1)[0]
        if run.get("head_sha") != sha or path not in required or run.get("event") not in ("push", "pull_request"):
            continue
        if path not in latest or run["id"] > latest[path]["id"]:
            latest[path] = run
        if run.get("status") == "completed" and run.get("conclusion") == "success":
            passed.add(path)
    failed = {path for path, run in latest.items()
              if run.get("status") == "completed" and run.get("conclusion") != "success"}
    return passed, failed

def verify_deferred_release(version):
    """Require successful CI on the exact reviewed source; never accept another SHA."""
    root = Path(__file__).resolve().parents[2]
    sha = os.environ.get("GITHUB_SHA", "")
    token = os.environ.get("GH_TOKEN", "")
    if not re.fullmatch(r"[0-9a-f]{40}", sha) or not token:
        raise SystemExit("Release blocked: source SHA or CI read credential missing.")
    repo = os.environ.get("GITHUB_REPOSITORY", "")
    if os.environ.get("GITHUB_REPOSITORY_ID") != "1449254410" or not re.fullmatch(r"[A-Za-z0-9_.-]+/Sera", repo):
        raise SystemExit("Release blocked: unexpected GitHub repository identity.")
    request = urllib.request.Request(
        "https://api.github.com/repos/" + repo + "/actions/runs?head_sha=" + sha + "&per_page=100",
        headers={"Authorization": "Bearer " + token, "Accept": "application/vnd.github+json",
                 "X-GitHub-Api-Version": "2022-11-28"})
    required = {
        ".github/workflows/sera-native-android.yml",
        ".github/workflows/messaging-native-visual.yml",
        ".github/workflows/release-gate.yml",
        ".github/workflows/verify.yml",
    }
    if version in ("1.0.191", "1.0.192", "1.0.193", "1.0.194", "1.0.195", "1.0.196", "1.0.197"):
        required.add(".github/workflows/web-pwa-device-qa.yml")
    # Main's merge commit starts its own checks; wait briefly rather than
    # failing merely because another runner is still compiling. No gate bypass.
    deadline = time.monotonic() + (600 if version in ("1.0.191", "1.0.192", "1.0.193", "1.0.194", "1.0.195", "1.0.196", "1.0.197") else 0)
    while True:
        with urllib.request.urlopen(request, timeout=30) as response:
            runs = json.load(response)["workflow_runs"]
        passed, failed = exact_ci_status(runs, sha, required)
        if failed:
            raise SystemExit("Release blocked: exact-commit CI failed: " + ", ".join(sorted(failed)))
        if required <= passed:
            break
        if time.monotonic() >= deadline:
            raise SystemExit("Release blocked: exact-commit CI pending: " + ", ".join(sorted(required-passed)))
        print("Waiting for exact-commit CI:", ", ".join(sorted(required-passed)), flush=True)
        time.sleep(30)
    native = (root / "android-native/app/src/main/java/et/sera/nativeapp/SeraVideoUploadJob.kt").read_text()
    manifest = (root / "android-native/app/src/main/AndroidManifest.xml").read_text()
    media = (root / "lib/social/comment-media-ready.ts").read_text()
    if "SERA_NATIVE_VIDEO_UPLOAD_READY=false" not in native or "return false &&" not in media:
        raise SystemExit("Release blocked: deferred capability hold changed.")
    # Read actual service tag, not just an unrelated enabled=false attribute.
    service = re.search(r"<service\b[^>]*SeraVideoUploadJob[^>]*>", manifest, re.DOTALL)
    if service is None or 'android:enabled="false"' not in service.group(0):
        raise SystemExit("Release blocked: native background upload service not held.")
    print("Exact-commit CI and deferred upload safeguards verified.")

def main():
    version = os.environ.get("VERSION_NAME")
    code = os.environ.get("VERSION_CODE")
    supported = {"1.0.189": "191", "1.0.190": "192", "1.0.191": "193", "1.0.192": "194", "1.0.193": "195", "1.0.194": "196", "1.0.195": "197", "1.0.196": "198", "1.0.197": "199"}
    if version not in supported and code not in supported.values():
        return
    if supported.get(version) != code:
        raise SystemExit("Video/Social Signature versionName and versionCode mismatch.")
    root = Path(__file__).resolve().parents[2]
    properties = (root / "android-native/release-version.properties").read_text().splitlines()
    deferred = "release_profile=verified_features_worker_deferred" in properties
    if version in ("1.0.190", "1.0.191", "1.0.192", "1.0.193", "1.0.194", "1.0.195", "1.0.196", "1.0.197") and not deferred:
        raise SystemExit("Release blocked: this version must preserve deferred video safeguards.")
    if not deferred and (os.environ.get("SERA_189_APPROVED_SHA") != os.environ.get("GITHUB_SHA") or not os.environ.get("GITHUB_SHA")):
        raise SystemExit("Release blocked: exact source SHA has not passed production acceptance.")
    try:
        if deferred:
            verify_deferred_release(version)
        _, access = login()
        headers = {"apikey": os.environ["SERA_SUPABASE_ANON_KEY"].strip(), "Authorization": "Bearer " + access, "Content-Type": "application/json"}
        def read(path, payload=None):
            request = urllib.request.Request(BASE + path, headers=headers,
                data=None if payload is None else json.dumps(payload).encode())
            with urllib.request.urlopen(request, timeout=30) as response:
                return json.load(response)
        clips = read("/rest/v1/sera_videos?select=id,processed_storage_path,economy_storage_path,chapters,learning_topic,video_cv_title&limit=1")
        if not isinstance(clips, list):
            raise ValueError("Unexpected video response")
        lessons = read("/rest/v1/rpc/sera_learning_feed", {"p_offset": 0})
        thread = read("/rest/v1/rpc/sera_comment_thread_page", {"p_post": None, "p_video": DUMMY, "p_parent": None, "p_offset": 0, "p_limit": 1})
        if not isinstance(lessons, list) or thread != []:
            raise ValueError("Unexpected discussion or learning contract")
        if deferred:
            recommendations = read("/rest/v1/rpc/sera_video_recommendations", {})
            if not isinstance(recommendations, list):
                raise ValueError("Unexpected recommendations contract")
            print("Live read-only video contracts verified; publishing capabilities remain disabled.")
        else:
            request = urllib.request.Request("https://sera.hisabtech.com/api/comments/media", headers={"Accept": "application/json", "Cache-Control": "no-store"})
            with urllib.request.urlopen(request, timeout=30) as response:
                ready = json.load(response)
            if ready.get("available") is not True:
                raise ValueError("Comment media disabled")
    except (KeyError, ValueError, TypeError, AttributeError, urllib.error.URLError, TimeoutError, OSError):
        raise SystemExit("Production video/discussion contract failed. Signed release blocked.") from None
    print("Production video/discussion contract verified. No production writes performed.")

if __name__ == "__main__":
    main()
