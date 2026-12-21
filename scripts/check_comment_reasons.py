#!/usr/bin/env python3
"""Checks that added or checked code comments start with a valid reason marker.

Adapted from PaulWoitaschek/Voice's scripts/check_comment_reasons.ts.
Uses Python 3 stdlib so it works without requiring Node.js.

Usage:
  python3 scripts/check_comment_reasons.py --staged   # Check only added lines in staged diff
  python3 scripts/check_comment_reasons.py --all      # Check all tracked .kt/.kts files
"""

from __future__ import annotations

import re
import subprocess
import sys

MARKERS: dict[str, str] = {
    "platform": "Android, a library, or a tool behaves in a surprising way",
    "order": "the order must stay as it is",
    "format": "a rule from outside, like ID3/M4B/FFmpeg specs or JSON format",
    "guard": "protects against a case that looks impossible, like corrupt input or double tap",
    "perf": "makes the code fast or keeps memory low",
    "compat": "keeps old saved data or older Android versions working",
    "mirror": "must match code elsewhere, naming the place like [ChapterEngine] or a file path",
    "ux": "how a screen looks or feels, like no jitter, flicker, or clipping",
    "a11y": "makes the app work with TalkBack and other accessibility services",
    "product": "what ABCD does, like spoiler rules or defaults, that looks arbitrary in code",
}

EXTENSIONS = ("*.kt", "*.kts")
MARKER_RE = re.compile(r"^([a-z0-9]+): ")
MIRROR_REF_RE = re.compile(r"\[[^\]]+\]|[\w./-]+\.(kt|kts|xml|yml|json|toml|md)\b")
URL_RE = re.compile(r"^https?://")


def strip_comment_prefix(raw: str) -> str:
    text = raw.strip()
    text = re.sub(r"^//+|^/\*+|\*/$", "", text).strip()
    text = re.sub(r"^\*(?!/)", "", text).strip()
    return text


def has_reason(text: str) -> bool:
    if not text:
        return True
    match = MARKER_RE.match(text)
    if match:
        marker = match.group(1)
        if marker == "mirror":
            return bool(MIRROR_REF_RE.search(text))
        if marker in MARKERS:
            return True
    words = text.split()
    if words and all(URL_RE.match(w) for w in words):
        return True
    return text.startswith("renovate:")


def run_git(*args: str) -> str:
    result = subprocess.run(
        ["git", *args],
        check=True,
        capture_output=True,
        text=True,
    )
    return result.stdout


def extract_file_comments(source: str) -> list[tuple[int, str]]:
    lines = source.splitlines()
    found: list[tuple[int, str]] = []
    i = 0
    while i < len(lines):
        stripped = lines[i].strip()
        start = i
        if stripped.startswith("//"):
            while i + 1 < len(lines) and lines[i + 1].strip().startswith("//"):
                i += 1
            parts = [strip_comment_prefix(l) for l in lines[start : i + 1]]
            found.append((start + 1, " ".join(p for p in parts if p)))
        elif stripped.startswith("/*"):
            while "*/" not in lines[i] and i + 1 < len(lines):
                i += 1
            parts = [strip_comment_prefix(l) for l in lines[start : i + 1]]
            found.append((start + 1, " ".join(p for p in parts if p)))
        i += 1
    return found


def check_staged() -> list[tuple[str, int, str]]:
    diff = run_git("diff", "--cached", "-U0", "--diff-filter=ACMR", "--", *EXTENSIONS)
    missing: list[tuple[str, int, str]] = []
    current_file = ""
    current_line = 0
    in_comment_block = False
    block_start_line = 0
    block_parts: list[str] = []

    def flush_block() -> None:
        nonlocal in_comment_block, block_parts
        if block_parts:
            text = " ".join(p for p in block_parts if p)
            if not has_reason(text):
                missing.append((current_file, block_start_line, text))
        in_comment_block = False
        block_parts = []

    for line in diff.splitlines():
        if line.startswith("+++ b/"):
            flush_block()
            current_file = line[6:]
            continue
        if line.startswith("@@ "):
            flush_block()
            m = re.search(r"\+(\d+)", line)
            current_line = int(m.group(1)) if m else 0
            continue
        if not line.startswith("+") or line.startswith("+++"):
            flush_block()
            continue

        code = line[1:]
        stripped = code.strip()
        if in_comment_block:
            block_parts.append(strip_comment_prefix(stripped))
            if "*/" in stripped:
                flush_block()
        elif stripped.startswith("//"):
            if not block_parts:
                block_start_line = current_line
            block_parts.append(strip_comment_prefix(stripped))
        elif stripped.startswith("/*"):
            flush_block()
            in_comment_block = True
            block_start_line = current_line
            block_parts.append(strip_comment_prefix(stripped))
            if "*/" in stripped:
                flush_block()
        else:
            flush_block()
        current_line += 1

    flush_block()
    return missing


def check_all() -> list[tuple[str, int, str]]:
    files = [f for f in run_git("ls-files", "--", *EXTENSIONS).splitlines() if f]
    missing: list[tuple[str, int, str]] = []
    for path in files:
        try:
            with open(path, encoding="utf-8") as handle:
                source = handle.read()
        except OSError:
            continue
        for line_no, text in extract_file_comments(source):
            if not has_reason(text):
                missing.append((path, line_no, text))
    return missing


def main(argv: list[str]) -> int:
    if len(argv) != 1 or argv[0] not in ("--staged", "--all"):
        print(__doc__.strip())
        return 0 if argv and argv[0] in ("-h", "--help") else 1

    missing = check_staged() if argv[0] == "--staged" else check_all()
    if not missing:
        return 0

    width = max(len(m) for m in MARKERS) + 1
    lines = [
        "These comments have no valid reason marker (or a mirror: without a target):",
        *[f"  {path}:{line_no}  {text[:100]}" for path, line_no, text in missing],
        "",
        "Keep a comment only when it explains a non-obvious why. Delete the rest.",
        'Start kept comments with a marker, e.g. "// guard: skip unchecked pauses":',
        *[f"  {(m + ':').ljust(width)}  {desc}" for m, desc in MARKERS.items()],
    ]
    print("\n".join(lines), file=sys.stderr)
    return 1


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
