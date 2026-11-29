#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-10.py - CORRIGE de verdade os 3 Unresolved, linha por linha

Diagnostico linha por linha (dump novo):
 - Linha 149: ArtistScreen TEM onToggleYouTubeSubscribe
 - Linha 157-159: ArtistScreen TEM showLoginGate / loginGateTitle
 - Linha 681: private fun ChannelHeader( ... ) = funcao SEPARADA, nao enxerga nada de ArtistScreen
 - Linha 682-697: assinatura de ChannelHeader NAO tem onToggleYouTubeSubscribe
 - Linha 698-699: ChannelHeader so tem channelMenuOpen / showTempLog, nao tem showLoginGate
 - Linha 255-271: ArtistScreen CHAMA ChannelHeader SEM passar onToggleYouTubeSubscribe
 - Linha 811-812: uso esta DENTRO de ChannelHeader, nao de ArtistScreen -> por isso Unresolved

Por isso o edit-9 nao mexeu em nada: ele olhou ArtistScreen e ja estava tudo la.
O lugar certo de arrumar e ChannelHeader.

O que o edit-10 faz:
 1. Na assinatura de ChannelHeader, adiciona onToggleYouTubeSubscribe: () -> Unit = {}
 2. Dentro de ChannelHeader, depois de showTempLog, cria os 3 estados locais:
    showLoginGate, showLoginExplainer, loginGateTitle
 3. No fim de ChannelHeader, antes de fechar a funcao, renderiza as 2 sheets do gate
 4. Na chamada de ChannelHeader dentro de ArtistScreen, passa onToggleYouTubeSubscribe = onToggleYouTubeSubscribe

Idempotente: se ja estiver certo, nao mexe.
Uso: python3 edit-10.py --dry / python3 edit-10.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def find_matching_paren(txt, open_idx):
    depth=0; i=open_idx; n=len(txt); state=None
    while i<n:
        if state is None:
            if txt.startswith("//", i):
                j=txt.find("\n", i); i=n if j==-1 else j; continue
            if txt.startswith("/*", i):
                j=txt.find("*/", i+2); i=n if j==-1 else j+2; continue
            if txt.startswith('"""', i):
                j=txt.find('"""', i+3); i=n if j==-1 else j+3; continue
            c=txt[i]
            if c=='"': state='"'; i+=1; continue
            if c=="'": state="'"; i+=1; continue
            if c=='(': depth+=1
            elif c==')':
                depth-=1
                if depth==0: return i
            i+=1; continue
        elif state=='"':
            if txt[i]=="\\" and i+1<n: i+=2; continue
            if txt[i]=='"': state=None
            i+=1; continue
        elif state=="'":
            if txt[i]=="\\" and i+1<n: i+=2; continue
            if txt[i]=="'": state=None
            i+=1; continue
    return -1

def find_matching_brace(txt, open_idx):
    depth=0; i=open_idx; n=len(txt); state=None
    while i<n:
        if state is None:
            if txt.startswith("//", i):
                j=txt.find("\n", i); i=n if j==-1 else j; continue
            if txt.startswith("/*", i):
                j=txt.find("*/", i+2); i=n if j==-1 else j+2; continue
            if txt.startswith('"""', i):
                j=txt.find('"""', i+3); i=n if j==-1 else j+3; continue
            c=txt[i]
            if c=='"': state='"'; i+=1; continue
            if c=="'": state="'"; i+=1; continue
            if c=='{': depth+=1
            elif c=='}':
                depth-=1
                if depth==0: return i
            i+=1; continue
        elif state=='"':
            if txt[i]=="\\" and i+1<n: i+=2; continue
            if txt[i]=='"': state=None
            i+=1; continue
        elif state=="'":
            if txt[i]=="\\" and i+1<n: i+=2; continue
            if txt[i]=="'": state=None
            i+=1; continue
    return -1

rel = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"
p = os.path.join(ROOT, rel)
if not os.path.exists(p):
    print(f"PULADO - nao achei {rel}"); sys.exit(0)
txt = open(p, encoding="utf-8").read()
orig = txt
print("=== edit-10.py - ChannelHeader linha por linha ===")

# 1. Assinatura de ChannelHeader
m = re.search(r"private\s+fun\s+ChannelHeader\s*\(", txt)
if not m:
    print("AVISO - nao achei private fun ChannelHeader")
else:
    open_paren = m.end()-1
    close_paren = find_matching_paren(txt, open_paren)
    sig = txt[open_paren:close_paren+1]
    if "onToggleYouTubeSubscribe" in sig:
        print("OK - ChannelHeader ja tem param onToggleYouTubeSubscribe")
    else:
        before = txt[:close_paren].rstrip()
        ins = ""
        if not before.endswith(","):
            ins += ","
        ins += "\n    onToggleYouTubeSubscribe: () -> Unit = {},\n"
        txt = txt[:close_paren] + ins + txt[close_paren:]
        print("OK - ChannelHeader: adicionei param onToggleYouTubeSubscribe")

# 2. Estados locais dentro de ChannelHeader
# Acha de novo (posicoes mudaram)
m2 = re.search(r"private\s+fun\s+ChannelHeader\s*\(", txt)
open_paren2 = m2.end()-1
close_paren2 = find_matching_paren(txt, open_paren2)
brace_idx = txt.find("{", close_paren2)
close_brace = find_matching_brace(txt, brace_idx)
body = txt[brace_idx:close_brace+1]
# Checa se os estados ja existem DENTRO do corpo de ChannelHeader
has_gate = re.search(r"var\s+showLoginGate\s+by\s+remember", body)
has_explainer = re.search(r"var\s+showLoginExplainer\s+by\s+remember", body)
has_title = re.search(r"var\s+loginGateTitle\s+by\s+remember", body)
need = []
if not has_gate:
    need.append("    var showLoginGate by remember { mutableStateOf(false) }")
if not has_explainer:
    need.append("    var showLoginExplainer by remember { mutableStateOf(false) }")
if not has_title:
    need.append('    var loginGateTitle by remember { mutableStateOf("Nao da pra interagir sem conta") }')
if need:
    # Insere depois da linha "var showTempLog"
    mm = re.search(r"var\s+showTempLog\s+by\s+remember\s*\{[^\n]*\}\n", body)
    if mm:
        # posicao absoluta no txt
        abs_pos = brace_idx + mm.end()
        txt = txt[:abs_pos] + "\n".join(need) + "\n" + txt[abs_pos:]
        print(f"OK - ChannelHeader: adicionei {len(need)} estado(s) locais apos showTempLog")
    else:
        # fallback: logo apos o {
        line_end = txt.find("\n", brace_idx)
        txt = txt[:line_end+1] + "\n".join(need) + "\n" + txt[line_end+1:]
        print(f"OK - ChannelHeader: adicionei {len(need)} estado(s) logo apos {{")
else:
    print("OK - ChannelHeader ja tem os 3 estados locais")

# 3. Sheets do gate no fim de ChannelHeader
m3 = re.search(r"private\s+fun\s+ChannelHeader\s*\(", txt)
open_paren3 = m3.end()-1
close_paren3 = find_matching_paren(txt, open_paren3)
brace_idx3 = txt.find("{", close_paren3)
close_brace3 = find_matching_brace(txt, brace_idx3)
body3 = txt[brace_idx3:close_brace3+1]
if "VzAuthGateSheet(title = loginGateTitle" in body3:
    print("OK - ChannelHeader ja renderiza VzAuthGateSheet")
else:
    # Insere antes do } que fecha ChannelHeader, com indent de 4 espacos
    # O fim e: "    }\n}" -> o ultimo } e o da funcao, o penultimo e do Column
    # Insere antes do ultimo }
    insertion = "    if (showLoginGate) { VzAuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }\n    if (showLoginExplainer) { VzLoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }\n"
    txt = txt[:close_brace3] + insertion + txt[close_brace3:]
    print("OK - ChannelHeader: adicionei VzAuthGateSheet + VzLoginExplainerSheet no fim")

# 4. Chamada em ArtistScreen passa o param
# Acha a chamada (ChannelHeader( que NAO e a definicao)
# A definicao tem "private fun ChannelHeader", a chamada tem so "ChannelHeader(" com indent
# Procura todas as ocorrencias e pega a que nao tem "fun" antes
calls = list(re.finditer(r"ChannelHeader\s*\(", txt))
call_idx = None
for c in calls:
    before = txt[max(0,c.start()-30):c.start()]
    if "fun" not in before:
        call_idx = c.start()
        break
if call_idx is None:
    print("AVISO - nao achei a chamada ChannelHeader( em ArtistScreen")
else:
    open_p = txt.find("(", call_idx)
    close_p = find_matching_paren(txt, open_p)
    call_sig = txt[open_p:close_p+1]
    if "onToggleYouTubeSubscribe" in call_sig:
        print("OK - chamada ChannelHeader ja passa onToggleYouTubeSubscribe")
    else:
        # Insere apos "onFollowClick = onFollowClick," dentro da chamada
        # Acha essa linha dentro da chamada
        inner = txt[open_p:close_p]
        mm2 = re.search(r"onFollowClick\s*=\s*onFollowClick\s*,", inner)
        if mm2:
            abs2 = open_p + mm2.end()
            txt = txt[:abs2] + "\n                        onToggleYouTubeSubscribe = onToggleYouTubeSubscribe," + txt[abs2:]
            print("OK - chamada: passei onToggleYouTubeSubscribe = onToggleYouTubeSubscribe")
        else:
            # fallback: antes do ) final da chamada
            before2 = txt[:close_p].rstrip()
            ins2 = "" if before2.endswith(",") else ","
            ins2 += "\n                        onToggleYouTubeSubscribe = onToggleYouTubeSubscribe,\n"
            txt = txt[:close_p] + ins2 + txt[close_p:]
            print("OK - chamada: passei onToggleYouTubeSubscribe via fallback")

if txt != orig:
    if DRY:
        print("DRY - nao gravei")
    else:
        open(p, "w", encoding="utf-8", newline="\n").write(txt)
        print(f"GRAVADO: {rel}")
else:
    print("OK - nada mudou, ja estava certo")

print("\n=== FIM edit-10.py ===")
