#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-13.py - FIX Unresolved reference 'VzComment' em ShortsScreen.kt:405

Causa: edit-11.py tinha:
  if "VzComment" not in txt:
      adiciona import VzComment
Mas ShortsScreen.kt JA tinha "VzCommentsSheet" no texto, e "VzCommentsSheet"
contem "VzComment" como substring. Entao o if falhava, o import nunca era
adicionado, mas o codigo novo usava VzComment(...) na linha do VzCommentsSheet:
  comments = state.comments.map { VzComment(...) }
-> Unresolved reference 'VzComment'.

Fix: verifica pelo import EXATO, nao pelo substring. Se nao tiver a linha
  import com.vztechcore.vztune.ui.components.text.VzComment
insere logo depois do import VzCommentsSheet. Se ja tiver, nao duplica.
Idempotente.
Uso: python3 edit-13.py --dry / python3 edit-13.py
"""
import os, sys
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv
REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
IMPORT_VZCOMMENT = "import com.vztechcore.vztune.ui.components.text.VzComment"
IMPORT_SHEET = "import com.vztechcore.vztune.ui.components.text.VzCommentsSheet"
p = os.path.join(ROOT, REL)
if not os.path.exists(p):
    print("ERRO: nao achei " + REL)
    sys.exit(1)
txt = open(p, encoding="utf-8").read()
if (IMPORT_VZCOMMENT + "\n") in txt or (IMPORT_VZCOMMENT + "\r") in txt:  # com \n: VzCommentsSheet comeca com VzComment, sem ele o check falha
    print("OK - import VzComment ja existe, nada pra fazer")
else:
    if IMPORT_SHEET in txt:
        txt = txt.replace(IMPORT_SHEET + "\n", IMPORT_SHEET + "\n" + IMPORT_VZCOMMENT + "\n", 1)
        print("OK - import VzComment adicionado depois de VzCommentsSheet")
    elif "import com.vztechcore.vztune.ui.components.text." in txt:
        # Fallback: depois do ultimo import desse pacote
        lines = txt.splitlines()
        last = -1
        for i, l in enumerate(lines):
            if l.startswith("import com.vztechcore.vztune.ui.components.text."):
                last = i
        lines.insert(last + 1, IMPORT_VZCOMMENT)
        txt = "\n".join(lines) + ("\n" if txt.endswith("\n") else "")
        print("OK - import VzComment adicionado depois do ultimo import text.*")
    else:
        # Ultimo fallback: depois da linha package
        txt = txt.replace("package com.vztechcore.vztune.ui.screens.shorts\n", "package com.vztechcore.vztune.ui.screens.shorts\n\n" + IMPORT_VZCOMMENT + "\n", 1)
        print("OK - import VzComment adicionado depois do package")
    if DRY:
        print("DRY - nao gravei")
    else:
        open(p, "w", encoding="utf-8", newline="\n").write(txt)
        print("GRAVADO: " + REL)
    # Confere
    final = open(p, encoding="utf-8").read() if not DRY else txt
    cnt = final.count(IMPORT_VZCOMMENT + chr(10))
    print("Agora tem " + str(cnt) + "x import VzComment (tem que ser 1)")
    print(f"Uso VzComment(...) presente: {'VzComment(it.id' in final}")
print("=== FIM edit-13.py ===")
