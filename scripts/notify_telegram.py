#!/usr/bin/env python3
"""
Posts a formatted release announcement with changelog summary and standardized APK download
link into Telegram `# Announcements & Releases` using `config/telegram_topics.json`.
Never logs or prints `TELEGRAM_BOT_TOKEN`.
"""

from __future__ import annotations

import argparse
import html
import json
import os
import pathlib
import re
import sys
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent


def extract_release_notes(tag: str) -> str:
    note_file = ROOT / "docs" / "release_notes" / f"{tag}.md"
    if note_file.exists():
        raw = note_file.read_text(encoding="utf-8").strip()
    else:
        ver = tag.lstrip("vV")
        cl = ROOT / "CHANGELOG.md"
        if not cl.exists():
            return "See GitHub Release for full patch notes."
        text = cl.read_text(encoding="utf-8")
        pat = re.compile(rf"^##\s+\[?v?{re.escape(ver)}\]?[^\n]*\n(.*?)(?=^##\s+|\Z)", re.M | re.S)
        m = pat.search(text)
        raw = m.group(1).strip() if m else "See GitHub Release for full patch notes."

    lines = []
    for line in raw.splitlines():
        s = line.strip()
        if not s:
            continue
        if s.startswith("## ") or s.startswith("### "):
            heading = s.lstrip("# ").strip()
            lines.append(f"\n<b>{html.escape(heading)}</b>")
        elif s.startswith("- "):
            clean = re.sub(r"\*\*(.*?)\*\*", r"\1", s[2:])
            clean = re.sub(r"\[([^\]]+)]\(([^)]+)\)", r"\1", clean)
            clean = clean.replace("`", "")
            lines.append(f"• {html.escape(clean)}")
        else:
            clean = re.sub(r"\[([^\]]+)]\(([^)]+)\)", r"\1", s)
            lines.append(html.escape(clean))
    joined = "\n".join(lines).strip()
    if len(joined) > 2600:
        joined = joined[:2580].rstrip() + "…"
    return joined


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--tag", required=True)
    parser.add_argument("--repo", default="YoMitsuApp/YoMiTsu")
    args = parser.parse_args()

    token = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
    if not token:
        print("SKIP: TELEGRAM_BOT_TOKEN not configured.")
        return 0

    cfg_path = ROOT / "config" / "telegram_topics.json"
    if not cfg_path.exists():
        print("SKIP: config/telegram_topics.json missing.")
        return 0
    cfg = json.loads(cfg_path.read_text(encoding="utf-8"))
    chat_id = str(cfg.get("chat_id", "-1005685072238"))
    topics = cfg.get("topics", {})
    thread_id = (
        (topics.get("announcements") or {}).get("message_thread_id")
        or (topics.get("releases") or {}).get("message_thread_id")
    )

    tag = args.tag
    apk_name = f"YoMiTsu-android-{tag}.apk"
    rel_base = f"https://github.com/{args.repo}/releases/download/{tag}"
    rel_page = f"https://github.com/{args.repo}/releases/tag/{tag}"
    notes = extract_release_notes(tag)

    text = (
        f"🚀 <b>YoMiTsu {html.escape(tag)} Released!</b>\n"
        f"{notes}\n\n"
        f"<b>Direct Download</b>\n"
        f"• <a href=\"{rel_base}/{apk_name}\">{html.escape(apk_name)}</a>\n"
        f"• <a href=\"{rel_base}/SHA256SUMS.txt\">SHA256SUMS.txt</a>\n"
        f"• <a href=\"https://github.com/sponsors/OneShadowAK\">Support &amp; Sponsor on GitHub</a>"
    )

    payload: dict = {
        "chat_id": chat_id,
        "text": text,
        "parse_mode": "HTML",
        "disable_web_page_preview": True,
        "reply_markup": {
            "inline_keyboard": [
                [{"text": f"Download {apk_name}", "url": f"{rel_base}/{apk_name}"}],
                [
                    {"text": "Release Notes", "url": rel_page},
                    {"text": "Sponsor", "url": "https://github.com/sponsors/OneShadowAK"},
                ],
            ]
        },
    }
    if thread_id:
        payload["message_thread_id"] = thread_id

    req = urllib.request.Request(
        f"https://api.telegram.org/bot{token}/sendMessage",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            print(f"[SENT][telegram] HTTP {resp.status} chat={chat_id} thread={thread_id}")
            return 0
    except urllib.error.HTTPError as e:
        print(f"ERROR Telegram HTTP {e.code}: {e.read().decode('utf-8', errors='replace')}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
