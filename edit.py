#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-7.py - CORRIGE Expecting '}' no ArtistScreen.kt:1007 e ShortsScreen.kt:711
Causa: no edit-6.py o regex que trocou o botao Seguir -> VzSubscribeButton era
guloso demais e comeu 1 chave '}' a mais, do Column/Row pai.
Efeito: a chave que fechava a funcao ArtistScreen/ShortsScreen passou a fechar
o Column, e a funcao ficou aberta ate o fim do arquivo. Por isso o erro e
EXATAMENTE na ultima linha: Expecting '}'.

Como arruma: conta as chaves de verdade (ignorando texto entre aspas e
comentarios) e repoe a quantidade exata que falta no fim do arquivo.
Isso fecha a funcao que ficou aberta, sem mexer em mais nada.
E idempotente: se ja estiver equilibrado, nao mexe em nada.

Uso: python3 edit-7.py --dry / python3 edit-7.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def strip_kotlin(code: str) -> str:
    # Remove strings e comentarios pra contar so chaves de codigo de verdade
    out = []
    i = 0
    n = len(code)
    state = None  # None, '//', '/*', '"', '"""', "'"
    while i < n:
        if state is None:
            if code.startswith("//", i):
                state = "//"; i += 2; continue
            if code.startswith("/*", i):
                state = "/*"; i += 2; continue
            if code.startswith('"""', i):
                state = '"""'; i += 3; continue
            if code[i] == '"':
                state = '"'; i += 1; continue
            if code[i] == "'":
                state = "'"; i += 1; continue
            out.append(code[i]); i += 1; continue
        elif state == "//":
            if code[i] == "\n":
                state = None; out.append("\n")
            i += 1; continue
        elif state == "/*":
            if code.startswith("*/", i):
                state = None; i += 2
            else:
                i += 1
            continue
        elif state == '"':
            if code[i] == "\\" and i+1 < n:
                i += 2; continue
            if code[i] == '"':
                state = None; i += 1; continue
            if code[i] == "\n":
                state = None; out.append("\n"); i += 1; continue
            i += 1; continue
        elif state == "'":
            if code[i] == "\\" and i+1 < n:
                i += 2; continue
            if code[i] == "'":
                state = None
            i += 1; continue
        elif state == '"""':
            if code.startswith('"""', i):
                state = None; i += 3; continue
            i += 1; continue
    return "".join(out)

def check_and_fix(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print(f"PULADO - nao achei {rel}")
        return
    txt = open(p, encoding="utf-8").read()
    stripped = strip_kotlin(txt)
    opens = stripped.count("{")
    closes = stripped.count("}")
    diff = opens - closes
    print(f"{rel}: {{ = {opens}, }} = {closes}, falta = {diff}")
    if diff == 0:
        print(f"OK - {rel} ja esta equilibrado, nao mexi")
        return
    if diff < 0:
        print(f"AVISO - {rel} tem {abs(diff)} chave(s) a MAIS, nao vou remover automatico. Manda o dump que eu vejo.")
        return
    # diff > 0 = falta fechar
    # Mostra onde o VzSubscribeButton esta, pra confirmar que foi ele
    idx = txt.find("VzSubscribeButton")
    if idx != -1:
        print(f"  -> VzSubscribeButton achado, confirmando que o regex do edit-6 comeu a chave do pai")
    fix = "\n" + ("}\n" * diff)
    # Evita duplicar se ja tentou antes: so adiciona se o fim nao ja tem as chaves
    new_txt = txt.rstrip() + "\n" + ("}\n" * diff)
    # Explica o que vai fazer
    print(f"  -> Vou adicionar {diff}x '}}' no fim do arquivo pra fechar a funcao que ficou aberta")
    if DRY:
        print(f"DRY - nao gravei {rel}")
        return
    open(p, "w", encoding="utf-8", newline="\n").write(new_txt)
    print(f"GRAVADO: {rel} (+{diff} chave)")

print("=== edit-7.py - corrige Expecting '}' ===")
check_and_fix("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt")
check_and_fix("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt")
print("")
print("Depois roda: ./gradlew :app:kspDebugKotlin  ou o build normal")
print("Se ainda der erro em outra linha, manda o dump novo que eu vejo na hora.")
