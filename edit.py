#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-14.py - FIX crash comentarios Shorts + contador de comentarios abaixo do icone

BUG 1 - CRASH Key already used:
  Log: Key "https://www.youtube.com/watch?v=zT8XRcBpOSQ" was already used.
  Causa: em YouTubeRepository.commentsInfoToYt() o id era item.url.
  Pra comentario, CommentsInfoItem.url E A URL DO VIDEO, nao do comentario.
  Todo comentario do mesmo video tinha o MESMO id = url do video.
  Ai VzComments.kt fazia items(sorted, key = { it.id }) -> LazyColumn
  explode porque chave tem que ser unica.

  Fix em 2 camadas (pra nunca mais crashar mesmo se backend repetir):
  A) Repository: id vira unico por conteudo + indice:
     "videoId_c{index}_{hash(handle|text|time)}"
     + distinctBy { it.id } em cada pagina.
  B) VzComments.kt (nas 2 overloads, antiga + nova do edit-11):
     items(sorted, key = { it.id }) -> itemsIndexed(sorted, key = { idx, c -> c.id + "#" + idx })
     Mesmo que 2 comentarios tenham mesmo id, a chave final tem #indice e nunca repete.

BUG 2 - Contador abaixo do icone do Short nao aparece:
  ShortsScreen usava so state.info?.commentCount, que vem de
  getShortPlaybackInfo -> InnerTube commentsEntryPointHeaderRenderer.
  Pra Shorts, InnerTube quase nunca devolve esse campo, e o fast-path
  cria ShortPlaybackInfo(streams=fast) com commentCount=null.
  Resultado: label = "" -> em branco.

  Fix:
  - ShortsUiState ganha commentsTotalCount: Long?
  - loadComments() salva page.totalCount (que vem de NewPipe ex.commentsCount, confiavel)
  - Novo prefetchCommentsCount(videoId): quando o Short assenta, busca
    totalCount + primeira pagina em background e guarda. Assim o numero
    aparece abaixo do icone SEM precisar abrir a sheet, e quando abrir
    a sheet ja ta em cache e abre na hora.
  - ShortsScreen: label do icone e label da sheet passam a usar
    state.commentsTotalCount ?: state.info?.commentCount
  - loadMoreComments() agora dedupa por id (nao soma repetido).

Idempotente. Uso: python3 edit-14.py --dry / python3 edit-14.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def read(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print("ERRO: nao achei " + rel)
        return None, None
    return p, open(p, encoding="utf-8").read()

def write(p, rel, txt, orig):
    if txt == orig:
        print("AVISO: nada mudou em " + rel)
        return
    if DRY:
        print("DRY - nao gravei " + rel)
        return
    open(p, "w", encoding="utf-8", newline="\n").write(txt)
    print("GRAVADO: " + rel)

# ============ A. YouTubeRepository.kt ============
YT = "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt"
p, txt = read(YT)
if txt is not None:
    orig = txt
    # A1. commentsInfoToYt com indice + videoId -> id unico
    old_fn = """    private fun commentsInfoToYt(item: CommentsInfoItem): YtComment {"""
    new_fn = """    private fun commentsInfoToYt(item: CommentsInfoItem, index: Int = 0, videoId: String = ""): YtComment {"""
    if old_fn in txt and new_fn not in txt:
        txt = txt.replace(old_fn, new_fn, 1)
        print("OK - YT: commentsInfoToYt ganha index + videoId")
    elif new_fn in txt:
        print("OK - ja tem commentsInfoToYt com index")
    else:
        print("AVISO - commentsInfoToYt nao achado exato, tentando regex")
        txt, n = re.subn(r"private fun commentsInfoToYt\(item: CommentsInfoItem\)", "private fun commentsInfoToYt(item: CommentsInfoItem, index: Int = 0, videoId: String = \"\")", txt, count=1)
        print("OK - YT commentsInfoToYt via regex" if n else "ERRO - nao achei commentsInfoToYt")

    # A2. Troca geracao de id: url do video -> id unico por conteudo + indice
    old_id = """        val id = try { item.url.orEmpty().ifBlank { text.hashCode().toString() } } catch (_: Exception) { text.hashCode().toString() }"""
    new_id = """        // FIX crash Key already used: item.url de comentario E A URL DO VIDEO, igual pra todos.
        // Id tem que ser unico por comentario: videoId + indice + hash do conteudo.
        val contentHash = (handle + "|" + text + "|" + time).hashCode()
        val id = if (videoId.isNotBlank()) "${videoId}_c${index}_${contentHash}" else "c${index}_${contentHash}"
    """
    if old_id in txt:
        txt = txt.replace(old_id, new_id, 1)
        print("OK - YT: id do comentario virou unico")
    elif "videoId}_c${index}" in txt or "videoId}_c" in txt:
        print("OK - ja tem id unico")
    else:
        print("AVISO - linha id nao achada exata, procurando por 'val id = try { item.url'")
        m = re.search(r"        val id = try \{ item\.url.*?\n", txt)
        if m:
            txt = txt[:m.start()] + new_id + "\n" + txt[m.end():]
            print("OK - YT: id via regex")

    # A3. getVideoComments: map -> mapIndexed + distinctBy
    old_map1 = "val items = initial.items.filterIsInstance<CommentsInfoItem>().map { commentsInfoToYt(it) }.take(pageSize)"
    new_map1 = "val items = initial.items.filterIsInstance<CommentsInfoItem>().mapIndexed { idx, it -> commentsInfoToYt(it, idx, videoId) }.distinctBy { it.id }.take(pageSize)"
    if old_map1 in txt:
        txt = txt.replace(old_map1, new_map1, 1)
        print("OK - YT: getVideoComments mapIndexed + distinctBy")
    elif "mapIndexed" in txt and "distinctBy" in txt:
        print("OK - ja tem mapIndexed")
    else:
        # Fallback regex: qualquer .map { commentsInfoToYt(it) } em getVideoComments
        if ".map { commentsInfoToYt(it) }" in txt:
            txt = txt.replace(".map { commentsInfoToYt(it) }", ".mapIndexed { idx, it -> commentsInfoToYt(it, idx, videoId) }.distinctBy { it.id }")
            print("OK - YT: map -> mapIndexed via fallback (todas)")

    # A4. getMoreVideoComments: mesmo fix, com offset pra nao colidir com pagina anterior
    old_map2 = "val items = page.items.filterIsInstance<CommentsInfoItem>().map { commentsInfoToYt(it) }.take(pageSize)"
    new_map2 = "val items = page.items.filterIsInstance<CommentsInfoItem>().mapIndexed { idx, it -> commentsInfoToYt(it, idx + 1000, videoId) }.distinctBy { it.id }.take(pageSize)"
    if old_map2 in txt:
        txt = txt.replace(old_map2, new_map2, 1)
        print("OK - YT: getMore mapIndexed + distinctBy")
    elif txt.count("mapIndexed") >= 2:
        print("OK - ja tem mapIndexed nas 2")
    else:
        # Se o fallback A3 ja trocou as 2, ok. Se ainda tem map simples, tenta de novo
        if ".map { commentsInfoToYt(it) }" in txt:
            txt = txt.replace(".map { commentsInfoToYt(it) }", ".mapIndexed { idx, it -> commentsInfoToYt(it, idx + 1000, videoId) }.distinctBy { it.id }")
            print("OK - YT: getMore via fallback")
    write(p, YT, txt, orig)

# ============ B. VzComments.kt - chave unica com indice ============
VC = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzComments.kt"
p, txt = read(VC)
if txt is not None:
    orig = txt
    old_items = "items(sorted, key = { it.id }) { comment ->"
    new_items = "itemsIndexed(sorted, key = { idx, c -> c.id + \"#\" + idx }) { _, comment ->"
    cnt = txt.count(old_items)
    if cnt > 0:
        txt = txt.replace(old_items, new_items)
        print(f"OK - VzComments: {cnt}x items -> itemsIndexed com #idx (nunca repete)")
    elif "itemsIndexed(sorted" in txt:
        print("OK - ja tem itemsIndexed")
    else:
        print("AVISO - items(sorted) nao achado, procurando variacao")
        # Variacao: items(sorted, key = { it.id }) com espacos diferentes
        txt2, n = re.subn(r"items\(sorted,\s*key\s*=\s*\{\s*it\.id\s*\}\)\s*\{\s*comment\s*->", 'itemsIndexed(sorted, key = { idx, c -> c.id + "#" + idx }) { _, comment ->', txt)
        if n:
            txt = txt2
            print(f"OK - VzComments via regex: {n}x")
        else:
            print("ERRO - nao achei items em VzComments, verifica manual")
    # Import itemsIndexed se precisar (LazyColumn itemsIndexed precisa de import)
    if "itemsIndexed" in txt and "import androidx.compose.foundation.lazy.itemsIndexed" not in txt:
        if "import androidx.compose.foundation.lazy.items" in txt:
            txt = txt.replace("import androidx.compose.foundation.lazy.items\n", "import androidx.compose.foundation.lazy.items\nimport androidx.compose.foundation.lazy.itemsIndexed\n", 1)
            print("OK - VzComments: import itemsIndexed")
    write(p, VC, txt, orig)

# ============ C. ShortsViewModel.kt ============
SVM = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
p, txt = read(SVM)
if txt is not None:
    orig = txt
    # C1. State ganha commentsTotalCount
    if "commentsTotalCount" not in txt:
        old_state = "    val commentsVideoId: String? = null,\n"
        new_state = "    val commentsVideoId: String? = null,\n    val commentsTotalCount: Long? = null,\n"
        if old_state in txt:
            txt = txt.replace(old_state, new_state, 1)
            print("OK - SVM: state ganha commentsTotalCount")
        else:
            # Regex fallback
            txt2, n = re.subn(r"(val commentsVideoId: String\? = null,\n)", r"\1    val commentsTotalCount: Long? = null,\n", txt, count=1)
            if n:
                txt = txt2
                print("OK - SVM: commentsTotalCount via regex")
    else:
        print("OK - ja tem commentsTotalCount")
    # C2. loadComments salva totalCount + dedupa
    old_load = "            _state.update { it.copy(isCommentsLoading = false, comments = page.comments, hasMoreComments = page.hasMore, commentsError = null) }"
    new_load = "            _state.update { it.copy(isCommentsLoading = false, comments = page.comments.distinctBy { c -> c.id }, hasMoreComments = page.hasMore, commentsError = null, commentsTotalCount = page.totalCount ?: it.commentsTotalCount) }"
    if old_load in txt:
        txt = txt.replace(old_load, new_load, 1)
        print("OK - SVM: loadComments salva totalCount + dedupa")
    elif "commentsTotalCount = page.totalCount" in txt:
        print("OK - ja tem totalCount em loadComments")
    else:
        # Fallback regex: qualquer _state.update com comments = page.comments
        m = re.search(r"_state\.update \{ it\.copy\(isCommentsLoading = false, comments = page\.comments, hasMoreComments = page\.hasMore, commentsError = null\) \}", txt)
        if m:
            txt = txt[:m.start()] + "_state.update { it.copy(isCommentsLoading = false, comments = page.comments.distinctBy { c -> c.id }, hasMoreComments = page.hasMore, commentsError = null, commentsTotalCount = page.totalCount ?: it.commentsTotalCount) }" + txt[m.end():]
            print("OK - SVM: loadComments via regex")
        else:
            print("AVISO - loadComments update nao achado exato")
    # C3. loadMoreComments dedupa
    old_more = "_state.update { it.copy(isCommentsLoading = false, comments = it.comments + page.comments, hasMoreComments = page.hasMore) }"
    new_more = "_state.update { st -> val seen = st.comments.map { c -> c.id }.toSet(); val fresh = page.comments.filter { c -> c.id !in seen }; st.copy(isCommentsLoading = false, comments = st.comments + fresh, hasMoreComments = page.hasMore, commentsTotalCount = page.totalCount ?: st.commentsTotalCount) }"
    if old_more in txt:
        txt = txt.replace(old_more, new_more, 1)
        print("OK - SVM: loadMore dedupa")
    elif "val fresh = page.comments.filter" in txt:
        print("OK - ja tem dedup em loadMore")
    else:
        print("AVISO - loadMore update nao achado exato")
    # C4. prefetchCommentsCount + chamada em onPageSettled
    if "fun prefetchCommentsCount" not in txt:
        anchor = "fun loadMoreComments() {"  # sem indent: funciona com ou sem 4 espacos
        block = """    /** Busca total de comentarios + 1a pagina em background quando o Short assenta.
      *  Assim o numero aparece abaixo do icone SEM abrir a sheet, e quando abrir ja ta em cache.
      *  Nao mexe em isCommentsLoading pra nao mostrar spinner na tela do Short. */
    fun prefetchCommentsCount(videoId: String) {
        val st = _state.value
        if (st.commentsVideoId == videoId && st.commentsTotalCount != null && st.comments.isNotEmpty()) return
        viewModelScope.launch {
            val page = runCatching { musicRepository.getVideoComments(videoId) }.getOrNull() ?: return@launch
            // So atualiza se ainda for o mesmo video que esta na tela
            if (_state.value.index !in items.indices) return@launch
            if (items.getOrNull(_state.value.index)?.id != videoId) return@launch
            _state.update { cur ->
                if (cur.commentsVideoId == videoId && cur.comments.isNotEmpty()) cur.copy(commentsTotalCount = page.totalCount ?: cur.commentsTotalCount)
                else cur.copy(comments = page.comments.distinctBy { c -> c.id }, hasMoreComments = page.hasMore, commentsVideoId = videoId, commentsTotalCount = page.totalCount ?: cur.commentsTotalCount)
            }
        }
    }

"""
        if anchor in txt:
            txt = txt.replace(anchor, block + anchor, 1)
            print("OK - SVM: prefetchCommentsCount criado")
        else:
            print("ERRO - anchor loadMoreComments nao achado")
    else:
        print("OK - ja tem prefetchCommentsCount")
    # C5. Chama prefetch no onPageSettled (depois de prefetchAround)
    if "prefetchCommentsCount(track.id)" not in txt:
        if "prefetchAround(index)" in txt:
            txt = txt.replace("prefetchAround(index)", "prefetchAround(index)\n        prefetchCommentsCount(track.id)", 1)
            print("OK - SVM: onPageSettled chama prefetchCommentsCount")
        else:
            print("AVISO - prefetchAround nao achado, prefetch nao ligado")
    else:
        print("OK - ja chama prefetchCommentsCount")
    write(p, SVM, txt, orig)

# ============ D. ShortsScreen.kt - label usa totalCount ============
SS = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
p, txt = read(SS)
if txt is not None:
    orig = txt
    # D1. Label abaixo do icone
    old_label = "label = state.info?.commentCount?.let { formatPlainCount(it) } ?: \"\","
    new_label = "label = (state.commentsTotalCount ?: state.info?.commentCount)?.let { formatPlainCount(it) } ?: \"\","
    if old_label in txt:
        txt = txt.replace(old_label, new_label, 1)
        print("OK - ShortsScreen: icone usa commentsTotalCount ?: info.commentCount")
    elif "state.commentsTotalCount ?: state.info?.commentCount" in txt:
        print("OK - ja tem label com totalCount")
    else:
        print("AVISO - label do icone nao achado exato")
    # D2. Label da sheet
    old_sheet_label = "commentCountLabel = state.info?.commentCount?.let { formatPlainCount(it) } ?: \"\""
    new_sheet_label = "commentCountLabel = (state.commentsTotalCount ?: state.info?.commentCount)?.let { formatPlainCount(it) } ?: \"\""
    if old_sheet_label in txt:
        txt = txt.replace(old_sheet_label, new_sheet_label, 1)
        print("OK - ShortsScreen: sheet usa commentsTotalCount")
    elif "commentsTotalCount ?: state.info?.commentCount" in txt and "commentCountLabel" in txt:
        print("OK - ja tem sheet com totalCount")
    else:
        print("AVISO - label da sheet nao achado (pode ja estar com totalCount)")
    write(p, SS, txt, orig)

print("")
print("=== FIM edit-14.py ===")
print("Testa: 1) Abre Short, espera 1s, o numero abaixo do icone de comentario tem que aparecer.")
print("2) Abre comentarios, nao pode crashar, tem que listar sem repetir.")
print("3) Rola comentarios ate o fim, Carregar mais nao pode duplicar nem crashar.")
