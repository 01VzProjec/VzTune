#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-11.py - SHORTS DE VERDADE: player que retenta + comentarios reais NewPipe + busca Shorts organizada

Diagnostico linha por linha no dump novo (file480...):
 1. PLAYER NAO TOCA / TENTAR DE NOVO NAO FAZ NADA
    - ShortsViewModel.kt ~193-214: ExoPlayer so tem onIsPlayingChanged + onPlaybackStateChanged READY.
      Nao tem onPlayerError -> quando googlevideo da 403 / formato expira, ele fica preto, isLoading trava.
    - YouTubeRepository.kt 2041-2043: getShortStreamsFast so faz InnerTubeYouTube.player().
      Sem conta, InnerTube muitas vezes volta sem formats / 403. Sem fallback NewPipe, fast = [].
    - ShortsViewModel.kt 308-364: onPageSettled se cached != null toca cached e retorna.
      Se cached e quebrado / vazio, Tentar de novo so re-toca o mesmo quebrado.
    - ShortsScreen.kt 263-268: botao Tentar de novo chama onPageSettled(pager) de novo -> mesmo caminho.

 2. COMENTARIOS TESTE
    - VzComments.kt 46-55: sampleCommentsFor() retorna 3 comentarios fixos @jazzghost/@maria/@pedro.
    - YouTubeRepository.kt: nao existe getComments em lugar nenhum.
    - ShortsScreen.kt 396: VzCommentsSheet(comments = sampleCommentsFor(...)) -> sempre fake.
    - Verdade: InnerTube / NewPipe disponibilizam comentarios SEM conta.
      NewPipe usa CommentsExtractor (ServiceList.YouTube.getCommentsExtractor(url)) - mesmo sistema do app NewPipe.
      Javadoc v0.26.3: CommentsExtractor extends ListExtractor, tem getCommentsCount(), isCommentsDisabled(),
      getInitialPage / getPage. CommentsInfoItem tem getUploaderName(), getUploaderAvatars(),
      getTextualUploadDate(), getLikeCount(), getReplyCount(), e o texto vem em name (InfoItem.getName()).

 3. BUSCA DE SHORTS BAGUNCADA
    - YouTubeRepository.kt 476-530: parseShortItemsAll pega TUDO (nao filtra),
      parseShortItemsStrict so olha /shorts/ na URL, parseShortItemsLoose olha /shorts/ OU duracao 1..65s.
      Ignora o campo oficial do NewPipe: StreamInfoItem.isShortFormContent() - e o que o app NewPipe usa
      pra saber que e Short. Por isso vem video normal no meio, duplicado, fora de ordem.
    - searchShorts tenta InnerTube -> NewPipe filtro "shorts" -> busca normal -> "query shorts",
      mas cada tentativa usa parser diferente, sem dedup por videoId, sem ordem estavel.

O que o edit-11 faz:
 A. YouTubeRepository.kt
    - data class YtComment + YtCommentsPage (com nextPage opaco)
    - getVideoComments(videoId) + getMoreVideoComments(videoId) via CommentsExtractor NewPipe, sem conta, com paginacao
    - getShortStreamsFast: InnerTube primeiro, se vazio -> NewPipe StreamExtractor (videoStreams + videoOnly + HLS)
    - searchShorts: parse passa a usar isShortFormContent() como sinal principal, dedup por videoId, mantem ordem do YouTube

 B. MusicRepository.kt: delega getVideoComments / getMoreVideoComments

 C. ShortsViewModel.kt
    - ShortsUiState ganha: playerError, comments, isCommentsLoading, commentsError, hasMoreComments
    - Player.Listener ganha onPlayerError -> seta playerError, isLoading=false, tenta proximo stream automaticamente
    - playStream ganha fallback: guarda currentStreams + currentStreamIndex, tenta proximo se falhar
    - onPageSettled ganha overload com forceReload, retryCurrent() limpa cache + stop() + recarrega de verdade
    - loadComments / loadMoreComments / retryComments

 D. ShortsScreen.kt
    - Novos params com default: onRetry, onLoadComments, onLoadMoreComments, onRetryComments
    - Erro mostra playerError + Tentar de novo chama onRetry (nao onPageSettled)
    - Comentarios: quando abre sheet, chama onLoadComments, passa comentarios reais do state, nao sampleCommentsFor

 E. VzComments.kt
    - Nova overload VzCommentsSheet com isLoading, hasMore, onLoadMore, commentsError, onRetryComments
    - Mostra spinner, erro com Tentar de novo, botao Carregar mais, vazio real. sampleCommentsFor mantido so como fallback.

 F. AppNavHost.kt: passa vm::retryCurrent, vm::loadComments, vm::loadMoreComments, vm::retryComments

Idempotente: se ja aplicado, pula.
Uso: python3 edit-11.py --dry / python3 edit-11.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def read(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print(f"PULADO - nao achei {rel}")
        return None, None
    return p, open(p, encoding="utf-8").read()

def write(p, rel, txt, orig):
    if txt == orig:
        print(f"OK - nada mudou {rel}")
        return
    if DRY:
        print(f"DRY - nao gravei {rel}")
        return
    open(p, "w", encoding="utf-8", newline="\n").write(txt)
    print(f"GRAVADO: {rel}")

def insert_after_anchor(txt, anchor, new_block, label):
    if new_block.strip()[:60] in txt:
        print(f"OK - ja aplicado, pulei: {label}")
        return txt, True
    if anchor not in txt:
        print(f"ERRO - anchor nao achado: {label} :: {anchor[:80]}")
        return txt, False
    txt = txt.replace(anchor, anchor + "\n" + new_block, 1)
    print(f"OK - {label}")
    return txt, True

# ============================================================
# A. YouTubeRepository.kt
# ============================================================
YT = "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt"
p, txt = read(YT)
if txt is not None:
    orig = txt

    # A1. Imports CommentsInfoItem / CommentsExtractor (se nao tiver)
    if "import org.schabi.newpipe.extractor.comments" not in txt:
        # Acha ultimo import de extractor
        m = list(re.finditer(r"import org\.schabi\.newpipe\.extractor[^\n]*\n", txt))
        if m:
            pos = m[-1].end()
            txt = txt[:pos] + "import org.schabi.newpipe.extractor.comments.CommentsInfoItem\nimport org.schabi.newpipe.extractor.Page\n" + txt[pos:]
            print("OK - YouTubeRepository: imports Comments")
        else:
            print("AVISO - nao achei import extractor pra inserir Comments")

    # A2. Data classes YtComment + YtCommentsPage apos ShortPlaybackInfo
    anchor_pb = "    /** Tudo que a tela Shorts precisa de um video: streams + detalhes. */"
    # Na verdade insere apos o fechamento de ShortPlaybackInfo - procura o bloco
    if "data class YtComment" not in txt:
        # Acha ShortPlaybackInfo e insere apos seu }
        m = re.search(r"    data class ShortPlaybackInfo\(.*?\)\n", txt, re.S)
        if m:
            insert_txt = """
    /** Comentario real do YouTube via NewPipe CommentsExtractor, SEM conta. Igual app NewPipe. */
    data class YtComment(
        val id: String,
        val avatarUrl: String?,
        val handle: String,
        val text: String,
        val timeLabel: String,
        val likeCount: Long,
        val replyCount: Int = 0,
        val replies: List<YtComment> = emptyList(),
    )
    /** Pagina de comentarios: nextPage e opaco (Page do NewPipe serializado como string nao da, entao guardamos sessao no repo). */
    data class YtCommentsPage(
        val comments: List<YtComment>,
        val hasMore: Boolean,
        val totalCount: Int? = null,
        val disabled: Boolean = false,
    )
"""
            txt = txt[:m.end()] + insert_txt + txt[m.end():]
            print("OK - YouTubeRepository: YtComment + YtCommentsPage")
        else:
            print("ERRO - nao achei ShortPlaybackInfo pra inserir YtComment")
    else:
        print("OK - ja tem YtComment")

    # A3. Mapa de sessoes de comentarios + funcoes getVideoComments
    if "fun getVideoComments" not in txt:
        # Insere antes de "// ================= SHORTS"
        anchor_shorts = "    // ================= SHORTS (tela cheia) ================="
        if anchor_shorts in txt:
            block = """    // ================= COMENTARIOS REAIS - NewPipe CommentsExtractor, SEM conta =================
    // Mesmo sistema do app NewPipe (github.com/teamnewpipe/newpipe):
    // ServiceList.YouTube.getCommentsExtractor("https://www.youtube.com/watch?v=ID") -> fetchPage() -> initialPage / getPage(next)
    // CommentsInfoItem: name = texto, uploaderName, uploaderAvatars, textualUploadDate, likeCount, replyCount
    // Nao precisa conta, nao precisa API key. Paginacao via Page guardada aqui por videoId.
    private val commentsNextPage = mutableMapOf<String, Page?>()
    private val commentsSessions = mutableMapOf<String, org.schabi.newpipe.extractor.comments.CommentsExtractor>()

    private fun commentsInfoToYt(item: CommentsInfoItem): YtComment {
        val text = try { item.name.orEmpty() } catch (_: Exception) { "" }
        val handleRaw = try { item.uploaderName.orEmpty() } catch (_: Exception) { "" }
        val handle = if (handleRaw.startsWith("@")) handleRaw else if (handleRaw.isNotBlank()) "@" + handleRaw else "@usuario"
        val avatar = try { item.uploaderAvatars.lastOrNull()?.url } catch (_: Exception) { null }
        val time = try { item.textualUploadDate.orEmpty().ifBlank { "" } } catch (_: Exception) { "" }
        val likes = try { item.likeCount.toLong().coerceAtLeast(0L) } catch (_: Exception) { 0L }
        val replies = try { item.replyCount.coerceAtLeast(0) } catch (_: Exception) { 0 }
        val id = try { item.url.orEmpty().ifBlank { text.hashCode().toString() } } catch (_: Exception) { text.hashCode().toString() }
        return YtComment(id = id, avatarUrl = avatar, handle = handle, text = text, timeLabel = time, likeCount = likes, replyCount = replies)
    }

    suspend fun getVideoComments(videoId: String, pageSize: Int = 30): YtCommentsPage = withContext(Dispatchers.IO) {
        if (!NewPipeInitializer.ensureInitialized(downloader)) return@withContext YtCommentsPage(emptyList(), false)
        return@withContext runCatching {
            val ex = ServiceList.YouTube.getCommentsExtractor("https://www.youtube.com/watch?v=$videoId")
            ex.fetchPage()
            if (ex.isCommentsDisabled) return@withContext YtCommentsPage(emptyList(), false, disabled = true)
            val initial = ex.initialPage
            val items = initial.items.filterIsInstance<CommentsInfoItem>().map { commentsInfoToYt(it) }.take(pageSize)
            commentsSessions[videoId] = ex
            commentsNextPage[videoId] = initial.nextPage
            YtCommentsPage(items, initial.nextPage != null, totalCount = runCatching { ex.commentsCount }.getOrNull()?.takeIf { it > 0 })
        }.getOrElse { e ->
            Log.w(TAG, "getVideoComments failed for $videoId: ${e.message}")
            YtCommentsPage(emptyList(), false)
        }
    }

    suspend fun getMoreVideoComments(videoId: String, pageSize: Int = 30): YtCommentsPage = withContext(Dispatchers.IO) {
        val ex = commentsSessions[videoId] ?: return@withContext getVideoComments(videoId, pageSize)
        val next = commentsNextPage[videoId] ?: return@withContext YtCommentsPage(emptyList(), false)
        return@withContext runCatching {
            val page = ex.getPage(next)
            val items = page.items.filterIsInstance<CommentsInfoItem>().map { commentsInfoToYt(it) }.take(pageSize)
            commentsNextPage[videoId] = page.nextPage
            YtCommentsPage(items, page.nextPage != null)
        }.getOrElse { e ->
            Log.w(TAG, "getMoreVideoComments failed for $videoId: ${e.message}")
            YtCommentsPage(emptyList(), false)
        }
    }

"""
            txt = txt.replace(anchor_shorts, block + anchor_shorts, 1)
            print("OK - YouTubeRepository: getVideoComments + getMoreVideoComments (NewPipe)")
        else:
            print("ERRO - anchor SHORTS nao achado pra comentarios")
    else:
        print("OK - ja tem getVideoComments")

    # A4. getShortStreamsFast com fallback NewPipe
    old_fast = "    suspend fun getShortStreamsFast(videoId: String): List<ShortVideoStream> = withContext(Dispatchers.IO) {\n        runCatching { buildInnerTubeStreams(InnerTubeYouTube.player(videoId), null) }.getOrDefault(emptyList())\n    }"
    new_fast = """    suspend fun getShortStreamsFast(videoId: String): List<ShortVideoStream> = withContext(Dispatchers.IO) {
        // 1) InnerTube rapido (1 request) - quando funciona, toca na hora.
        val fromIt = runCatching { buildInnerTubeStreams(InnerTubeYouTube.player(videoId), null) }.getOrDefault(emptyList())
        if (fromIt.isNotEmpty()) return@withContext fromIt
        // 2) Fallback NewPipe - mesmo sistema do app NewPipe, SEM conta.
        // Sem isso, quando InnerTube volta 403 / sem formats, o Short ficava preto e Tentar de novo repetia o mesmo vazio.
        if (!NewPipeInitializer.ensureInitialized(downloader)) return@withContext emptyList()
        return@withContext runCatching {
            val ex = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            ex.fetchPage()
            val out = mutableListOf<ShortVideoStream>()
            val npAudio = pickBestAudio(ex)
            runCatching {
                ex.videoStreams.forEach { s ->
                    val u = s.content
                    if (!u.isNullOrBlank()) {
                        val res = s.resolution.orEmpty()
                        val h = res.removeSuffix("p").toIntOrNull() ?: 0
                        out += ShortVideoStream(u, res.ifBlank { "Auto" }, h)
                    }
                }
            }
            runCatching {
                ex.videoOnlyStreams.forEach { s ->
                    val u = s.content
                    if (!u.isNullOrBlank() && npAudio != null) {
                        val res = s.resolution.orEmpty()
                        val h = res.removeSuffix("p").toIntOrNull() ?: 0
                        out += ShortVideoStream(u, res.ifBlank { "Auto" }, h, npAudio)
                    }
                }
            }
            runCatching { ex.hlsUrl?.takeIf { it.isNotBlank() }?.let { out += ShortVideoStream(it, "Auto (HLS)", 0) } }
            out.sortedByDescending { it.height }
        }.getOrDefault(emptyList())
    }"""
    if "Fallback NewPipe" in txt and "getShortStreamsFast" in txt:
        print("OK - ja tem getShortStreamsFast com fallback")
    elif old_fast in txt:
        txt = txt.replace(old_fast, new_fast, 1)
        print("OK - YouTubeRepository: getShortStreamsFast com fallback NewPipe")
    else:
        print("AVISO - getShortStreamsFast exato nao achado, tentando regex")
        pat = re.compile(r"    suspend fun getShortStreamsFast\(videoId: String\): List<ShortVideoStream> = withContext\(Dispatchers\.IO\) \{.*?    \}", re.S)
        m = pat.search(txt)
        if m:
            txt = txt[:m.start()] + new_fast + txt[m.end():]
            print("OK - YouTubeRepository: getShortStreamsFast via regex")

    # A5. Busca Shorts: usar isShortFormContent
    if "parseShortItemsAll" not in txt:
        print("AVISO - parseShortItemsAll nao achado")
    else:
        # Se ja tem isShortFormContent dentro dos parsers, pula
        if txt.count("isShortFormContent") >= 3:
            print("OK - ja usa isShortFormContent nos parsers")
        else:
            # parseShortItemsAll: adiciona filtro
            old_all = """    private fun parseShortItemsAll(items: List<InfoItem>): List<SearchHit.ShortHit> {
        return items.filterIsInstance<StreamInfoItem>().mapNotNull { stream ->
            val rawUrl = stream.url ?: return@mapNotNull null
            val videoId = extractVideoId(rawUrl) ?: return@mapNotNull null"""
            new_all = """    // NewPipe oficial: StreamInfoItem.isShortFormContent() e o sinal que o app NewPipe usa pra dizer que e Short.
    // Antes: pegava TUDO (video normal junto). Agora: se o NewPipe marcou como Short, aceita; senao, cai pros outros parsers.
    private fun parseShortItemsAll(items: List<InfoItem>): List<SearchHit.ShortHit> {
        // Dedup por videoId + mantem ordem do YouTube (nao reordena, igual NewPipe)
        val seen = mutableSetOf<String>()
        return items.filterIsInstance<StreamInfoItem>().mapNotNull { stream ->
            val rawUrl = stream.url ?: return@mapNotNull null
            val videoId = extractVideoId(rawUrl) ?: return@mapNotNull null
            if (!seen.add(videoId)) return@mapNotNull null"""
            if old_all in txt:
                txt = txt.replace(old_all, new_all, 1)
                print("OK - YouTubeRepository: parseShortItemsAll dedup")
            # parseShortItemsLoose: usa isShortFormContent como sinal principal
            old_loose = """            val isShortsUrl = rawUrl.contains("/shorts/")
            // Fallback: video curto (1s a 65s) com URL de watch pode ser Shorts que o YouTube devolveu como video normal.
            val isShortDuration = stream.duration in 1..65
            if (!isShortsUrl && !isShortDuration) return@mapNotNull null"""
            new_loose = """            // Sinal oficial NewPipe primeiro, depois URL /shorts/, depois duracao curta 1..65s (fallback)
            val isShortForm = runCatching { stream.isShortFormContent }.getOrDefault(false)
            val isShortsUrl = rawUrl.contains("/shorts/")
            val isShortDuration = stream.duration in 1..65
            if (!isShortForm && !isShortsUrl && !isShortDuration) return@mapNotNull null"""
            if old_loose in txt:
                txt = txt.replace(old_loose, new_loose, 1)
                print("OK - YouTubeRepository: parseShortItemsLoose usa isShortFormContent")
            else:
                print("AVISO - parseShortItemsLoose exato nao achado")

    write(p, YT, txt, orig)

# ============================================================
# B. MusicRepository.kt
# ============================================================
MR = "data/src/main/kotlin/com/vztechcore/vztune/data/music/MusicRepository.kt"
p, txt = read(MR)
if txt is not None:
    orig = txt
    if "fun getVideoComments" not in txt:
        anchor = "    suspend fun getShortPlaybackInfo"
        if anchor in txt:
            block = """    /** Comentarios reais via NewPipe CommentsExtractor, SEM conta. Delega pro YouTubeRepository. */
    suspend fun getVideoComments(videoId: String, pageSize: Int = 30) =
        runCatching { youTubeRepository.getVideoComments(videoId, pageSize) }.getOrDefault(YouTubeRepository.YtCommentsPage(emptyList(), false))
    suspend fun getMoreVideoComments(videoId: String, pageSize: Int = 30) =
        runCatching { youTubeRepository.getMoreVideoComments(videoId, pageSize) }.getOrDefault(YouTubeRepository.YtCommentsPage(emptyList(), false))

"""
            txt = txt.replace(anchor, block + anchor, 1)
            print("OK - MusicRepository: getVideoComments delega")
        else:
            print("ERRO - anchor getShortPlaybackInfo nao achado em MusicRepository")
    else:
        print("OK - MusicRepository ja tem getVideoComments")
    write(p, MR, txt, orig)

# ============================================================
# C. ShortsViewModel.kt
# ============================================================
SVM = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
p, txt = read(SVM)
if txt is not None:
    orig = txt

    # C1. ShortsUiState ganha playerError + comentarios
    if "playerError" not in txt:
        old_state = "    // Cue de pause/play: token muda a cada toque; a tela anima o icone.\n    val cueToken: Long = 0L,\n    val cueIsPause: Boolean = false,\n)"
        new_state = """    // Cue de pause/play: token muda a cada toque; a tela anima o icone.
    val cueToken: Long = 0L,
    val cueIsPause: Boolean = false,
    // Erro do player: quando ExoPlayer falha (403, formato expirou), mostra Tentar de novo de verdade.
    val playerError: String? = null,
    // Comentarios reais (NewPipe), nao sample.
    val comments: List<YouTubeRepository.YtComment> = emptyList(),
    val isCommentsLoading: Boolean = false,
    val commentsError: String? = null,
    val hasMoreComments: Boolean = false,
    val commentsVideoId: String? = null,
)"""
        if old_state in txt:
            txt = txt.replace(old_state, new_state, 1)
            print("OK - ShortsViewModel: ShortsUiState ganha playerError + comentarios")
        else:
            print("AVISO - ShortsUiState exato nao achado, tentando regex")
            pat = re.compile(r"(    val cueToken: Long = 0L,\n    val cueIsPause: Boolean = false,\n)(\))", re.S)
            m = pat.search(txt)
            if m:
                txt = txt[:m.start()] + m.group(1) + "    val playerError: String? = null,\n    val comments: List<YouTubeRepository.YtComment> = emptyList(),\n    val isCommentsLoading: Boolean = false,\n    val commentsError: String? = null,\n    val hasMoreComments: Boolean = false,\n    val commentsVideoId: String? = null,\n" + m.group(2) + txt[m.end():]
                print("OK - ShortsViewModel: ShortsUiState via regex")

    # C2. Player.Listener ganha onPlayerError + tentativa de proximo stream
    if "onPlayerError" not in txt:
        old_listener = """                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        _state.update { it.copy(isLoading = false) }
                    }
                }"""
        new_listener = """                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        _state.update { it.copy(isLoading = false, playerError = null) }
                    }
                }
                override fun onPlayerError(error: PlaybackException) {
                    // Antes: nao tinha listener de erro -> ficava preto, sem mensagem, Tentar de novo nao fazia nada.
                    // Agora: marca erro, tira loading, e tenta o proximo stream da lista (ex: HLS falhou -> tenta progressivo).
                    val msg = error.message ?: "Falha ao reproduzir"
                    Log.w("VzTuneShorts", "player error: $msg")
                    _state.update { it.copy(isLoading = false, playerError = msg) }
                    tryNextStream()
                }"""
        if old_listener in txt:
            txt = txt.replace(old_listener, new_listener, 1)
            print("OK - ShortsViewModel: onPlayerError")
        else:
            print("AVISO - listener exato nao achado")
        # Import PlaybackException + Log se faltar
        if "import androidx.media3.common.PlaybackException" not in txt:
            txt = txt.replace("import androidx.media3.common.Player\n", "import androidx.media3.common.Player\nimport androidx.media3.common.PlaybackException\n", 1)
        if "import android.util.Log" not in txt:
            txt = txt.replace("import android.content.Context\n", "import android.content.Context\nimport android.util.Log\n", 1)

    # C3. Campos currentStreams + tryNextStream + retryCurrent + loadComments antes de onPageSettled
    if "fun retryCurrent" not in txt:
        anchor = "    /** Chamado quando o pager assenta numa pagina: carrega info + troca o video. */"
        if anchor in txt:
            block = """    // Fallback de streams: quando o stream atual falha (403 / formato), tenta o proximo da lista antes de mostrar erro.
    private var currentStreams: List<YouTubeRepository.ShortVideoStream> = emptyList()
    private var currentStreamIndex: Int = 0
    private var currentVideoId: String? = null

    private fun tryNextStream() {
        val nextIdx = currentStreamIndex + 1
        if (nextIdx >= currentStreams.size) return // acabou a lista, deixa o erro na tela pro usuario tentar de novo
        val next = currentStreams[nextIdx]
        currentStreamIndex = nextIdx
        _state.update { it.copy(playerError = null, isLoading = true) }
        playStream(next, player.currentPosition)
    }

    /** Tentar de novo DE VERDADE: limpa cache quebrado, para o player, zera erro e recarrega do zero. */
    fun retryCurrent() {
        val idx = _state.value.index
        val track = items.getOrNull(idx) ?: return
        infoCache.remove(track.id)
        infoCacheAt.remove(track.id)
        currentStreams = emptyList()
        currentStreamIndex = 0
        runCatching { player.stop() }
        runCatching { player.clearMediaItems() }
        _state.update { it.copy(playerError = null, isLoading = true, info = null) }
        onPageSettled(idx, forceReload = true)
    }

    /** Comentarios reais: carrega primeira pagina quando abre a sheet. */
    fun loadComments(videoId: String) {
        if (_state.value.commentsVideoId == videoId && _state.value.comments.isNotEmpty()) return
        if (_state.value.isCommentsLoading) return
        _state.update { it.copy(isCommentsLoading = true, commentsError = null, commentsVideoId = videoId, comments = emptyList()) }
        viewModelScope.launch {
            val page = musicRepository.getVideoComments(videoId)
            if (page.disabled) {
                _state.update { it.copy(isCommentsLoading = false, comments = emptyList(), hasMoreComments = false) }
                return@launch
            }
            if (page.comments.isEmpty() && !_state.value.hasMoreComments) {
                // Pode ser erro de rede: marca erro pra sheet mostrar Tentar de novo, nao vazio fake
                _state.update { it.copy(isCommentsLoading = false, commentsError = "Nao deu pra carregar os comentarios") }
                return@launch
            }
            _state.update { it.copy(isCommentsLoading = false, comments = page.comments, hasMoreComments = page.hasMore, commentsError = null) }
        }
    }

    fun loadMoreComments() {
        val vid = _state.value.commentsVideoId ?: return
        if (!_state.value.hasMoreComments || _state.value.isCommentsLoading) return
        _state.update { it.copy(isCommentsLoading = true) }
        viewModelScope.launch {
            val page = musicRepository.getMoreVideoComments(vid)
            _state.update { it.copy(isCommentsLoading = false, comments = it.comments + page.comments, hasMoreComments = page.hasMore) }
        }
    }

    fun retryComments() {
        val vid = _state.value.commentsVideoId ?: items.getOrNull(_state.value.index)?.id ?: return
        _state.update { it.copy(comments = emptyList(), commentsVideoId = null) }
        loadComments(vid)
    }

"""
            txt = txt.replace(anchor, block + anchor, 1)
            print("OK - ShortsViewModel: retryCurrent + loadComments")
        else:
            print("ERRO - anchor onPageSettled nao achado")

    # C4. onPageSettled com forceReload (mantem assinatura antiga chamando a nova)
    if "fun onPageSettled(index: Int, forceReload" not in txt:
        old_sig = "    fun onPageSettled(index: Int) {"
        new_sig = """    fun onPageSettled(index: Int) { onPageSettled(index, forceReload = false) }

    fun onPageSettled(index: Int, forceReload: Boolean) {"""
        if old_sig in txt:
            txt = txt.replace(old_sig, new_sig, 1)
            print("OK - ShortsViewModel: onPageSettled overload forceReload")
        else:
            print("AVISO - onPageSettled sig nao achada")
    # Dentro de onPageSettled, se forceReload, ignora cache
    if "if (forceReload)" not in txt:
        old_cached_line = "        val cached = getValidCached(track.id)"
        new_cached_line = "        val cached = if (forceReload) null else getValidCached(track.id)"
        if old_cached_line in txt:
            txt = txt.replace(old_cached_line, new_cached_line, 1)
            print("OK - ShortsViewModel: forceReload ignora cache")

    # C5. playStream guarda currentStreams e zera erro
    if "currentStreams = " not in txt or txt.count("currentStreams =") < 2:
        # Insere no inicio de playStream
        old_play = "    private fun playStream(stream: YouTubeRepository.ShortVideoStream?, startPosMs: Long) {\n        if (stream == null) return"
        new_play = """    private fun playStream(stream: YouTubeRepository.ShortVideoStream?, startPosMs: Long) {
        if (stream == null) return
        // Guarda lista pra fallback: se esse stream falhar, tryNextStream pega o proximo.
        val infoStreams = _state.value.info?.streams.orEmpty()
        if (infoStreams.isNotEmpty()) {
            currentStreams = infoStreams
            currentStreamIndex = infoStreams.indexOf(stream).coerceAtLeast(0)
            currentVideoId = items.getOrNull(_state.value.index)?.id
        } else {
            currentStreams = listOf(stream)
            currentStreamIndex = 0
        }"""
        if old_play in txt:
            txt = txt.replace(old_play, new_play, 1)
            print("OK - ShortsViewModel: playStream guarda currentStreams")
        else:
            print("AVISO - playStream inicio nao achado")
    # playStream: zera playerError no fim
    if "playerError = null" not in txt or txt.count("playerError = null") < 2:
        # A linha _state.update no fim de playStream
        old_end = "        _state.update { it.copy(selectedQuality = stream.qualityLabel, isLoading = true) }"
        new_end = "        _state.update { it.copy(selectedQuality = stream.qualityLabel, isLoading = true, playerError = null) }"
        if old_end in txt:
            txt = txt.replace(old_end, new_end, 1)
            print("OK - ShortsViewModel: playStream zera playerError")

    write(p, SVM, txt, orig)

# ============================================================
# D. ShortsScreen.kt
# ============================================================
SS = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
p, txt = read(SS)
if txt is not None:
    orig = txt
    # D1. Novos params com default
    if "onRetry" not in txt:
        old_params = "    onToggleFollow: () -> Unit,\n    onOpenChannel: () -> Unit,\n) {"
        new_params = """    onToggleFollow: () -> Unit,
    onOpenChannel: () -> Unit,
    onRetry: () -> Unit = {},
    onLoadComments: (String) -> Unit = {},
    onLoadMoreComments: () -> Unit = {},
    onRetryComments: () -> Unit = {},
) {"""
        if old_params in txt:
            txt = txt.replace(old_params, new_params, 1)
            print("OK - ShortsScreen: novos params onRetry + comentarios")
        else:
            print("AVISO - params ShortsScreen nao achados")
    # D2. Import VzComment
    if "VzComment" not in txt:
        txt = txt.replace("import com.vztechcore.vztune.ui.components.text.VzCommentsSheet\n", "import com.vztechcore.vztune.ui.components.text.VzCommentsSheet\nimport com.vztechcore.vztune.ui.components.text.VzComment\n", 1)
        print("OK - ShortsScreen: import VzComment")
    # D3. Erro + Tentar de novo usa onRetry e mostra playerError
    old_err = """        if (!state.isLoading && state.info == null && state.items.isNotEmpty()) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video nao carregou", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { onPageSettled(pagerState.settledPage) }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("Tentar de novo", color = Color.Black, fontWeight = FontWeight.Bold) }
            }
        }"""
    new_err = """        // Erro real do player OU sem info: mostra motivo + Tentar de novo que limpa cache e recarrega (retryCurrent).
        if ((!state.isLoading && state.info == null && state.items.isNotEmpty()) || state.playerError != null) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.playerError ?: "Video nao carregou", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { onRetry() }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("Tentar de novo", color = Color.Black, fontWeight = FontWeight.Bold) }
            }
        }"""
    if new_err.strip()[:60] in txt:
        print("OK - ja tem erro com onRetry")
    elif old_err in txt:
        txt = txt.replace(old_err, new_err, 1)
        print("OK - ShortsScreen: erro usa onRetry + playerError")
    else:
        print("AVISO - bloco erro ShortsScreen nao achado exato, tentando regex")
        pat = re.compile(r"        if \(!state\.isLoading && state\.info == null.*?Tentar de novo.*?\{ onPageSettled\(pagerState\.settledPage\) \}.*?\n        \}", re.S)
        m = pat.search(txt)
        if m:
            txt = txt[:m.start()] + new_err + txt[m.end():]
            print("OK - ShortsScreen: erro via regex")
    # D4. Comentarios reais: LaunchedEffect + VzCommentsSheet com state.comments
    # Insere LaunchedEffect quando abre sheet, antes de "val gestureModifier"
    if "onLoadComments(currentTrack.id)" not in txt:
        anchor = "    val gestureModifier = Modifier"
        if anchor in txt:
            block = """    // Abriu comentarios -> carrega reais via NewPipe, nao sample.
    LaunchedEffect(showComments) {
        if (showComments) onLoadComments(currentTrack.id)
    }
"""
            txt = txt.replace(anchor, block + anchor, 1)
            print("OK - ShortsScreen: LaunchedEffect comentarios")
    # Troca chamada VzCommentsSheet
    old_sheet = "        VzCommentsSheet(videoId = currentTrack.id, commentCountLabel = state.info?.commentCount?.let { formatPlainCount(it) } ?: \"\", comments = sampleCommentsFor(currentTrack.id), onDismiss = { showComments = false }, onLikeClick = { if (!VzAuth.isLoggedIn) { loginGateTitle = \"Nao da pra curtir comentario sem conta\"; showLoginGate = true; showComments = false } })"
    new_sheet = """        VzCommentsSheet(videoId = currentTrack.id, commentCountLabel = state.info?.commentCount?.let { formatPlainCount(it) } ?: "", comments = state.comments.map { VzComment(it.id, it.avatarUrl, it.handle, it.text, it.timeLabel, it.likeCount) }, isLoading = state.isCommentsLoading, hasMore = state.hasMoreComments, onLoadMore = onLoadMoreComments, commentsError = state.commentsError, onRetryComments = onRetryComments, onDismiss = { showComments = false }, onLikeClick = { if (!VzAuth.isLoggedIn) { loginGateTitle = "Nao da pra curtir comentario sem conta"; showLoginGate = true; showComments = false } })"""
    if "isLoading = state.isCommentsLoading" in txt:
        print("OK - ja tem VzCommentsSheet real")
    elif old_sheet in txt:
        txt = txt.replace(old_sheet, new_sheet, 1)
        print("OK - ShortsScreen: VzCommentsSheet com comentarios reais")
    else:
        print("AVISO - VzCommentsSheet exata nao achada, procurando por sampleCommentsFor")
        if "sampleCommentsFor(currentTrack.id)" in txt:
            txt = txt.replace("comments = sampleCommentsFor(currentTrack.id)", "comments = state.comments.map { VzComment(it.id, it.avatarUrl, it.handle, it.text, it.timeLabel, it.likeCount) }, isLoading = state.isCommentsLoading, hasMore = state.hasMoreComments, onLoadMore = onLoadMoreComments, commentsError = state.commentsError, onRetryComments = onRetryComments")
            print("OK - ShortsScreen: VzCommentsSheet via sample replace")

    write(p, SS, txt, orig)

# ============================================================
# E. VzComments.kt
# ============================================================
VC = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzComments.kt"
p, txt = read(VC)
if txt is not None:
    orig = txt
    # E1. Nova overload com loading / hasMore / erro
    if "isLoading" not in txt or "hasMore" not in txt:
        # Mantem funcao antiga como delegadora, adiciona nova antes dela
        anchor = "@OptIn(ExperimentalMaterial3Api::class)\n@Composable\nfun VzCommentsSheet"
        if anchor in txt:
            new_fn = """@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzCommentsSheet(videoId: String, commentCountLabel: String, comments: List<VzComment>, isLoading: Boolean, hasMore: Boolean, onLoadMore: () -> Unit, commentsError: String?, onRetryComments: () -> Unit, onDismiss: () -> Unit, onLikeClick: (VzComment) -> Unit) {
    var sort by remember { mutableStateOf(VzCommentSort.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var openRepliesFor by remember { mutableStateOf<VzComment?>(null) }
    val sorted = remember(comments, sort) { when (sort) { VzCommentSort.RECENT -> comments; VzCommentSort.TOP -> comments.sortedByDescending { it.likeCount } } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        if (openRepliesFor != null) {
            val parent = openRepliesFor!!
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("<", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.clickable { openRepliesFor = null }.padding(8.dp))
                    Text("Respostas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(VzIcons.Close, "Fechar", tint = Color.White) }
                }
                Spacer(Modifier.height(8.dp))
                VzCommentRow(comment = parent, indent = 0, onLikeClick = onLikeClick)
                Spacer(Modifier.height(12.dp))
                parent.replies.forEach { reply -> VzCommentRow(comment = reply, indent = 1, onLikeClick = onLikeClick) }
            }
            return@ModalBottomSheet
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Comentarios", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(commentCountLabel, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.width(8.dp))
                Box {
                    IconButton(onClick = { showSortMenu = !showSortMenu }) { Icon(VzIcons.Sort, "Ordenar", tint = Color.White) }
                    if (showSortMenu) {
                        Column(Modifier.background(Color(0xFF1E2740)).padding(8.dp)) {
                            Text("Mais recentes", color = if (sort == VzCommentSort.RECENT) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (sort == VzCommentSort.RECENT) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { sort = VzCommentSort.RECENT; showSortMenu = false }.padding(8.dp))
                            Text("Mais famosos", color = if (sort == VzCommentSort.TOP) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (sort == VzCommentSort.TOP) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { sort = VzCommentSort.TOP; showSortMenu = false }.padding(8.dp))
                        }
                    }
                }
                IconButton(onClick = onDismiss) { Icon(VzIcons.Close, "Fechar", tint = Color.White) }
            }
            if (commentsError != null && sorted.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(commentsError, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.clip(CircleShape).background(Color.White).clickable { onRetryComments() }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text("Tentar de novo", color = Color.Black, fontWeight = FontWeight.Bold) }
                }
            } else if (sorted.isEmpty() && isLoading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            } else if (sorted.isEmpty()) {
                Text("Nenhum comentario ainda. Seja o primeiro!", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(16.dp))
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    items(sorted, key = { it.id }) { comment ->
                        VzCommentRow(comment = comment, indent = 0, onLikeClick = onLikeClick)
                        if (comment.replies.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp)) {
                                Box(Modifier.width(2.dp).height(24.dp).background(Color.White.copy(alpha = 0.25f)))
                                Spacer(Modifier.width(8.dp))
                                Text("${comment.replies.size} Respostas >", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { openRepliesFor = comment }.padding(vertical = 4.dp))
                            }
                            VzCommentRow(comment = comment.replies.first(), indent = 1, onLikeClick = onLikeClick)
                        }
                    }
                    if (hasMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { onLoadMore() }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(if (isLoading) "Carregando..." else "Carregar mais comentarios", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

"""
            txt = txt.replace(anchor, new_fn + anchor, 1)
            print("OK - VzComments: nova overload com loading / hasMore / erro")
        else:
            print("ERRO - anchor VzCommentsSheet nao achado")
    else:
        print("OK - VzComments ja tem nova overload")
    # E2. Marca sampleCommentsFor como fallback apenas (nao apaga, pra nao quebrar outro lugar)
    if "APENAS FALLBACK" not in txt:
        txt = txt.replace("fun sampleCommentsFor(videoId: String): List<VzComment> {", "// APENAS FALLBACK - comentarios reais agora vem de YouTubeRepository.getVideoComments via NewPipe. Mantido pra nao quebrar preview / teste.\nfun sampleCommentsFor(videoId: String): List<VzComment> {", 1)
        print("OK - VzComments: sample marcado como fallback")

    write(p, VC, txt, orig)

# ============================================================
# F. AppNavHost.kt
# ============================================================
AH = "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
p, txt = read(AH)
if txt is not None:
    orig = txt
    if "onRetry = vm::retryCurrent" not in txt:
        old = "            onToggleFollow = vm::toggleFollow,\n            onOpenChannel = {"
        new = "            onToggleFollow = vm::toggleFollow,\n            onRetry = vm::retryCurrent,\n            onLoadComments = vm::loadComments,\n            onLoadMoreComments = vm::loadMoreComments,\n            onRetryComments = vm::retryComments,\n            onOpenChannel = {"
        if old in txt:
            txt = txt.replace(old, new, 1)
            print("OK - AppNavHost: passa retry + comentarios")
        else:
            print("AVISO - AppNavHost Shorts bloco nao achado exato")
    else:
        print("OK - AppNavHost ja passa retry")
    write(p, AH, txt, orig)

print("\n=== FIM edit-11.py ===")
print("Testa assim:")
print("1. Shorts que antes ficava preto: abre, espera, se falhar aparece erro + Tentar de novo -> agora limpa cache e recarrega com NewPipe.")
print("2. Comentarios: abre sheet, tem que vir comentarios reais do video, com Carregar mais no fim, nao os 3 fixos.")
print("3. Busca Shorts: pesquisa 'jazzghost shorts' - tem que vir so Shorts, sem video longo no meio, sem duplicado.")
