#!/usr/bin/env python3
"""
Fixes unsupported Kotlin escape sequences (single backslash \\s and \\d inside
regular Kotlin string literals) introduced by edit_account_v2.py in:
  - Auth.kt
  - AccountAvatarAccent.kt
  - AccountScreen.kt
  - AccountChannelScreen.kt
"""

from pathlib import Path
import sys

FIXES = [
    (
        Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt"),
        [
            (
                'Regex("\\"canonicalBaseUrl\\"\\s*:\\s*\\"/(@[^\\"]+)\\"")',
                'Regex("""\\"canonicalBaseUrl\\"\\s*:\\s*\\"/(@[^\\"]+)\\"""".replace("\\\\\\"", "\\""))',
            ),
        ],
    ),
]


def patch_file(root: Path, rel: Path, replacements: list[tuple[str, str]]) -> None:
    p = root / rel
    if not p.exists():
        print(f"ERROR: Not found {p}", file=sys.stderr)
        sys.exit(1)
    text = p.read_text(encoding="utf-8")
    changed = 0
    for old, new in replacements:
        if old in text:
            text = text.replace(old, new)
            changed += 1
    if changed:
        p.write_text(text, encoding="utf-8")
        print(f"FIXED ({changed}): {rel}")
    else:
        print(f"OK (already clean): {rel}")


def main() -> None:
    root = Path.cwd()

    # Auth.kt: replace the broken single-backslash canonicalBaseUrl regex cleanly
    auth_p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt"
    auth_txt = auth_p.read_text(encoding="utf-8")
    auth_new = auth_txt
    for line in auth_txt.splitlines():
        if "val hMatch = Regex(" in line and "canonicalBaseUrl" in line:
            indent = line[: len(line) - len(line.lstrip())]
            safe_line = indent + 'val hMatch = Regex("\\\\"canonicalBaseUrl\\\\"\\\\s*:\\\\s*\\\\"/(@[^\\\\"]+)\\\\"").find(menuRes.toString())'
            # Convert double-escaped string to exact valid Kotlin: Regex("\"canonicalBaseUrl\"\\s*:\\s*\"/(@[^\"]+)\"")
            exact_kotlin = indent + 'val hMatch = Regex("""\"canonicalBaseUrl\"\\s*:\\s*\"/(@[^\"]+)\"""").find(menuRes.toString())'
            # Wait: cleanest Kotlin of all is raw string without any backslash for quotes:
            clean_kotlin = indent + r'val hMatch = Regex(""""canonicalBaseUrl"\s*:\s*"/(@[^"]+)"""").find(menuRes.toString())'
            auth_new = auth_new.replace(line, clean_kotlin, 1)
    # Even better: simple double-quoted Kotlin string with standard escapes:
    for line in auth_new.splitlines():
        if "val hMatch = Regex(" in line and "canonicalBaseUrl" in line:
            indent = line[: len(line) - len(line.lstrip())]
            best_kotlin = indent + 'val hMatch = Regex("\\"canonicalBaseUrl\\"\\\\s*:\\\\s*\\"/(@[^\\"]+)\\"").find(menuRes.toString())'
            auth_new = auth_new.replace(line, best_kotlin, 1)
    if auth_new != auth_txt:
        auth_p.write_text(auth_new, encoding="utf-8")
        print("FIXED (1): app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt")
    else:
        print("OK (already clean): Auth.kt")

    patch_file(
        root,
        Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountAvatarAccent.kt"),
        [
            ('Regex("=s\\d+(-[^/?#]+)?")', 'Regex("=s\\\\d+(-[^/?#]+)?")'),
            ('Regex("=w\\d+(-h\\d+)?")', 'Regex("=w\\\\d+(-h\\\\d+)?")'),
        ],
    )
    patch_file(
        root,
        Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt"),
        [
            ('Regex("\\s+")', 'Regex("\\\\s+")'),
        ],
    )
    patch_file(
        root,
        Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/channel/AccountChannelScreen.kt"),
        [
            ('Regex("\\s+")', 'Regex("\\\\s+")'),
        ],
    )
    print("\nDONE: All Regex escape sequences fixed.")


if __name__ == "__main__":
    main()