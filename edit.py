#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-12.py - FIX Conflicting import Page

Causa: YouTubeRepository.kt ja tinha na linha 15:
  import org.schabi.newpipe.extractor.Page
O edit-11.py adicionou de novo no fim dos imports:
  import org.schabi.newpipe.extractor.Page
Kotlin nao aceita 2 imports com mesmo nome, mesmo sendo a mesma classe:
  e: Conflicting import: imported name 'Page' is ambiguous.

Fix: mantem SO o primeiro, apaga todos os outros duplicados.
Tambem limpa qualquer outro import duplicado exato, pra nao voltar a falhar.
Idempotente: se ja ta com 1 so, nao muda nada.
Uso: python3 edit-12.py --dry / python3 edit-12.py
"""
import os, sys
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv
REL = "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt"
p = os.path.join(ROOT, REL)
if not os.path.exists(p):
    print("ERRO: nao achei " + REL)
    sys.exit(1)
txt = open(p, encoding="utf-8").read()
orig = txt
lines = txt.splitlines()
seen = {}
out = []
removed = 0
for line in lines:
    s = line.strip()
    if s.startswith("import "):
        if s in seen:
            print(f"REMOVENDO duplicado: {s} (primeira vez na linha {seen[s]})")
            removed += 1
            continue
        seen[s] = len(out) + 1
    out.append(line)
txt2 = "\n".join(out) + ("\n" if txt.endswith("\n") else "")
if removed == 0:
    print("OK - nenhum import duplicado, nada pra fazer")
else:
    print(f"OK - removidos {removed} import(s) duplicado(s)")
    if DRY:
        print("DRY - nao gravei")
    else:
        open(p, "w", encoding="utf-8", newline="\n").write(txt2)
        print("GRAVADO: " + REL)
        # Confere
        final = open(p, encoding="utf-8").read()
        print(f"Agora tem {final.count('import org.schabi.newpipe.extractor.Page')}x import Page (tem que ser 1)")
        print(f"Tem {final.count('import org.schabi.newpipe.extractor.comments.CommentsInfoItem')}x import CommentsInfoItem (tem que ser 1)")
print("=== FIM edit-12.py ===")
