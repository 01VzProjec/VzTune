#!/usr/bin/env python3
"""
Fix: Move `var isHolding2x by remember { mutableStateOf(false) }` above
DisposableEffect(context) in ShortsScreen.kt so it's in scope inside onDispose.

Run from the VzTune repository root:
    python3 fix_holding2x_order.py
"""
from __future__ import annotations

import sys
from pathlib import Path


def main() -> int:
    root = Path.cwd()
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
    if not p.exists():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    orig = p.read_text(encoding="utf-8")
    decl = "    var isHolding2x by remember { mutableStateOf(false) }\n"
    anchor = "    val context = LocalContext.current\n    DisposableEffect(context) {"

    # Already moved above DisposableEffect?
    if decl in orig and orig.index(decl) < orig.index("DisposableEffect(context)"):
        print("Status: já estava corrigido (0 alterações).")
        return 0

    if orig.count(decl) != 1 or orig.count(anchor) != 1:
        print("ERRO: Trecho inesperado em ShortsScreen.kt.", file=sys.stderr)
        return 1

    txt = orig.replace(decl, "", 1)
    txt = txt.replace(anchor, decl + anchor, 1)
    p.write_text(txt, encoding="utf-8")
    print("OK: `isHolding2x` movido para cima de DisposableEffect(context) em ShortsScreen.kt.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())