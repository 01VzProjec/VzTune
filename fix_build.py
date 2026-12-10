#!/usr/bin/env python3
# FIX_BUILD - corrige os 3 erros de compilacao do FIX_7.
#
# Como usar (no Termux, dentro da pasta do projeto VzTune):
#   python3 fix_build.py
# Ou passando a pasta do projeto:
#   python3 fix_build.py /storage/emulated/0/VzTune
#
# O script corrige os arquivos NO LUGAR, sem apagar nada do resto.
# Pode rodar de novo: se ja estiver corrigido, ele so avisa e nao mexe.
import pathlib
import re
import sys

PROFILE_REL = "VzTune/app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/ProfileOptionsSheet.kt"
ARTIST_REL = "VzTune/app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"


def find(root: pathlib.Path, rel: str) -> pathlib.Path:
    p = root / rel
    if p.exists():
        return p
    hits = list(root.rglob(pathlib.Path(rel).name))
    if hits:
        return hits[0]
    raise SystemExit(f"[ERRO] nao achei o arquivo: {rel} (rode dentro da pasta do projeto)")


def fix_profile(root: pathlib.Path) -> None:
    p = find(root, PROFILE_REL)
    t = p.read_text(encoding="utf-8")
    bad = "Modifier.padding(horizontal = 20.dp, top = 16.dp, bottom = 4.dp)"
    good = "Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)"
    if good in t:
        print("[OK] ProfileOptionsSheet.kt: padding ja corrigido")
        return
    assert bad in t, "[ERRO] padrao do padding nao achado em ProfileOptionsSheet.kt (arquivo diferente do esperado)"
    p.write_text(t.replace(bad, good), encoding="utf-8")
    print("[FIX] ProfileOptionsSheet.kt:180 - padding(horizontal + top + bottom) -> padding(start + end + top + bottom)")


def fix_artist(root: pathlib.Path) -> None:
    p = find(root, ARTIST_REL)
    t = p.read_text(encoding="utf-8")

    # --- Erro 1: lambda padrao de 3 params nao pode ser {} ---
    bad1 = "onChannelScrollSaved: (Int, Int, Int) -> Unit = {},"
    good1 = "onChannelScrollSaved: (Int, Int, Int) -> Unit = { _, _, _ -> },"
    if good1 in t:
        print("[OK] ArtistScreen.kt: lambda onChannelScrollSaved ja corrigida")
    else:
        assert bad1 in t, "[ERRO] padrao da lambda nao achado em ArtistScreen.kt"
        t = t.replace(bad1, good1)
        print("[FIX] ArtistScreen.kt:153 - lambda {} -> { _, _, _ -> }")

    # --- Erro 2: selectedChannelTab usado antes de ser declarado ---
    # A declaracao estava la embaixo (depois dos LaunchedEffect). Sobe ela
    # pra logo depois da linha do isCollapsed, antes do primeiro uso.
    decl_re = re.compile(r"^[ \t]*val selectedChannelTab = state\.selectedChannelTab[ \t]*$", re.M)
    matches = decl_re.findall(t)
    assert len(matches) == 1, f"[ERRO] esperava 1 declaracao de selectedChannelTab, achei {len(matches)}"
    lines = t.splitlines(keepends=True)
    decl_idx = next(i for i, l in enumerate(lines) if decl_re.match(l.rstrip("\n")))
    use_idx = next(i for i, l in enumerate(lines) if "LaunchedEffect(selectedChannelTab)" in l)
    if decl_idx < use_idx:
        print("[OK] ArtistScreen.kt: selectedChannelTab ja declarado antes do uso")
    else:
        decl_line = lines.pop(decl_idx)
        anchor_idx = next(i for i, l in enumerate(lines) if "val isCollapsed by rememberHeaderCollapsed(listState)" in l)
        lines.insert(anchor_idx + 1, "    val selectedChannelTab = state.selectedChannelTab\n")
        t = "".join(lines)
        print("[FIX] ArtistScreen.kt - selectedChannelTab subiu pra antes dos LaunchedEffect")
        del decl_line
    p.write_text(t, encoding="utf-8")

    # --- Verificacao final ---
    t2 = p.read_text(encoding="utf-8")
    li = t2.splitlines()
    d = next(i for i, l in enumerate(li) if "val selectedChannelTab = state.selectedChannelTab" in l)
    u = next(i for i, l in enumerate(li) if "LaunchedEffect(selectedChannelTab)" in l)
    assert d < u, "[ERRO] declaracao ainda esta depois do uso"
    assert "{ _, _, _ -> }" in t2
    print("[OK] ArtistScreen.kt verificado: declaracao antes do uso + lambda com 3 params")


def main() -> None:
    root = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path.cwd()
    print(f"Procurando arquivos em: {root}")
    fix_profile(root)
    fix_artist(root)
    print("\n3/3 corrigidos. Pode dar push e buildar de novo.")


if __name__ == "__main__":
    main()
