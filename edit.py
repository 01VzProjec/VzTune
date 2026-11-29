#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-8.py - CORRIGE DE VERDADE o Expecting '}' + Unresolved + private nao aplicavel
O que aconteceu:
 - edit-6 comeu 1 chave '}' que fechava o Row do botao Inscreva-se
 - edit-7 contou certo (faltava 1) mas colocou a chave NO FIM do arquivo
 - Ai as funcoes helper do fim (SongsSlide, RelatedArtistCard, ShortsCircleButton...)
   viraram funcao LOCAL dentro de ArtistScreen/ShortsScreen
 - Funcao local nao pode ter 'private' -> erro "Modifier 'private' is not applicable"
 - E como elas ficaram dentro, o compilador nao acha elas la de cima -> Unresolved

Como arruma de verdade:
 1. Tira a chave extra que o edit-7 colocou no fim
 2. Poe a chave que falta LOGO DEPOIS do VzSubscribeButton, fechando o Row
 3. Garante que ArtistScreen tem os params e os estados que o edit-6 devia ter posto
    (onToggleYouTubeSubscribe, showLoginGate, loginGateTitle) - se faltar, poe.
Idempotente: se ja estiver certo, nao mexe.

Uso: python3 edit-8.py --dry / python3 edit-8.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def strip_kotlin(code: str) -> str:
    out=[]; i=0; n=len(code); state=None
    while i<n:
        if state is None:
            if code.startswith("//", i): state="//"; i+=2; continue
            if code.startswith("/*", i): state="/*"; i+=2; continue
            if code.startswith('"""', i): state='"""'; i+=3; continue
            if code[i]=='"': state='"'; i+=1; continue
            if code[i]=="'": state="'"; i+=1; continue
            out.append(code[i]); i+=1; continue
        elif state=="//":
            if code[i]=="\n": state=None; out.append("\n")
            i+=1; continue
        elif state=="/*":
            if code.startswith("*/", i): state=None; i+=2
            else: i+=1
            continue
        elif state=='"':
            if code[i]=="\\" and i+1<n: i+=2; continue
            if code[i]=='"': state=None; i+=1; continue
            if code[i]=="\n": state=None; out.append("\n"); i+=1; continue
            i+=1; continue
        elif state=="'":
            if code[i]=="\\" and i+1<n: i+=2; continue
            if code[i]=="'": state=None
            i+=1; continue
        elif state=='"""':
            if code.startswith('"""', i): state=None; i+=3; continue
            i+=1; continue
    return "".join(out)

def balance(txt):
    s=strip_kotlin(txt)
    return s.count("{"), s.count("}")

def read(rel):
    p=os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print(f"PULADO - nao achei {rel}"); return None, None
    return p, open(p, encoding="utf-8").read()

def write(p, rel, s):
    if DRY:
        print(f"DRY - nao gravei {rel}"); return
    open(p, "w", encoding="utf-8", newline="\n").write(s)
    print(f"GRAVADO: {rel}")

# ---------- ArtistScreen ----------
print("=== ArtistScreen.kt ===")
ap, at = read("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt")
if at is not None:
    orig = at
    # 1. Garante params no ArtistScreen (se o edit-6 nao conseguiu por indent diferente)
    if "onToggleYouTubeSubscribe: () -> Unit" not in at:
        if "onLoadMoreChannelPlaylists: () -> Unit" in at:
            at = at.replace("onLoadMoreChannelPlaylists: () -> Unit = {},", "onLoadMoreChannelPlaylists: () -> Unit = {},\n    onLoadMoreChannelShorts: () -> Unit = {},\n    onToggleYouTubeSubscribe: () -> Unit = {},", 1)
            print("OK - Artist: adicionei params onToggleYouTubeSubscribe + onLoadMoreChannelShorts")
        else:
            # tenta regex
            m=re.search(r"onLoadMoreChannelPlaylists[^\n]*\n", at)
            if m:
                at=at[:m.end()]+"    onLoadMoreChannelShorts: () -> Unit = {},\n    onToggleYouTubeSubscribe: () -> Unit = {},\n"+at[m.end():]
                print("OK - Artist: params via regex")
    if "onLoadMoreChannelShorts: () -> Unit" not in at and "onToggleYouTubeSubscribe" in at:
        # so falta o shorts
        at=at.replace("onToggleYouTubeSubscribe: () -> Unit = {},", "onLoadMoreChannelShorts: () -> Unit = {},\n    onToggleYouTubeSubscribe: () -> Unit = {},", 1)
        print("OK - Artist: adicionei onLoadMoreChannelShorts")
    # 2. Garante estados gate/login
    if "var showLoginGate" not in at:
        m=re.search(r"var selectedChannelTab by remember\(state\.initialTab\) \{ mutableStateOf\(state\.initialTab\) \}", at)
        if m:
            at=at[:m.end()]+"\n    var showLoginGate by remember { mutableStateOf(false) }\n    var showLoginExplainer by remember { mutableStateOf(false) }\n    var loginGateTitle by remember { mutableStateOf(\"Nao da pra interagir sem conta\") }"+at[m.end():]
            print("OK - Artist: adicionei estados showLoginGate/loginGateTitle")
        else:
            print("AVISO - Artist: nao achei selectedChannelTab pra por estados, manda dump")
    # 3. Fecha o Row do VzSubscribeButton (a chave que o edit-6 comeu)
    # Acha VzSubscribeButton (uso, nao import), depois o primeiro ")" que fecha ele, e ve a proxima linha
    # Artist: apos ")" vem "if (!state.debugLog" sem "}" no meio = falta fechar Row
    idx = at.find("VzSubscribeButton(\n", at.find("fun ArtistScreen"))
    if idx==-1:
        idx = at.find("VzSubscribeButton(", at.find("fun ArtistScreen"))
    if idx!=-1:
        # acha o fechamento do VzSubscribeButton: procura "\n            )\n" apos idx (o ) do botao)
        # Mais robusto: procura o primeiro "\n            )\n" ou "\n                    )\n"
        close_idx = at.find("\n            )", idx)
        if close_idx==-1:
            close_idx = at.find("\n        )", idx)
        if close_idx!=-1:
            after = at[close_idx:close_idx+200]
            # pega a proxima linha nao vazia apos o ")"
            lines_after = after.splitlines()
            # lines_after[0] = "" , [1] = "            )", [2] = proxima linha
            nxt = ""
            for l in lines_after[2:]:
                if l.strip()!="":
                    nxt=l.strip(); break
            if nxt.startswith("if (!state.debugLog") or nxt.startswith("if (state.debugLog") or nxt.startswith("if (showTempLog"):
                # Falta o } do Row -> insere
                insert_pos = close_idx + len("\n            )")
                at = at[:insert_pos] + "\n        }" + at[insert_pos:]
                print("OK - Artist: fechei o Row do Inscreva-se (chave que o edit-6 comeu)")
            elif nxt=="}":
                print("OK - Artist: Row ja esta fechado, nao mexi")
            else:
                print(f"AVISO - Artist: proxima linha apos VzSubscribeButton e '{nxt}', vou checar balance mesmo assim")
        else:
            print("AVISO - Artist: nao achei fechamento do VzSubscribeButton")
    # 4. Rebalance: se agora tem chave a MAIS (a do edit-7 no fim), tira 1 do fim
    o,c = balance(at)
    print(f"  balance apos fechar Row: {{={o} }}={c} diff={o-c}")
    if c > o:
        # tira 1 } do fim (a do edit-7)
        # remove o ultimo } que esta sozinho numa linha no fim
        stripped = at.rstrip()
        # acha o ultimo "\n}" no fim
        last = stripped.rfind("\n}")
        if last!=-1:
            at = stripped[:last] + "\n" + stripped[last+2:].lstrip("\n")
            # garante que termina com newline
            if not at.endswith("\n"): at+="\n"
            print("OK - Artist: tirei a chave extra do edit-7 no fim do arquivo")
            o2,c2 = balance(at)
            print(f"  balance final: {{={o2} }}={c2} diff={o2-c2}")
    elif o > c:
        print(f"AVISO - Artist: ainda falta {o-c} chave(s), manda dump que eu vejo onde")
    if at!=orig:
        write(ap, "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt", at)
    else:
        print("OK - Artist: nada mudou")

# ---------- ShortsScreen ----------
print("\n=== ShortsScreen.kt ===")
sp, st = read("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt")
if st is not None:
    orig2 = st
    # 1. Fecha o Row do VzSubscribeButton
    # Shorts: apos VzSubscribeButton vem Spacer(Modifier.height(8.dp)) que esta DENTRO do Column, mas o Row tem que fechar antes
    # Procura uso (nao import)
    idx2 = st.find("VzSubscribeButton(", st.find("fun ShortsScreen"))
    if idx2!=-1:
        close_idx2 = st.find("\n                    )", idx2)
        if close_idx2==-1:
            close_idx2 = st.find("\n                )", idx2)
        if close_idx2!=-1:
            after2 = st[close_idx2:close_idx2+300]
            lines2 = after2.splitlines()
            nxt2=""
            for l in lines2[2:]:
                if l.strip()!="":
                    nxt2=l.strip(); break
            if nxt2.startswith("Spacer(Modifier.height(8.dp))"):
                insert_pos2 = close_idx2 + len("\n                    )")
                st = st[:insert_pos2] + "\n                }" + st[insert_pos2:]
                print("OK - Shorts: fechei o Row do Inscreva-se (chave que o edit-6 comeu)")
            elif nxt2=="}":
                print("OK - Shorts: Row ja esta fechado, nao mexi")
            else:
                print(f"AVISO - Shorts: proxima linha apos VzSubscribeButton e '{nxt2}'")
        else:
            print("AVISO - Shorts: nao achei fechamento do VzSubscribeButton")
    else:
        print("AVISO - Shorts: nao achei VzSubscribeButton")
    # 2. Rebalance: tira chave extra do edit-7 no fim se houver
    o,c = balance(st)
    print(f"  balance apos fechar Row: {{={o} }}={c} diff={o-c}")
    if c > o:
        stripped = st.rstrip()
        last = stripped.rfind("\n}")
        if last!=-1:
            st = stripped[:last] + "\n" + stripped[last+2:].lstrip("\n")
            if not st.endswith("\n"): st+="\n"
            print("OK - Shorts: tirei a chave extra do edit-7 no fim do arquivo")
            o2,c2 = balance(st)
            print(f"  balance final: {{={o2} }}={c2} diff={o2-c2}")
    elif o > c:
        print(f"AVISO - Shorts: ainda falta {o-c} chave(s)")
    if st!=orig2:
        write(sp, "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt", st)
    else:
        print("OK - Shorts: nada mudou")

print("\n=== FIM edit-8.py ===")
print("Roda o build de novo. Se ainda der Unresolved, manda o dump que eu vejo.")
