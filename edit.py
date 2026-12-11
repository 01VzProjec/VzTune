#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Corrige os erros restantes do FIX8 (sem depender de git).

1) ArtistScreen.kt
   - onChannelScrollSaved: (Int, Int, Int) -> Unit = {},  ->  = { _, _, _ -> },
     ({} e lambda sem parametro, nao cabe num tipo que espera 3 Int)
   - val selectedChannelTab estava declarado DEPOIS do primeiro uso (linha 173,
     usado nas linhas 159-170). O script move a declaracao pra antes do uso.

2) MediaListScreen.kt
   - Os imports MediaListArtistPickerSheet / parseMediaListArtists apontam pra
     componentes que nao existem no projeto. Em vez de apagar o picker, o
     script RECRIA o arquivo ui/components/sheets/MediaListArtistPickerSheet.kt
     com o sheet + a funcao parse. Se ele ja existir em outro pacote, o script
     so corrige o import em vez de duplicar.

Uso: python3 fix_build_f8b.py [pasta-do-projeto]
"""
import pathlib
import re
import shutil
import sys

PKG = "app/src/main/kotlin/com/vztechcore/vztune"
ARTIST_REL = f"{PKG}/ui/screens/artist/ArtistScreen.kt"
MEDIA_REL = f"{PKG}/ui/screens/medialist/MediaListScreen.kt"
PICKER_REL = f"{PKG}/ui/components/sheets/MediaListArtistPickerSheet.kt"

PICKER_FILE = """package com.vztechcore.vztune.ui.components.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Person

private val SheetContainerColor = Color(0xFF121829)

/** Separa o campo owner ("Artista A, Artista B") em nomes individuais. */
fun parseMediaListArtists(owner: String): List<String> {
    if (owner.isBlank()) return emptyList()
    return owner.split(",", ";")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}

/**
 * Picker de artista do cabecalho da playlist/album quando ha mais de um artista.
 * Mostra os nomes; o clique escolhe um e chama onPick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaListArtistPickerSheet(
    artists: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetContainerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = "Escolha o artista",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            artists.forEach { artist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(artist) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = VzIcons.Person,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = artist,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
"""


def find_root():
    cands = []
    if len(sys.argv) > 1:
        cands.append(pathlib.Path(sys.argv[1]))
    cands.append(pathlib.Path.cwd())
    cands.append(pathlib.Path("/storage/emulated/0/VzTune"))
    for c in cands:
        if (c / ARTIST_REL).exists() or (c / MEDIA_REL).exists():
            return c
    print("Nao achei o projeto. Rode assim: python3 fix_build_f8b.py /caminho/do/VzTune")
    sys.exit(1)


def backup(path):
    b = pathlib.Path(str(path) + ".bak_F8B")
    if not b.exists():
        shutil.copyfile(path, b)
    return b


def read(path):
    return pathlib.Path(path).read_text()


def write(path, text):
    pathlib.Path(path).write_text(text)


def find_definition(root, func_name):
    """Procura 'fun <nome>' em todo o projeto. Retorna (arquivo, pacote) ou None."""
    base = root / "app/src/main/kotlin"
    if not base.exists():
        return None
    for p in sorted(base.rglob("*.kt")):
        try:
            t = p.read_text(errors="ignore")
        except Exception:
            continue
        if re.search(rf"\bfun\s+{re.escape(func_name)}\s*\(", t):
            m = re.search(r"^package\s+([\w.]+)", t, re.M)
            return (p, m.group(1) if m else "?")
    return None


def fix_artist(root):
    p = root / ARTIST_REL
    if not p.exists():
        print("[artist] Arquivo nao existe. Pulei.")
        return
    t = read(p)
    changed = False

    # 1. lambda de 3 params
    old_cb = "onChannelScrollSaved: (Int, Int, Int) -> Unit = {},"
    new_cb = "onChannelScrollSaved: (Int, Int, Int) -> Unit = { _, _, _ -> },"
    if old_cb in t:
        backup(p)
        t = t.replace(old_cb, new_cb, 1)
        changed = True
        print("[artist] onChannelScrollSaved: {} -> { _, _, _ -> }")
    elif "onChannelScrollSaved" in t:
        print("[artist] onChannelScrollSaved ja esta certo (ou diferente do esperado).")
    else:
        print("[artist] Nao achei onChannelScrollSaved — arquivo diferente do esperado.")

    # 2. mover declaracao pra antes do primeiro uso
    lines = t.splitlines(keepends=True)
    decl_pat = re.compile(r"^(\s*)val selectedChannelTab = state\.selectedChannelTab\s*$")
    decl_idx = next((i for i, l in enumerate(lines) if decl_pat.match(l.rstrip("\n"))), None)
    if decl_idx is None:
        print("[artist] Nao achei 'val selectedChannelTab = ...' — nada a mover.")
    else:
        use_idx = next(
            (i for i, l in enumerate(lines)
             if i != decl_idx and "selectedChannelTab" in l
             and "val selectedChannelTab" not in l),
            None,
        )
        if use_idx is None:
            print("[artist] Nenhum uso de selectedChannelTab. Nada a mover.")
        elif use_idx > decl_idx:
            print("[artist] Declaracao ja esta antes do primeiro uso. Nada a mover.")
        else:
            backup(p)
            lines.pop(decl_idx)
            # recalcula o primeiro uso depois de remover a linha
            use_idx = next(
                (i for i, l in enumerate(lines)
                 if "selectedChannelTab" in l and "val selectedChannelTab" not in l),
                None,
            )
            indent = re.match(r"\s*", lines[use_idx]).group(0)
            lines.insert(use_idx, indent + "val selectedChannelTab = state.selectedChannelTab\n")
            t = "".join(lines)
            changed = True
            print(f"[artist] val selectedChannelTab movido pra antes do primeiro uso (linha {use_idx + 1}).")

    if changed:
        write(p, t)
    # 3. verificacao final
    t2 = read(p)
    lines2 = t2.splitlines()
    decl2 = next((i for i, l in enumerate(lines2) if decl_pat.match(l)), None)
    uses2 = [i for i, l in enumerate(lines2)
             if "selectedChannelTab" in l and "val selectedChannelTab" not in l]
    if decl2 is not None and uses2 and min(uses2) < decl2:
        print("[artist] !!! Ainda tem uso antes da declaracao. Me manda o arquivo que eu olho.")
    elif "onChannelScrollSaved: (Int, Int, Int) -> Unit = {}," in t2:
        print("[artist] !!! A lambda {} ainda esta la. Me manda o arquivo que eu olho.")
    else:
        print("[artist] OK — verificacao passou.")


def fix_medialist(root):
    p = root / MEDIA_REL
    if not p.exists():
        print("[medialist] Arquivo nao existe. Pulei.")
        return
    t = read(p)

    picker_def = find_definition(root, "MediaListArtistPickerSheet")
    parse_def = find_definition(root, "parseMediaListArtists")

    picker_in_sheets = picker_def and str(picker_def[0]).replace("\\", "/").endswith("/" + PICKER_REL.split("/")[-1])
    parse_in_sheets = parse_def and str(parse_def[0]).replace("\\", "/").endswith("/" + PICKER_REL.split("/")[-1])

    if picker_def is None and parse_def is None:
        # caso normal: nenhum dos dois existe -> cria o arquivo em sheets.
        # Os imports que ja estao no MediaListScreen passam a valer.
        dest = root / PICKER_REL
        if dest.exists():
            print(f"[medialist] {PICKER_REL} ja existe (mas a busca nao achou a funcao?). Vou conferir o conteudo.")
        else:
            dest.parent.mkdir(parents=True, exist_ok=True)
            write(dest, PICKER_FILE)
            print(f"[medialist] Criado {PICKER_REL} com o sheet + parseMediaListArtists.")
        print("[medialist] Imports do MediaListScreen mantidos (agora resolvem). OK.")
        return

    # algum dos dois ja existe em outro lugar -> corrige import, nao duplica
    changed = False
    for name, definition in [("MediaListArtistPickerSheet", picker_def),
                             ("parseMediaListArtists", parse_def)]:
        old_import = f"import com.vztechcore.vztune.ui.components.sheets.{name}"
        if definition is None:
            # so este falta e o outro existe em outro pacote: cria arquivo so com ele
            if name == "MediaListArtistPickerSheet":
                dest = root / PICKER_REL
                if not dest.exists():
                    write(dest, PICKER_FILE)
                    print(f"[medialist] Criado {PICKER_REL} (parse ja existia em outro lugar).")
            else:
                print("[medialist] parseMediaListArtists nao existe em lugar nenhum e o picker existe.")
                print("            Adiciona a funcao parse no mesmo arquivo do picker, ou me manda o arquivo.")
            continue
        if name == "MediaListArtistPickerSheet" and picker_in_sheets:
            continue
        if name == "parseMediaListArtists" and parse_in_sheets:
            continue
        # existe em outro pacote -> aponta o import pra la
        new_import = f"import {definition[1]}.{name}"
        if old_import in t:
            backup(p)
            t = t.replace(old_import, new_import, 1)
            changed = True
            print(f"[medialist] Import de {name} corrigido pra {definition[1]} (arquivo: {definition[0].name}).")
        else:
            print(f"[medialist] {name} existe em {definition[1]}, mas nao achei o import velho no MediaListScreen.")
    if changed:
        write(p, t)
    print("[medialist] OK.")


def main():
    root = find_root()
    print("Projeto:", root)
    print()
    print("== 1. ArtistScreen ==")
    fix_artist(root)
    print()
    print("== 2. MediaListScreen ==")
    fix_medialist(root)
    print()
    print("== FIM ==")
    print("Commita, da push e ve o CI. Se aparecer erro novo, cola o log aqui.")
    print("Backups .bak_F8B criados ao lado de cada arquivo alterado.")


if __name__ == "__main__":
    main()
