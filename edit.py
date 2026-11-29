#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-15.py - FIX Argument type mismatch em ShortsViewModel.kt (edit-14)

Causa (verificado em TODOS os arquivos antes de escrever):
  - YouTubeRepository.YtCommentsPage.totalCount: Int?  (edit-11, vem de NewPipe ex.commentsCount que e Int)
  - ShortsViewModel.commentsTotalCount: Long?       (edit-14, tem que ser Long porque
    ShortPlaybackInfo.commentCount e Long? e formatPlainCount(n: Long?) espera Long?)
  - ShortsScreen usa (commentsTotalCount ?: info.commentCount) -> Long? ?: Long? = OK, nao mexe.
  - edit-14 fez: commentsTotalCount = page.totalCount ?: it.commentsTotalCount
    Ou seja: Int? ?: Long? -> Kotlin infere tipo comum Number? & Comparable, nao Long?
    -> Argument type mismatch: actual type is 'it(Number? & Comparable)', but 'Long?' was expected.
    Nas 4 linhas do CI: 370 (loadComments), 386-387 (loadMore + prefetch), 398 (prefetch).

Fix MINIMO, so em ShortsViewModel.kt:
  page.totalCount ?: X  ->  page.totalCount?.toLong() ?: X
  Agora: Long? ?: Long? = Long?, compila.
  Nao muda YtCommentsPage (continua Int?, certo pro NewPipe) nem ShortsScreen (ja esta Long?).

Idempotente: se ja tem ?.toLong(), nao duplica.
Uso: python3 edit-15.py --dry / python3 edit-15.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv
REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
p = os.path.join(ROOT, REL)
if not os.path.exists(p):
    print("ERRO: nao achei " + REL)
    sys.exit(1)
txt = open(p, encoding="utf-8").read()
orig = txt
# 1. Conta ocorrencias antes
bare = len(re.findall(r"page\.totalCount\s*\?:", txt))
already = len(re.findall(r"page\.totalCount\?\.toLong\(\)\s*\?:", txt))
print(f"Antes: {bare} ocorrencia(s) com bug (page.totalCount ?:), {already} ja corrigida(s)")
# 2. Corrige todas: page.totalCount ?: -> page.totalCount?.toLong() ?: (sem duplicar)
# Negative lookahead garante que nao pega quem ja tem ?.toLong()
txt2, n = re.subn(r"page\.totalCount(?!\?\.toLong\(\))(\s*\?:)", r"page.totalCount?.toLong()\1", txt)
txt = txt2
print(f"Corrigidas: {n} ocorrencia(s)")
# 3. Verifica: nao pode sobrar bare, e tem que ter toLong
bare_after = len(re.findall(r"page\.totalCount\s*\?:", txt))
# bare_after conta tambem os que tem toLong? Nao: "page.totalCount?.toLong() ?:" nao casa com "page.totalCount\\s*\\?:" porque depois de totalCount vem "?" + "." nao "?:"
# Entao bare_after tem que ser 0
print(f"Depois: {bare_after} com bug restante (tem que ser 0)")
# 4. Confere tipos que nao mudamos
if "val commentsTotalCount: Long?" in txt:
    print("OK - commentsTotalCount continua Long? (certo pra formatPlainCount)")
else:
    print("AVISO - nao achei 'val commentsTotalCount: Long?' - verifica se o campo existe")
if "val totalCount: Int?" in txt:
    print("AVISO - totalCount Int? dentro de ShortsViewModel? Nao deveria estar aqui, verifica")
# 5. Grava
if txt == orig:
    print("OK - nada pra fazer, ja esta corrigido")
else:
    if DRY:
        print("DRY - nao gravei")
    else:
        open(p, "w", encoding="utf-8", newline="\n").write(txt)
        print("GRAVADO: " + REL)
    # Confere final
    final = open(p, encoding="utf-8").read() if not DRY else txt
    cnt_final = len(re.findall(r"page\.totalCount\?\.toLong\(\)", final))
    print("Final: " + str(cnt_final) + "x page.totalCount?.toLong() (tem que ser 4 se veio do edit-14)")
print("=== FIM edit-15.py ===")
