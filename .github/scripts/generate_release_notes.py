#!/usr/bin/env python3
"""
Extract version release notes from CHANGELOG.md for GitHub Releases,
falling back to `git log` commits since the previous tag when no matching
section exists.
"""

from __future__ import annotations

import argparse
import pathlib
import re
import subprocess
import sys


def extract_from_changelog(changelog_path: pathlib.Path, version: str) -> str:
    if not changelog_path.is_file():
        return ""

    text = changelog_path.read_text(encoding="utf-8")
    # Match "## v2.5.0", "## 2.5.0", "## [v2.5.0]", optional trailing date/suffix
    escaped = re.escape(version)
    header_re = re.compile(
        rf"^##\s+\[?v?{escaped}\]?(?:\s+.*)?$",
        re.IGNORECASE,
    )

    lines = text.splitlines()
    collecting = False
    collected: list[str] = []

    for line in lines:
        if collecting:
            if line.startswith("## "):
                break
            collected.append(line)
        elif header_re.match(line.strip()):
            collecting = True

    return "\n".join(collected).strip()


def run_git(args: list[str]) -> str:
    proc = subprocess.run(
        ["git", *args],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        return ""
    return proc.stdout.strip()


def extract_from_git_log(tag: str) -> str:
    ref = tag if (tag and run_git(["rev-parse", "--verify", "--quiet", tag])) else "HEAD"
    prev_tag = run_git(["describe", "--tags", "--abbrev=0", f"{ref}^"])

    if prev_tag:
        log_range = f"{prev_tag}..{ref}"
        notes = run_git(["log", log_range, "--no-merges", "--pretty=format:- %s (%h)"])
    else:
        notes = run_git(["log", ref, "-n", "15", "--no-merges", "--pretty=format:- %s (%h)"])

    return notes.strip()


def read_sha256(sha256_file: str) -> str:
    if not sha256_file:
        return ""
    p = pathlib.Path(sha256_file)
    if not p.is_file():
        return ""
    content = p.read_text(encoding="utf-8").strip()
    return content.split()[0] if content else ""


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version", required=True)
    parser.add_argument("--tag", default="")
    parser.add_argument("--apk-name", required=True)
    parser.add_argument("--signing-mode", default="release")
    parser.add_argument("--sha256-file", default="")
    parser.add_argument("--changelog", default="CHANGELOG.md")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    version = args.version.lstrip("v")
    notes = extract_from_changelog(pathlib.Path(args.changelog), version)
    source = "CHANGELOG.md"

    if not notes:
        notes = extract_from_git_log(args.tag)
        source = "git log"

    if not notes:
        notes = "- 例行版本构建与稳定性更新。"
        source = "default"

    sha256_hash = read_sha256(args.sha256_file)

    body_parts = [
        "## ✨ 本次更新",
        "",
        notes,
        "",
        "## 📦 安装",
        "",
        f"下载下方 `{args.apk_name}`，在 Android 8.0+ 设备上安装；或通过 ADB：",
        "",
        "```bash",
        f"adb install -r -g {args.apk_name}",
        "adb shell cmd package set-home-activity com.storybox.launcher/.HomeLauncherActivity",
        "```",
        "",
        f"- 签名方式：`{args.signing_mode}`",
    ]
    if sha256_hash:
        body_parts.append(f"- SHA-256：`{sha256_hash}`")

    out_path = pathlib.Path(args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text("\n".join(body_parts) + "\n", encoding="utf-8")

    print(f"Generated release notes for v{version} from {source} -> {out_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
