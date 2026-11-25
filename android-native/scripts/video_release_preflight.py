#!/usr/bin/env python3
"""Read-only production contract check. No service-role secrets or writes."""
import json
import os
import sys
import urllib.error
import urllib.request
from feed_qa_auth import login

BASE = "https://okegwojigrtxadvgxpwm.supabase.co"
DUMMY = "00000000-0000-0000-0000-000000000000"

def main():
    version = os.environ.get("VERSION_NAME")
    code = os.environ.get("VERSION_CODE")
    if version != "1.0.189" and code != "191":
        return
    if version != "1.0.189" or code != "191":
        raise SystemExit("Sera 1.0.189 requires versionCode 191.")
    if os.environ.get("SERA_189_APPROVED_SHA") != os.environ.get("GITHUB_SHA") or not os.environ.get("GITHUB_SHA"):
        raise SystemExit("Release blocked: exact source SHA has not passed production acceptance.")
    try:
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
