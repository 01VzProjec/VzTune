#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Corrige o build quebrado pelo VzTune FIX8.

O que ele faz:
  1. Corrige o bug REAL do FIX8 em MediaListOptionsSheet.kt (linha 114):
     originalTrackCount e Int? (nao Int) -> `it > 0` dentro do takeIf quebra.
     Vira `?.takeIf`.
  2. Detecta se ArtistScreen.kt e MediaListScreen.kt ainda sao as versoes VELHAS
     que o ZIP do FIX8 colocou por cima das suas NOVAS (e o que quebrou o build).
     Se estiverem modificadas em relacao ao ultimo commit, pergunta se pode
     restaurar via git e, depois, reaplica SO as 2 edicoes pequenas do FIX8
     (avatar no card + onOpenChannel) em cima das suas versoes novas.
  3. Confere se a chamada do MediaListOptionsSheet no seu MediaListScreen bate
     com a assinatura do sheet novo. Se nao bater, avisa exatamente o que falta
     (ai voce me manda o trecho que eu ajusto o sheet).

Uso: python3 fix_build_f8.py [pasta-do-projeto]
  Sem argumento: usa a pasta atual, ou /storage/emulated/0/VzTune.
"""
import pathlib
import re
import shutil
import subprocess
import sys

PKG = "app/src/main/kotlin/com/vztechcore/vztune"
SHEET_REL = f"{PKG}/ui/components/sheets/MediaListOptionsSheet.kt"
ARTIST_REL = f"{PKG}/ui/screens/artist/ArtistScreen.kt"
MEDIA_REL = f"{PKG}/ui/screens/medialist/MediaListScreen.kt"

OLD_MARKERS = {
    ARTIST_REL: "state.selectedChannelTab",   # so existia no ArtistScreen VELHO do dump
    MEDIA_REL: "parseMediaListArtists",        # so existia no MediaListScreen VELHO do dump
}


def ask(msg):
    try:
        return input(msg).strip().lower() in ("s", "sim", "y", "yes")
    except (EOFError, KeyboardInterrupt):
        return False


def find_root():
    cands = []
    if len(sys.argv) > 1:
        cands.append(pathlib.Path(sys.argv[1]))
    cands.append(pathlib.Path.cwd())
    cands.append(pathlib.Path("/storage/emulated/0/VzTune"))
    for c in cands:
        if (c / SHEET_REL).exists():
            return c
    print("Nao achei o projeto. Rode assim: python3 fix_build_f8.py /caminho/do/VzTune")
    print("  (a pasta tem que conter app/src/main/kotlin/.../MediaListOptionsSheet.kt)")
    sys.exit(1)


def backup(path):
    b = pathlib.Path(str(path) + ".bak_FIX8")
    if not b.exists():
        shutil.copyfile(path, b)
    return b


def read(path):
    return pathlib.Path(path).read_text()


def write(path, text):
    pathlib.Path(path).write_text(text)


def find_call_end(text, start):
    """Indice do ')' que fecha a chamada que comeca em start (start = indice do '(').
    Ignora parens dentro de strings."""
    depth = 0
    i = start
    in_str = False
    esc = False
    while i < len(text):
        ch = text[i]
        if in_str:
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == '"':
                in_str = False
        else:
            if ch == '"':
                in_str = True
            elif ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
                if depth == 0:
                    return i
        i += 1
    return -1


def split_top_commas(s):
    parts, depth, cur = [], 0, ""
    in_str, esc = False, False
    for ch in s:
        if in_str:
            cur += ch
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == '"':
                in_str = False
            continue
        if ch == '"':
            in_str = True
            cur += ch
        elif ch in "({[":
            depth += 1
            cur += ch
        elif ch in ")}]":
            depth -= 1
            cur += ch
        elif ch == "," and depth == 0:
            parts.append(cur)
            cur = ""
        else:
            cur += ch
    if cur.strip():
        parts.append(cur)
    return parts


def arg_name(arg):
    """Nome do argumento nomeado ('onX = ...' -> 'onX'), ou None se posicional."""
    m = re.match(r"\s*([A-Za-z_][A-Za-z0-9_]*)\s*=", arg)
    return m.group(1) if m else None


# ---------------------------------------------------------------- 1. sheet
def fix_sheet(root):
    p = root / SHEET_REL
    t = read(p)
    old = "state.originalTrackCount.takeIf { it > 0 }"
    new = "state.originalTrackCount?.takeIf { it > 0 }"
    if new in t:
        print("[sheet] Ja corrigido (?.takeIf). Nada a fazer.")
        return True
    if old not in t:
        print("[sheet] ATENCAO: nao achei a linha com o bug. Seu MediaListOptionsSheet.kt")
        print("        pode nao ser o do FIX8. Nada foi alterado nele.")
        return False
    backup(p)
    write(p, t.replace(old, new, 1))
    print("[sheet] Corrigido: originalTrackCount.takeIf -> originalTrackCount?.takeIf")
    return True


def sheet_params(root):
    """(nomes dos params, {nome: tem_default}) do MediaListOptionsSheet novo."""
    t = read(root / SHEET_REL)
    i = t.find("fun MediaListOptionsSheet(")
    open_paren = t.find("(", i)
    end = find_call_end(t, open_paren)
    inner = t[open_paren + 1:end]
    params = {}
    for arg in split_top_commas(inner):
        # params do sheet sao "nome: Tipo = default" (com ':'), nao "nome = ..."
        m = re.match(r"\s*([A-Za-z_][A-Za-z0-9_]*)\s*:", arg)
        if not m:
            continue
        name = m.group(1)
        colon = arg.find(":")
        has_default = "=" in arg[colon:] if colon >= 0 else False
        params[name] = has_default
    return params


# ---------------------------------------------------------------- 2. git
def git_modified(root, rel):
    if not shutil.which("git"):
        return None  # sem git
    try:
        r = subprocess.run(["git", "rev-parse", "--is-inside-work-tree"],
                           cwd=root, capture_output=True, text=True)
        if r.returncode != 0:
            return None
        r = subprocess.run(["git", "status", "--porcelain", "--", rel],
                           cwd=root, capture_output=True, text=True)
        return bool(r.stdout.strip())
    except Exception:
        return None


def git_restore(root, rel):
    r = subprocess.run(["git", "checkout", "--", rel],
                       cwd=root, capture_output=True, text=True)
    if r.returncode != 0:  # git novo: tenta restore
        r = subprocess.run(["git", "restore", rel],
                           cwd=root, capture_output=True, text=True)
    return r.returncode == 0


# ---------------------------------------------------------------- 3. edits pequenas do FIX8
def patch_artist(root):
    p = root / ARTIST_REL
    t = read(p)
    if "state.thumbnailUrl" not in t:
        print("[artist] Nao achei 'state.thumbnailUrl' no arquivo — pulei o avatar.")
        return False
    # insere channelAvatarUrl em cada chamada ChannelVideoCard(...) sem ele
    out, i, n_patched = "", 0, 0
    while True:
        j = t.find("ChannelVideoCard(", i)
        if j < 0:
            out += t[i:]
            break
        open_paren = t.find("(", j)
        end = find_call_end(t, open_paren)
        if end < 0:
            out += t[i:]
            break
        call = t[j:end + 1]
        out += t[i:j]
        if "channelAvatarUrl" in call:
            out += call
        else:
            body = call[:-1].rstrip()  # chamada sem o ')' e sem espaco final
            # o ')' esta sozinho na propria linha? (chamada multilinha)
            last_nl = call.rfind("\n", 0, len(call) - 1)
            tail = call[last_nl + 1:len(call) - 1] if last_nl >= 0 else ""
            if last_nl >= 0 and tail.strip() == "":
                paren_indent = tail
                out += body + ",\n" + paren_indent + "    channelAvatarUrl = state.thumbnailUrl\n" + paren_indent + ")"
            else:
                out += body + ", channelAvatarUrl = state.thumbnailUrl)"
            n_patched += 1
        i = end + 1
    if n_patched:
        backup(p)
        write(p, out)
        print(f"[artist] Avatar aplicado em {n_patched} chamada(s) de ChannelVideoCard.")
        return True
    print("[artist] Nenhuma chamada nova de ChannelVideoCard pra corrigir (ja tem avatar?).")
    return False


def patch_medialist(root):
    p = root / MEDIA_REL
    t = read(p)
    marker = "MediaListOptionsSheet("
    j = t.find(marker)
    if j < 0:
        print("[medialist] Nao achei a chamada MediaListOptionsSheet( — pulei.")
        return False
    open_paren = t.find("(", j)
    end = find_call_end(t, open_paren)
    call = t[open_paren + 1:end]
    args = split_top_commas(call)
    names = [arg_name(a) for a in args]
    if "onOpenChannel" in names:
        print("[medialist] onOpenChannel ja esta na chamada. Nada a fazer.")
    elif "onOpenArtistByName" in names and "onOpenArtist" in t:
        # insere depois do arg onOpenArtistByName, copiando a indentacao dele
        for a in args:
            if arg_name(a) == "onOpenArtistByName":
                pos = t.find(a, open_paren)
                after = pos + len(a)
                # vai ate a virgula que fecha o arg (ou o fim da chamada)
                k = after
                while k < len(t) and t[k] in " \t\r\n":
                    k += 1
                # indentacao = a mesma da linha do arg onOpenArtistByName
                last_nl = a.rfind("\n")
                line_start = a[last_nl + 1:] if last_nl >= 0 else a
                indent = "\n" + line_start[:len(line_start) - len(line_start.lstrip())]
                if k < len(t) and t[k] == ",":
                    insert_at = k + 1
                    new_t = t[:insert_at] + indent + "onOpenChannel = onOpenArtist," + t[insert_at:]
                else:
                    new_t = t[:after] + ", onOpenChannel = onOpenArtist" + t[after:]
                backup(p)
                write(p, new_t)
                print("[medialist] Adicionado onOpenChannel = onOpenArtist na chamada do sheet.")
                t = new_t
                break
    else:
        print("[medialist] Nao achei onOpenArtistByName/onOpenArtist pra encaixar o")
        print("            onOpenChannel. Pulei — me manda o trecho da chamada que eu ajusto.")
        return False
    # confere chamada x assinatura do sheet
    params = sheet_params(root)
    j = t.find(marker)
    open_paren = t.find("(", j)
    end = find_call_end(t, open_paren)
    names = [arg_name(a) for a in split_top_commas(t[open_paren + 1:end])]
    names = [n for n in names if n]
    extra = [n for n in names if n not in params]
    missing = [n for n, has_def in params.items() if not has_def and n not in names]
    if extra:
        print("[medialist] !!! A chamada passa estes args que o sheet NOVO nao tem:", extra)
        print("            O build vai falhar nisso. Me manda o trecho da chamada que eu ajusto o sheet.")
    if missing:
        print("[medialist] !!! Faltam estes args obrigatorios na chamada:", missing)
        print("            O build vai falhar nisso. Me manda o trecho da chamada que eu ajusto o sheet.")
    if not extra and not missing:
        print("[medialist] Chamada do sheet confere com a assinatura do sheet novo. OK.")
    return not extra and not missing


def main():
    root = find_root()
    print("Projeto:", root)
    print()
    print("== 1. Corrigindo o bug do FIX8 no MediaListOptionsSheet ==")
    fix_sheet(root)
    print()
    for rel, marker, patch_fn, label in [
        (ARTIST_REL, OLD_MARKERS[ARTIST_REL], patch_artist, "ArtistScreen"),
        (MEDIA_REL, OLD_MARKERS[MEDIA_REL], patch_medialist, "MediaListScreen"),
    ]:
        print(f"== 2. {label} ==")
        p = root / rel
        if not p.exists():
            print(f"[{label.lower()}] Arquivo nao existe. Pulei.")
            print()
            continue
        t = read(p)
        has_old = marker in t
        mod = git_modified(root, rel)
        if has_old and mod:
            print(f"[{label.lower()}] Esse arquivo ainda e a versao VELHA do ZIP (tem '{marker}')")
            print(f"             e esta modificado em relacao ao ultimo commit.")
            if ask("    Restaurar ele pra versao do ultimo commit (desfaz o ZIP aqui)? [s/N] "):
                if git_restore(root, rel):
                    print(f"[{label.lower()}] Restaurado. Reaplicando a edicao pequena do FIX8...")
                    patch_fn(root)
                else:
                    print(f"[{label.lower()}] Falha no git restore. Restaura na mao (ve abaixo).")
            else:
                print(f"[{label.lower()}] Pulei o restore. O build vai continuar falhando nesse arquivo.")
        elif has_old and mod is False:
            print(f"[{label.lower()}] Tem a versao VELHA do ZIP, mas ela ja foi COMMITADA — o git")
            print("             nao consegue desfazer sozinho.")
            print("             Restaura na mao: no GitHub, abre o arquivo > History > versao")
            print("             anterior ao FIX8 > baixa, e cola por cima. Depois roda")
            print("             esse script de novo que ele aplica a edicao pequena do FIX8.")
        elif has_old and mod is None:
            print(f"[{label.lower()}] Tem a versao VELHA do ZIP e nao achei git aqui.")
            print("             Restaura na mao: no GitHub, abre o arquivo > History > versao")
            print("             anterior ao FIX8 > baixa, e cola por cima. Depois roda")
            print("             esse script de novo que ele aplica a edicao pequena do FIX8.")
        else:
            print(f"[{label.lower()}] Parece ser a versao NOVA (sem o marcador velho). Aplicando")
            print("             a edicao pequena do FIX8, se ainda faltar...")
            patch_fn(root)
        print()
    print("== FIM ==")
    print("Depois disso: commita, da push e ve o CI. Se aparecer erro novo, cola o log aqui.")
    print("Backups .bak_FIX8 criados ao lado de cada arquivo alterado.")


if __name__ == "__main__":
    main()
