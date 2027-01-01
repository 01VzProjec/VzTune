#!/usr/bin/env python3
"""
VzTune repository cleanup script:
1. Removes temporary debuglog/ folder and cleans VzDebugLog / DebugLogScreen references
   from Auth.kt and AppNavHost.kt.
2. Deletes leftover .bak files (AppNavHost.kt.bak, SearchViewModel.kt.bak).
3. Renames typo filenames:
   - FallowedArtist.kt -> FollowedArtist.kt
   - YTMusicThubnailUtils.kt -> YTMusicThumbnailUtils.kt
4. Strips ALL Kotlin comments (// and /* ... */, including nested block comments)
   safely using a string/char/raw-string-aware lexer across every .kt file.
5. Adds the standard GPL-3.0-or-later copyright header to every .kt file.
"""

from pathlib import Path
import re
import shutil

GPL_HEADER = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
"""

SKIP_DIRS = {".git", ".gradle", "build", ".idea", "node_modules"}

FILES_TO_DELETE = [
    Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/debuglog/VzDebugLog.kt"),
    Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/debuglog/DebugLogScreen.kt"),
    Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt.bak"),
    Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchViewModel.kt.bak"),
]

DIRS_TO_REMOVE_IF_EMPTY = [
    Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/debuglog"),
]

RENAMES = [
    (
        Path("data/src/main/kotlin/com/vztechcore/vztune/data/prefs/models/FallowedArtist.kt"),
        Path("data/src/main/kotlin/com/vztechcore/vztune/data/prefs/models/FollowedArtist.kt"),
    ),
    (
        Path("data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicThubnailUtils.kt"),
        Path("data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicThumbnailUtils.kt"),
    ),
]


def strip_kotlin_comments(src: str) -> str:
    """
    String-, raw-string-, and char-literal-aware Kotlin comment stripper.
    Handles:
      - Line comments: // ...
      - Nested block comments: /* ... /* ... */ ... */
      - Normal strings: "..." with \\ escapes
      - Triple-quoted raw strings: \"\"\"...\"\"\" (no backslash escaping, allows nested quotes)
      - Char literals: '...' with \\ escapes
    """
    out = []
    i = 0
    n = len(src)

    while i < n:
        c = src[i]
        nxt = src[i + 1] if i + 1 < n else ""

        # Triple-quoted raw string
        if c == '"' and src[i : i + 3] == '"""':
            out.append('"""')
            i += 3
            while i < n:
                if src[i : i + 3] == '"""':
                    # Consume extra quotes if there are 4+ consecutive quotes at end
                    j = i
                    while j < n and src[j] == '"':
                        j += 1
                    out.append(src[i:j])
                    i = j
                    break
                out.append(src[i])
                i += 1
            continue

        # Normal double-quoted string
        if c == '"':
            out.append(c)
            i += 1
            while i < n:
                ch = src[i]
                out.append(ch)
                if ch == "\\" and i + 1 < n:
                    out.append(src[i + 1])
                    i += 2
                    continue
                if ch == '"':
                    i += 1
                    break
                i += 1
            continue

        # Char literal
        if c == "'":
            out.append(c)
            i += 1
            while i < n:
                ch = src[i]
                out.append(ch)
                if ch == "\\" and i + 1 < n:
                    out.append(src[i + 1])
                    i += 2
                    continue
                if ch == "'":
                    i += 1
                    break
                i += 1
            continue

        # Line comment //
        if c == "/" and nxt == "/":
            i += 2
            while i < n and src[i] != "\n":
                i += 1
            continue

        # Block comment /* ... */ (supports Kotlin nesting)
        if c == "/" and nxt == "*":
            depth = 1
            i += 2
            has_newline = False
            while i < n and depth > 0:
                if src[i] == "/" and i + 1 < n and src[i + 1] == "*":
                    depth += 1
                    i += 2
                elif src[i] == "*" and i + 1 < n and src[i + 1] == "/":
                    depth -= 1
                    i += 2
                else:
                    if src[i] == "\n":
                        has_newline = True
                    i += 1
            if has_newline:
                out.append("\n")
            continue

        out.append(c)
        i += 1

    text = "".join(out)
    # Trim trailing whitespace on each line
    lines = [line.rstrip(" \t") for line in text.replace("\r\n", "\n").split("\n")]
    # Collapse 2+ consecutive blank lines into at most 1 blank line
    cleaned = []
    blank_count = 0
    for line in lines:
        if line == "":
            blank_count += 1
            if blank_count <= 1:
                cleaned.append("")
        else:
            blank_count = 0
            cleaned.append(line)

    body = "\n".join(cleaned).strip("\n")
    return body


def clean_app_nav_host(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    if not p.exists():
        return
    text = p.read_text(encoding="utf-8")
    target = "com.vztechcore.vztune.ui.screens.debuglog.DebugLogScreen()"
    if target in text:
        text = text.replace(target, "Box(Modifier.fillMaxSize())")
        p.write_text(text, encoding="utf-8")
        print(f"CLEANED: {p.relative_to(root)} (removed DebugLogScreen)")


def clean_auth_kt(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt"
    if not p.exists():
        return
    text = p.read_text(encoding="utf-8")
    original = text

    # Remove the 6-line banner debuglog block
    banner_block = re.compile(
        r"\s*val lvl = if \(foundBanner != null\) com\.vztechcore\.vztune\.ui\.screens\.debuglog\.DebugLevel\.SUCCESS.*?com\.vztechcore\.vztune\.ui\.screens\.debuglog\.VzDebugLog\.warn\([^\n]+\)\s*\}",
        re.DOTALL,
    )
    text = banner_block.sub("", text)

    # Remove remaining single-line VzDebugLog calls (including if/else wrappers)
    out_lines = []
    for line in text.splitlines():
        if "com.vztechcore.vztune.ui.screens.debuglog." in line:
            continue
        out_lines.append(line)
    text = "\n".join(out_lines) + "\n"

    if text != original:
        p.write_text(text, encoding="utf-8")
        print(f"CLEANED: {p.relative_to(root)} (removed VzDebugLog calls)")


def main() -> None:
    root = Path.cwd()
    print(f"Running cleanup in: {root}")

    # 1. Remove debuglog files and .bak files
    deleted = 0
    for rel in FILES_TO_DELETE:
        p = root / rel
        if p.exists():
            p.unlink()
            deleted += 1
            print(f"DELETED: {rel}")

    # Clean debuglog references before deleting dir
    clean_app_nav_host(root)
    clean_auth_kt(root)

    for rel in DIRS_TO_REMOVE_IF_EMPTY:
        d = root / rel
        if d.exists() and d.is_dir():
            shutil.rmtree(d)
            print(f"REMOVED DIR: {rel}")

    # 2. Rename typo files
    renamed = 0
    for old_rel, new_rel in RENAMES:
        old_p = root / old_rel
        new_p = root / new_rel
        if old_p.exists() and not new_p.exists():
            old_p.rename(new_p)
            renamed += 1
            print(f"RENAMED: {old_rel} -> {new_rel}")
        elif old_p.exists() and new_p.exists():
            print(f"SKIP RENAME (target exists): {new_rel}")

    # 3. Strip all comments and enforce GPL header on every .kt file
    kt_count = 0
    for kt in sorted(root.rglob("*.kt")):
        if any(part in SKIP_DIRS for part in kt.parts):
            continue
        src = kt.read_text(encoding="utf-8", errors="replace")
        body = strip_kotlin_comments(src)
        new_src = GPL_HEADER + "\n" + body + "\n" if body else GPL_HEADER
        if new_src != src:
            kt.write_text(new_src, encoding="utf-8")
        kt_count += 1

    print(f"\nDONE: deleted={deleted}, renamed={renamed}, kotlin_files_processed={kt_count}")


if __name__ == "__main__":
    main()