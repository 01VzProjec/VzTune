#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit.py - LIMPEZA COMPLETA VzTune em 1 atualizacao so
Uso na raiz do projeto:
  python3 edit.py --dry   -> so mostra o que seria apagado, nao apaga nada
  python3 edit.py         -> apaga de verdade + atualiza .gitignore + mantem fix do Shorts

O que faz:
  1. Apaga todos os .bak, .bak_edit, .broken, .broken2 do projeto
  2. Atualiza .gitignore para esses arquivos nunca mais voltarem pro Git
  3. Mantem o fix antigo do ShortsViewModel (pickStream com cached nullable)
  4. Nao apaga NENHUM arquivo .kt real, nao apaga keystore, nao mexe em codigo

Seguranca:
  - So apaga arquivo com final .bak, .bak_edit, .broken, .broken2
  - Pula pasta .git, build, .gradle
  - Se nao achar o arquivo, so avisa e continua
  - Se o .gitignore ja tiver o bloco, nao duplica
"""

import os
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

# Lista exata que veio do dump de 28/11/2026
EXPLICIT_FILES = [
    ".acside/editor/openedFiles.json.bak",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/ChannelCards.kt.bak_edit",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/TrackMenuViewModel.kt.bak",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt.bak_edit",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistUiState.kt.bak_edit",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistViewModel.kt.bak_edit",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt.broken",
    "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt.broken2",
    "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubePlaylistParser.kt.bak_edit",
    "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt.bak_edit",
    "edit.py.bak",
]

SUFFIXES = (".bak", ".bak_edit", ".broken", ".broken2", ".orig")
SKIP_DIRS = {".git", "build", ".gradle", ".idea", ".cxx", ".externalNativeBuild"}

GITIGNORE_BLOCK = """
# ---------- Backups de edit.py / quebras - NUNCA commitar ----------
*.bak
*.bak_edit
*.broken
*.broken2
*.orig
edit.py.bak
.acside/
"""

# Fix antigo que ja estava no edit.py anterior - nao pode perder
SHORTS_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
SHORTS_OLD = "selectedQuality = pickStream(cached.streams, _state.value.qualityMode)?.qualityLabel,"
SHORTS_NEW = "selectedQuality = pickStream(cached?.streams.orEmpty(), _state.value.qualityMode)?.qualityLabel,"


def is_backup_file(name):
    low = name.lower()
    for suf in SUFFIXES:
        if low.endswith(suf):
            return True
    return False


def main():
    print("=== VzTune - Limpeza completa ===")
    if DRY:
        print("MODO DRY-RUN: nao vou apagar nada, so mostrar")
    print("")

    removed = []
    not_found = []
    kept = []

    # 1. Apaga lista exata
    print("[1/3] Apagando arquivos .bak / .broken da lista exata...")
    for rel in EXPLICIT_FILES:
        # Nunca apagar o proprio edit.py
        if rel == "edit.py":
            continue
        path = os.path.join(ROOT, rel)
        if os.path.exists(path):
            if not DRY:
                try:
                    os.remove(path)
                    removed.append(rel)
                    print("OK - Removido: " + rel)
                except Exception as e:
                    kept.append(rel)
                    print("AVISO - Nao consegui apagar " + rel + " : " + str(e))
            else:
                removed.append(rel)
                print("DRY - Apagaria: " + rel)
        else:
            not_found.append(rel)
            print("AVISO - Nao achei (ja foi apagado?): " + rel)

    # 2. Varredura geral - pega qualquer outro .bak / .broken que sobrou
    print("")
    print("[2/3] Varrendo projeto por outros .bak / .broken esquecidos...")
    found_extra = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        # Pula pastas de build e .git
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for fname in filenames:
            if is_backup_file(fname):
                full = os.path.join(dirpath, fname)
                rel = os.path.relpath(full, ROOT)
                # Evita duplicar o que ja foi tratado
                if rel in EXPLICIT_FILES:
                    continue
                # Nunca apagar o proprio edit.py
                if rel == "edit.py":
                    continue
                found_extra.append(rel)
                if not DRY:
                    try:
                        os.remove(full)
                        removed.append(rel)
                        print("OK - Removido (varredura): " + rel)
                    except Exception as e:
                        print("AVISO - Nao consegui apagar " + rel + " : " + str(e))
                else:
                    removed.append(rel)
                    print("DRY - Apagaria (varredura): " + rel)
    if not found_extra:
        print("Nenhum arquivo extra achado na varredura, tudo limpo.")

    # 3. Atualiza .gitignore
    print("")
    print("[3/3] Atualizando .gitignore...")
    gitignore_path = os.path.join(ROOT, ".gitignore")
    if os.path.exists(gitignore_path):
        content = open(gitignore_path, encoding="utf-8").read()
        if "*.bak_edit" in content and "*.broken" in content:
            print("OK - .gitignore ja tem o bloco de backups, nao dupliquei")
        else:
            if not DRY:
                with open(gitignore_path, "a", encoding="utf-8", newline="\n") as f:
                    f.write(GITIGNORE_BLOCK)
                print("OK - .gitignore atualizado com bloco de backups")
            else:
                print("DRY - Atualizaria .gitignore com bloco de backups")
    else:
        print("AVISO - Nao achei .gitignore, pulando essa parte")

    # 4. Mantem fix do ShortsViewModel
    print("")
    print("[4/4] Checando fix do ShortsViewModel (pickStream)...")
    shorts_path = os.path.join(ROOT, SHORTS_REL)
    if os.path.exists(shorts_path):
        s = open(shorts_path, encoding="utf-8").read()
        if SHORTS_NEW in s:
            print("OK - Fix do Shorts ja aplicado, nao mexi")
        elif s.count(SHORTS_OLD) == 1:
            if not DRY:
                open(shorts_path, "w", encoding="utf-8", newline="\n").write(s.replace(SHORTS_OLD, SHORTS_NEW))
                print("OK - Fix do Shorts aplicado: " + SHORTS_REL)
            else:
                print("DRY - Aplicaria fix do Shorts: " + SHORTS_REL)
        else:
            print("AVISO - Trecho do Shorts achado " + str(s.count(SHORTS_OLD)) + "x (esperado 1), nao mexi pra nao quebrar")
    else:
        print("AVISO - Nao achei " + SHORTS_REL + ", pulando fix do Shorts")

    print("")
    print("=== RESUMO ===")
    print("Removidos / que seriam removidos: " + str(len(removed)))
    print("Nao achados (ja limpos): " + str(len(not_found)))
    if DRY:
        print("Isso foi DRY-RUN. Roda sem --dry pra apagar de verdade: python3 edit.py")
    else:
        print("Limpeza pronta. Roda: git status  pra ver o que mudou, depois builda pra confirmar.")
        print("Nao apaguei nenhum .kt real, nenhum keystore, nenhum codigo.")
    print("Fim.")


if __name__ == "__main__":
    main()
