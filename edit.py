#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-9.py - CORRIGE os 3 ultimos Unresolved do ArtistScreen
  811:31 onToggleYouTubeSubscribe
  812:33 loginGateTitle
  812:98 showLoginGate

Por que o edit-8 nao resolveu no teu arquivo real:
 - Ele procurava a linha do param com espacamento EXATO
   "onLoadMoreChannelPlaylists: () -> Unit = {},"
 - E procurava o estado com regex EXATO de selectedChannelTab
 - No teu arquivo real o formato esta um pouco diferente (quebra de linha,
   virgula, espacos), entao ele nao achou e nao inseriu nada.

Como o edit-9 arruma:
 - Acha "fun ArtistScreen(" e conta parenteses pra achar o fim da assinatura,
   sem depender de espacamento. Se faltar o param, poe antes do ")" final.
 - Acha o "{" que abre o corpo de ArtistScreen e poe os estados logo depois,
   ANTES do VzSubscribeButton, pra estarem em escopo na linha 811/812.
 - Se o estado ja existir mas estiver DEPOIS do VzSubscribeButton, ele remove
   de la e poe no topo (variavel tem que ser definida antes de usar).
Idempotente: se ja estiver certo, nao mexe.

Uso: python3 edit-9.py --dry / python3 edit-9.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def find_matching_paren(txt, open_idx):
    # open_idx aponta pro '(' ; retorna indice do ')' que fecha, ignorando strings/comentarios
    depth = 0
    i = open_idx
    n = len(txt)
    state = None
    while i < n:
        if state is None:
            if txt.startswith("//", i):
                # pula ate \n
                j = txt.find("\n", i)
                i = n if j==-1 else j
                continue
            if txt.startswith("/*", i):
                j = txt.find("*/", i+2)
                i = n if j==-1 else j+2
                continue
            if txt.startswith('"""', i):
                j = txt.find('"""', i+3)
                i = n if j==-1 else j+3
                continue
            c = txt[i]
            if c == '"':
                state = '"'; i+=1; continue
            if c == "'":
                state = "'"; i+=1; continue
            if c == '(':
                depth+=1
            elif c == ')':
                depth-=1
                if depth==0:
                    return i
            i+=1; continue
        elif state == '"':
            if txt[i]=="\\" and i+1<n: i+=2; continue
            if txt[i]=='"': state=None
            i+=1; continue
        elif state == "'":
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
    print(f"PULADO - nao achei {rel}")
    sys.exit(0)

txt = open(p, encoding="utf-8").read()
orig = txt
print("=== edit-9.py - ArtistScreen 3 Unresolved ===")

# --- 1. PARAMS ---
m = re.search(r"fun\s+ArtistScreen\s*\(", txt)
if not m:
    print("AVISO - nao achei fun ArtistScreen")
else:
    open_paren = m.end()-1
    close_paren = find_matching_paren(txt, open_paren)
    if close_paren==-1:
        print("AVISO - nao achei fim da assinatura de ArtistScreen")
    else:
        sig = txt[open_paren:close_paren+1]
        to_add = []
        if "onToggleYouTubeSubscribe" not in sig:
            to_add.append("onToggleYouTubeSubscribe: () -> Unit = {}")
            print("ACHEI - falta param onToggleYouTubeSubscribe na assinatura")
        if "onLoadMoreChannelShorts" not in sig:
            to_add.append("onLoadMoreChannelShorts: () -> Unit = {}")
            print("ACHEI - falta param onLoadMoreChannelShorts na assinatura")
        if to_add:
            # Insere antes do ')' final, respeitando virgula
            before = txt[:close_paren].rstrip()
            # Se o ultimo char antes do ')' nao e virgula, poe virgula
            insertion = ""
            if not before.endswith(","):
                insertion += ","
            insertion += "\n    " + ",\n    ".join(to_add) + "\n"
            txt = txt[:close_paren] + insertion + txt[close_paren:]
            print(f"OK - adicionei params: {', '.join(to_add)}")
            # Recalcula posicoes depois da insercao (o txt mudou, mas o resto usa busca nova)
        else:
            print("OK - params ja existem na assinatura")

# --- 2. ESTADOS ---
# Acha posicao do VzSubscribeButton (uso) pra saber se estado esta antes ou depois
vz_idx = txt.find("VzSubscribeButton(", txt.find("fun ArtistScreen"))
# Checa cada estado: se nao existir, ou existir depois do Vz, move pro topo
need_states = []
# showLoginGate
has_gate = re.search(r"var\s+showLoginGate\s+by\s+remember", txt)
has_explainer = re.search(r"var\s+showLoginExplainer\s+by\s+remember", txt)
has_title = re.search(r"var\s+loginGateTitle\s+by\s+remember", txt)

# Se existir mas depois do Vz, remove a definicao antiga pra repor no topo
for name, pat in [
    ("showLoginGate", r"[ \t]*var\s+showLoginGate\s+by\s+remember\s*\{[^\n]*\}\s*\n"),
    ("showLoginExplainer", r"[ \t]*var\s+showLoginExplainer\s+by\s+remember\s*\{[^\n]*\}\s*\n"),
    ("loginGateTitle", r"[ \t]*var\s+loginGateTitle\s+by\s+remember\s*\{[^\n]*\}\s*\n"),
]:
    mm = re.search(pat, txt)
    if mm:
        if vz_idx!=-1 and mm.start() > vz_idx:
            print(f"ACHEI - {name} existe mas esta DEPOIS do VzSubscribeButton (linha 811), vou mover pro topo")
            txt = txt[:mm.start()] + txt[mm.end():]
            # marca como precisando inserir
            if name=="showLoginGate": has_gate=None
            if name=="showLoginExplainer": has_explainer=None
            if name=="loginGateTitle": has_title=None
            # recalcula vz_idx depois da remocao
            vz_idx = txt.find("VzSubscribeButton(", txt.find("fun ArtistScreen"))
        else:
            print(f"OK - {name} ja existe antes do uso")
    else:
        print(f"ACHEI - falta estado {name}")

if not has_gate:
    need_states.append('    var showLoginGate by remember { mutableStateOf(false) }')
if not has_explainer:
    need_states.append('    var showLoginExplainer by remember { mutableStateOf(false) }')
if not has_title:
    need_states.append('    var loginGateTitle by remember { mutableStateOf("Nao da pra interagir sem conta") }')

if need_states:
    # Acha o "{" que abre o corpo de ArtistScreen
    m2 = re.search(r"fun\s+ArtistScreen\s*\(", txt)
    open_paren2 = m2.end()-1
    close_paren2 = find_matching_paren(txt, open_paren2)
    # Acha o primeiro "{" depois do ")"
    brace_idx = txt.find("{", close_paren2)
    if brace_idx==-1:
        print("AVISO - nao achei { do corpo de ArtistScreen")
    else:
        # Insere logo depois do "{" + quebra de linha
        # Pega o fim da linha do "{"
        line_end = txt.find("\n", brace_idx)
        if line_end==-1: line_end = brace_idx+1
        insertion = "\n" + "\n".join(need_states)
        txt = txt[:line_end] + insertion + txt[line_end:]
        print(f"OK - adicionei estados no topo de ArtistScreen: {len(need_states)} linha(s)")
else:
    print("OK - todos os estados ja existem no topo")

if txt != orig:
    if DRY:
        print("DRY - nao gravei")
    else:
        open(p, "w", encoding="utf-8", newline="\n").write(txt)
        print(f"GRAVADO: {rel}")
else:
    print("OK - nada mudou, ja estava certo")

print("\n=== FIM edit-9.py ===")
print("Roda o build de novo.")
