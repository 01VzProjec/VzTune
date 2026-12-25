/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vztechcore.vztune.ui.screens.shorts

import kotlinx.coroutines.flow.distinctUntilChanged
import com.vztechcore.vztune.core.domain.music.mergeVerification
import com.vztechcore.vztune.core.domain.music.VerifiedKind
import android.content.Context
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import com.vztechcore.vztune.ui.components.comments.ShortReplyBatch
import com.vztechcore.vztune.ui.components.comments.ShortAuthorProfile
import com.vztechcore.vztune.ui.components.comments.VzComment
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.data.auth.AccountResult
import com.vztechcore.vztune.ui.components.feedback.VzInfoAction
import com.vztechcore.vztune.ui.components.feedback.VzInfoCenter
import com.vztechcore.vztune.ui.components.feedback.vzExtractHttpCode
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DefaultHttpDataSource
import java.io.File
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.common.util.UnstableApi
import android.net.Uri
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.toRoute
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.music.MusicRepository
import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.data.prefs.store.PlayHistoryStore
import com.vztechcore.vztune.data.prefs.store.MostPlayedStore
import com.vztechcore.vztune.data.prefs.store.VzLibraryCache
import com.vztechcore.vztune.data.prefs.store.FavoriteTracksStore
import com.vztechcore.vztune.data.prefs.store.FollowedArtistsStore
import com.vztechcore.vztune.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShortsUiState(
    val channelId: String = "",
    val channelName: String = "",
    val channelAvatarUrl: String? = null,
    val channelHandle: String? = null,
    val items: List<Track> = emptyList(),
    val index: Int = 0,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = true,
    val firstFrame: Boolean = false,
    val isMuted: Boolean = false,
    val speed: Float = 1f,
    val info: YouTubeRepository.ShortPlaybackInfo? = null,
    val selectedQuality: String? = null,
    val qualityMode: String = "auto",
    val isFollowing: Boolean = false,
    val isFavorite: Boolean = false,
    // Cue de pause/play: token muda a cada toque; a tela anima o icone.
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
    val commentsTotalCount: Long? = null,
    val commentsNewest: Boolean = false,
    // Comentarios: curtidas locais (otimistas) + estado do composer.
    val commentLikedIds: Set<String> = emptySet(),
    val commentPosting: Boolean = false,
    val commentPostedSerial: Int = 0,
    val commentPostedVideoId: String? = null,
    val verifiedKind: VerifiedKind = VerifiedKind.NONE,
)

/**
 * Tela Shorts: ExoPlayer PROPRIO (nao toca no PlayerController).
 * O foco de audio (handleAudioFocus = true) pausa a musica principal ao
 * entrar e o release() ao sair devolve o foco -> o MiniPlayer continua
 * exatamente na mesma faixa em que estava.
 */
@HiltViewModel
class ShortsViewModel @Inject constructor(
@ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val followedStore: FollowedArtistsStore,
    private val favoriteTracksStore: FavoriteTracksStore,
    private val libraryHistory: PlayHistoryStore,
    private val libraryMostPlayed: MostPlayedStore,
    private val libraryCache: VzLibraryCache,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<Routes.Shorts>()
    private var items: List<Track> = ShortsFeed.get(route.feedKey)
    private var channelPageJob: Job? = null
    private var accountCheckJob: Job? = null
    private var channelFeedEnded = false

    private fun extendChannelFeed(index: Int) {
        val channelId = route.channelId
        if (!channelId.startsWith("UC") || channelFeedEnded || channelPageJob?.isActive == true) return
        if (index < items.lastIndex - 1) return
        channelPageJob = viewModelScope.launch {
            val page = musicRepository.loadMoreChannelShorts(channelId)
            val merged = (items + page).distinctBy { it.id }
            if (merged.size == items.size) {
                channelFeedEnded = true
            } else {
                items = merged
                _state.update { it.copy(items = merged) }
                prefetchAround(_state.value.index)
            }
        }
    }
    // FIX SINGLETON: infos e cache vivem no ShortsCacheHolder (1 so pro app), nao 1 por ViewModel.
    private val infoCache = ShortsCacheHolder.infoCache
    // ============ SHORTS PREFETCH V2 - JANELA [-2, -1, ATUAL, +1, +2] ============
    // Teu esquema: estando no 3, -1 e -2 ja estao guardados, +1 ja baixa cache cheio, +2 so pega pico.
    // -1, -2: KEEP. Nao re-baixa se valido por 30 min, nao apaga ao trocar de pagina.
    // +1 (teu "short 2"): FULL. Fast-path InnerTube + warm 600KB (~3s) em WiFi, 350KB em dados.
    // +2 (teu "short 1"): PEEK. Fast-path + warm 300KB (~1.5s) em 360p, delay 800ms pra nao roubar banda.
    // Info TTL 30 min: URL googlevideo dura ~6h, 30 min e seguro. Bytes ficam no SimpleCache 250MB LRU.
    private val infoCacheAt = ShortsCacheHolder.infoCacheAt
    private val SHORTS_INFO_TTL_MS = ShortsCacheHolder.INFO_TTL_MS

    @OptIn(UnstableApi::class)
    private val shortsCache: SimpleCache by lazy { ShortsCacheHolder.getCache(context) }

    @OptIn(UnstableApi::class)
    private val cacheDataSourceFactory: CacheDataSource.Factory by lazy {
        CacheDataSource.Factory().setCache(shortsCache).setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
    }

    private fun getValidCached(id: String): YouTubeRepository.ShortPlaybackInfo? = ShortsCacheHolder.getValidCached(id)

    private fun putCached(id: String, info: YouTubeRepository.ShortPlaybackInfo) { ShortsCacheHolder.putCached(id, info) }

    private fun isFastOnly(info: YouTubeRepository.ShortPlaybackInfo): Boolean {
        return info.description == null && info.viewCount == null && info.likeCount == null
    }

    private fun pruneCache(current: Int) {
        val keep = (current - 2..current + 2).mapNotNull { items.getOrNull(it)?.id }.toSet()
        val now = System.currentTimeMillis()
        val toRemove = infoCache.keys.filter { id ->
            val expired = (now - (infoCacheAt[id] ?: 0L)) > SHORTS_INFO_TTL_MS
            val far = id !in keep && infoCache.size > 12
            expired || far
        }
        toRemove.forEach { infoCache.remove(it); infoCacheAt.remove(it) }
        val it = prefetchJobs.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val idx = items.indexOfFirst { t -> t.id == e.key }
            val farJob = idx == -1 || idx < current - 2 || idx > current + 2
            if (farJob) {
                e.value.cancel()
                it.remove()
            }
        }
    }


    private var favKeys: Set<String> = emptySet()
    private var loadJob: Job? = null

    private val prefs = context.getSharedPreferences("vztune_shorts", Context.MODE_PRIVATE)

    private fun loadMode(): String = prefs.getString("quality_mode", "auto") ?: "auto"

    private fun isWifi(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(true)

    /** Escolhe o stream pelo modo: auto(wifi=melhor, dados=menor), high=melhor, save=480/360. */
    private fun pickStream(streams: List<YouTubeRepository.ShortVideoStream>, mode: String): YouTubeRepository.ShortVideoStream? {
        if (streams.isEmpty()) return null
        val sorted = streams.sortedByDescending { it.height }
        val effective = when (mode) {
            "high" -> "high"
            "save" -> "save"
            else -> if (isWifi()) "high" else "save"
        }
        return if (effective == "high") {
            sorted.firstOrNull { it.height > 0 } ?: sorted.first()
        } else {
            sorted.firstOrNull { it.height in 360..480 }
                ?: sorted.firstOrNull { it.height > 240 }
                ?: sorted.first()
        }
    }
    private val _state = MutableStateFlow(
        ShortsUiState(
            channelId = route.channelId,
            channelName = route.channelName,
            channelAvatarUrl = route.channelAvatarUrl,
            channelHandle = route.channelHandle,
            items = items,
            index = route.startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
            isLoading = items.isNotEmpty(),
            qualityMode = loadMode(),
        )
    )
    val uiState: StateFlow<ShortsUiState> = _state.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ONE // Short roda em loop.
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _state.update { it.copy(isPlaying = isPlaying) }
                    libraryCountJob?.cancel()
                    if (isPlaying) {
                        val track = items.getOrNull(_state.value.index)
                        if (track != null && track.id == currentVideoId && countedLibraryShort != track.id) {
                            libraryCountJob = viewModelScope.launch {
                                while (player.isPlaying && currentVideoId == track.id) {
                                    val duration = player.duration
                                    if (duration > 0 && player.currentPosition >= duration / 2) {
                                        countedLibraryShort = track.id
                                        libraryMostPlayed.record(track.copy(libraryKind = LibraryMediaKind.SHORT))
                                        break
                                    }
                                    kotlinx.coroutines.delay(250)
                                }
                            }
                        }
                    }
                }
                override fun onRenderedFirstFrame() {
                    val track = items.getOrNull(_state.value.index)
                    if (track != null && track.id == currentVideoId && recordedLibraryShort != track.id) {
                        recordedLibraryShort = track.id
                        val marked = track.copy(libraryKind = LibraryMediaKind.SHORT)
                        viewModelScope.launch {
                            libraryHistory.add(marked)
                        }
                    }
                    _state.update { it.copy(firstFrame = true) }
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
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
                }
            })
        }

    init {
        viewModelScope.launch {
            followedStore.isFollowing(route.channelId).collect { f ->
                _state.update { it.copy(isFollowing = f) }
            }
        }
        viewModelScope.launch {
            favoriteTracksStore.tracks
                .map { list -> list.map { StoredTrack.from(it).key }.toSet() }
                .collect { keys ->
                    favKeys = keys
                    _state.update { it.copy(isFavorite = keyOf(it.index) in keys) }
                }
        }
    }

    private val prefetchJobs = mutableMapOf<String, Job>()

    /** Assim que assenta num Short, ja resolve o link do proximo, do anterior e do +2.
     *  Quando o usuario desliza, o cache ja tem tudo -> toca sem delay de busca. */
    // SHORTS_PREFETCH_V2
    private fun prefetchAround(index: Int) {
        // SINGLE: sem feed, sem prefetch. So carrega o Short atual.
        return
        pruneCache(index)
        // -1 e -2: ja estao guardados, nao faz nada.
        // +1: FULL, +2: PEEK. Nada de getShortPlaybackInfo pesado no prefetch.
        val fullTrack = items.getOrNull(index + 1)
        if (fullTrack != null && getValidCached(fullTrack.id) == null && prefetchJobs[fullTrack.id]?.isActive != true) {
            prefetchJobs[fullTrack.id] = viewModelScope.launch {
                prefetchOne(fullTrack.id, maxBytes = if (isWifi()) 600L * 1024L else 350L * 1024L, delayMs = 0L)
            }
        }
        val peekTrack = items.getOrNull(index + 2)
        if (peekTrack != null && getValidCached(peekTrack.id) == null && prefetchJobs[peekTrack.id]?.isActive != true) {
            prefetchJobs[peekTrack.id] = viewModelScope.launch {
                prefetchOne(peekTrack.id, maxBytes = 300L * 1024L, delayMs = 800L)
            }
        }
    }

    private fun pickPrefetchStream(streams: List<YouTubeRepository.ShortVideoStream>): YouTubeRepository.ShortVideoStream? {
        if (streams.isEmpty()) return null
        return streams.sortedBy { it.height }.firstOrNull { it.height in 360..480 }
            ?: streams.sortedBy { it.height }.firstOrNull { it.height in 240..360 }
            ?: streams.minByOrNull { it.height }
    }

    private suspend fun prefetchOne(videoId: String, maxBytes: Long, delayMs: Long) {
        if (delayMs > 0L) delay(delayMs)
        val fast = musicRepository.getShortStreamsFast(videoId)
        if (fast.isEmpty()) return
        putCached(videoId, YouTubeRepository.ShortPlaybackInfo(streams = fast))
        val pick = pickPrefetchStream(fast) ?: return
        warmPeekBytes(pick, maxBytes)
    }

    @OptIn(UnstableApi::class)
    private suspend fun warmPeekBytes(stream: YouTubeRepository.ShortVideoStream, maxBytes: Long) {
        withContext(Dispatchers.IO) {
            runCatching {
                warmOneUrl(stream.url, maxBytes)
                stream.audioUrl?.let { warmOneUrl(it, maxBytes / 2) }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun warmOneUrl(url: String, maxBytes: Long) {
        if (url.isBlank() || maxBytes <= 0L) return
        var ds: androidx.media3.datasource.DataSource? = null
        try {
            ds = cacheDataSourceFactory.createDataSource()
            val spec = DataSpec(Uri.parse(url))
            ds.open(spec)
            val buf = ByteArray(32 * 1024)
            var readTotal = 0L
            while (readTotal < maxBytes) {
                val n = ds.read(buf, 0, buf.size)
                if (n == -1) break
                readTotal += n
            }
        } catch (_: Exception) {
        } finally {
            runCatching { ds?.close() }
        }
    }

    private fun keyOf(index: Int): String =
        items.getOrNull(index)?.let { StoredTrack.from(it).key } ?: ""

    // Fallback de streams: quando o stream atual falha (403 / formato), tenta o proximo da lista antes de mostrar erro.
    private var currentStreams: List<YouTubeRepository.ShortVideoStream> = emptyList()
    private var currentStreamIndex: Int = 0
    private var currentVideoId: String? = null
    private var recordedLibraryShort: String? = null
    private var countedLibraryShort: String? = null
    private var libraryCountJob: Job? = null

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
        ShortsCacheHolder.clearFor(track.id)
        currentStreams = emptyList()
        currentStreamIndex = 0
        runCatching { player.stop() }
        runCatching { player.clearMediaItems() }
        _state.update { it.copy(playerError = null, isLoading = true, info = null) }
        onPageSettled(idx, forceReload = true)
    }

    private var commentsJob: Job? = null
    private var commentsGeneration = 0
    private var firstCommentsLoaded = false

    fun loadComments(videoId: String) {
        val current = _state.value
        if (items.getOrNull(current.index)?.id != videoId) return
        if (current.commentsVideoId == videoId && (current.isCommentsLoading || firstCommentsLoaded)) return
        requestFirstComments(videoId, current.commentsNewest)
    }

    private fun requestFirstComments(videoId: String, newest: Boolean) {
        val generation = ++commentsGeneration
        commentsJob?.cancel()
        firstCommentsLoaded = false
        _state.update { it.copy(isCommentsLoading = true, commentsError = null, commentsVideoId = videoId,
            comments = emptyList(), hasMoreComments = false, commentsNewest = newest) }
        commentsJob = viewModelScope.launch {
            val page = musicRepository.getVideoComments(videoId, newest = newest)
            if (generation != commentsGeneration) return@launch
            firstCommentsLoaded = page.error == null
            _state.update { it.copy(isCommentsLoading = false, comments = page.comments.distinctBy { c -> c.id },
                hasMoreComments = page.hasMore, commentsError = page.error,
                commentsTotalCount = page.totalCount?.toLong() ?: it.commentsTotalCount) }
        }
    }

    fun sortComments(newest: Boolean) {
        val current = _state.value
        if (newest == current.commentsNewest) return
        val id = items.getOrNull(current.index)?.id ?: return
        requestFirstComments(id, newest)
    }

    fun prefetchCommentsCount(videoId: String) = loadComments(videoId)

    fun loadMoreComments() {
        val current = _state.value
        val vid = current.commentsVideoId ?: return
        if (!current.hasMoreComments || current.isCommentsLoading) return
        val generation = commentsGeneration
        _state.update { it.copy(isCommentsLoading = true, commentsError = null) }
        commentsJob = viewModelScope.launch {
            val page = musicRepository.getMoreVideoComments(vid, newest = current.commentsNewest)
            if (generation != commentsGeneration) return@launch
            _state.update { st ->
                st.copy(isCommentsLoading = false, comments = (st.comments + page.comments).distinctBy { it.id },
                    hasMoreComments = page.hasMore, commentsError = page.error,
                    commentsTotalCount = page.totalCount?.toLong() ?: st.commentsTotalCount)
            }
        }
    }

    internal suspend fun loadShortReplies(videoId: String, commentId: String, limit: Int): ShortReplyBatch {
        val page = musicRepository.loadShortReplyBatch(videoId, commentId, limit)
        return ShortReplyBatch(page.comments.map { it.toVzShortComment(_state.value.commentLikedIds) }, page.hasMore)
    }

    suspend fun loadCommentAuthor(id: String): ShortAuthorProfile? =
        musicRepository.loadCommentAuthor(id)?.let {
            ShortAuthorProfile(it.name, it.avatar, it.handle, it.subscribers, it.joined)
        }

    fun isFollowingCommentAuthor(id: String) = followedStore.isFollowing(id)

    fun toggleCommentAuthor(id: String, name: String, avatar: String?) {
        viewModelScope.launch {
            followedStore.toggle(FollowedArtist(id, name, avatar, isYouTubeChannel = true))
        }
    }

    fun retryComments() {
        val current = _state.value
        val vid = current.commentsVideoId ?: items.getOrNull(current.index)?.id ?: return
        if (current.isCommentsLoading) return
        if (firstCommentsLoaded && current.hasMoreComments) loadMoreComments()
        else requestFirstComments(vid, current.commentsNewest)
    }
    /** Comentar / responder dentro do app, com o login unico do VzAuth. Sem abrir o YouTube. */
    fun postShortComment(text: String, parentId: String? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val vid = items.getOrNull(_state.value.index)?.id ?: return
        if (_state.value.commentPosting) return
        _state.update { it.copy(commentPosting = true) }
        viewModelScope.launch {
            val result = runCatching { AccountRepo.addComment(vid, clean, context, parentId) }
                .getOrElse { AccountResult.Failure(it.message ?: "Não foi possível comentar.") }
            when (result) {
                is AccountResult.Success -> {
                    _state.update { it.copy(commentPosting = false, commentPostedSerial = it.commentPostedSerial + 1, commentPostedVideoId = vid) }
                    VzInfoCenter.showSuccess(VzInfoCenter.COMMENTS, "Comentário publicado.", VzInfoAction.COMMENT)
                    if (items.getOrNull(_state.value.index)?.id == vid) requestFirstComments(vid, _state.value.commentsNewest)
                }
                is AccountResult.NeedsLogin -> {
                    _state.update { it.copy(commentPosting = false) }
                    VzInfoCenter.showWarning(VzInfoCenter.COMMENTS, "Entre para comentar.", VzInfoAction.COMMENT)
                }
                is AccountResult.NoConnection -> {
                    _state.update { it.copy(commentPosting = false) }
                    VzInfoCenter.showError(VzInfoCenter.COMMENTS, "Sem conexão. Tente de novo.", VzInfoAction.COMMENT)
                }
                is AccountResult.Failure -> {
                    _state.update { it.copy(commentPosting = false) }
                    VzInfoCenter.showError(VzInfoCenter.COMMENTS, result.message, VzInfoAction.COMMENT, vzExtractHttpCode(result.message))
                }
                else -> _state.update { it.copy(commentPosting = false) }
            }
        }
    }

    /** Curtir / descurtir comentario, otimista: muda na hora, desfaz se falhar. */
    fun toggleShortCommentLike(comment: VzComment) {
        val id = comment.id
        if (id.isBlank()) return
        val was = id in _state.value.commentLikedIds || comment.isLiked
        _state.update { st ->
            st.copy(commentLikedIds = if (was) st.commentLikedIds - id else st.commentLikedIds + id)
        }
        viewModelScope.launch {
            val result = runCatching { AccountRepo.likeComment(id, !was, context) }
                .getOrElse { AccountResult.Failure(it.message ?: "Não foi possível curtir o comentário.") }
            if (result is AccountResult.NeedsLogin || result is AccountResult.NoConnection || result is AccountResult.Failure) {
                val msg = when (result) {
                    is AccountResult.NeedsLogin -> "Entre para curtir."
                    is AccountResult.NoConnection -> "Sem conexão. Tente de novo."
                    is AccountResult.Failure -> result.message
                    else -> "Não foi possível curtir."
                }
                _state.update { st ->
                    st.copy(commentLikedIds = if (was) st.commentLikedIds + id else st.commentLikedIds - id)
                }
                // Erro vira barra vermelha com o (!) — tocar no ícone abre os motivos.
                VzInfoCenter.showError(
                    VzInfoCenter.COMMENTS, msg, VzInfoAction.LIKE_COMMENT,
                    vzExtractHttpCode((result as? AccountResult.Failure)?.message),
                )
            }
        }
    }

        /** Chamado quando o pager assenta numa pagina: carrega info + troca o video. */
    private data class RememberedPosition(val videoId: String, val index: Int, val positionMs: Long, val wasPlaying: Boolean)
    private var rememberedPosition: RememberedPosition? = null
    private var playbackSuspended = false

    fun pauseAndRememberPosition() {
        playbackSuspended = true
        val index = _state.value.index
        val id = items.getOrNull(index)?.id
        if (id != null && id == currentVideoId && player.currentMediaItem != null &&
            rememberedPosition?.videoId != id) {
            rememberedPosition = RememberedPosition(id, index, player.currentPosition, player.isPlaying)
        }
        player.pause()
    }

    fun resumeFromRemembered() {
        val wasSuspended = playbackSuspended
        playbackSuspended = false
        val saved = rememberedPosition ?: return
        if (saved.videoId != currentVideoId || saved.index != _state.value.index) {
            rememberedPosition = null
            return
        }
        if (player.currentMediaItem == null) {
            playbackSuspended = wasSuspended
            return
        }
        rememberedPosition = null
        player.seekTo(saved.positionMs)
        if (saved.wasPlaying) player.play()
    }

    private var channelVerificationJob: Job? = null
    private val shortChannelIds = mutableMapOf<String, String>()

    private fun loadChannelVerification(videoId: String, index: Int) {
        channelVerificationJob?.cancel()
        channelVerificationJob = viewModelScope.launch {
            val id = route.channelId.takeIf { it.startsWith("UC") }
                ?: shortChannelIds[videoId]
                ?: musicRepository.getChannelForVideo(videoId)?.channelId?.also { shortChannelIds[videoId] = it }
            if (id == null) return@launch
            val kind = musicRepository.browseChannelVerifiedKind(id)
            fun showVerification(kind: VerifiedKind) {
                _state.update { current ->
                    if (current.index == index && items.getOrNull(index)?.id == videoId) {
                        current.copy(verifiedKind = current.verifiedKind.mergeVerification(kind))
                    } else current
                }
            }
            showVerification(kind)
            musicRepository.channelVerification.map { it[id] ?: VerifiedKind.NONE }
                .distinctUntilChanged().collect { showVerification(it) }
        }
    }

    fun onPageSettled(index: Int) { onPageSettled(index, forceReload = false) }

    fun onPageSettled(index: Int, forceReload: Boolean) {
        if (index !in items.indices) return
        val track = items[index]
        if (rememberedPosition?.let { it.videoId != track.id || it.index != index } == true) {
            rememberedPosition = null
        }
        if (!forceReload && track.id == currentVideoId && player.currentMediaItem != null) {
            if (index != _state.value.index) _state.update { it.copy(index = index) }
            if (!playbackSuspended) resumeFromRemembered()
            return
        }
        // ACCOUNT - Debounce 3s: so checa like + inscricao se ficar 3s no mesmo Short.
        // Se deslizar rapido, cancela e nao faz pedido. Fura os 5 minutos de cache.
        accountCheckJob?.cancel()
        val settledTrackId = track.id
        accountCheckJob = viewModelScope.launch {
            kotlinx.coroutines.delay(3_000L)
            if (_state.value.index != index) return@launch
            if (items.getOrNull(index)?.id != settledTrackId) return@launch
            com.vztechcore.vztune.data.auth.AccountRepo.checkVideo(settledTrackId)
        }
        if (currentVideoId != track.id) {
            recordedLibraryShort = null
            countedLibraryShort = null
            libraryCountJob?.cancel()
        }
        ++commentsGeneration
        commentsJob?.cancel()
        firstCommentsLoaded = false
        val cached = if (forceReload) null else getValidCached(track.id)
        _state.update {
            it.copy(
                index = index,
                channelName = if (route.channelId.isBlank()) track.artist else it.channelName,
                verifiedKind = (route.channelId.takeIf { id -> id.startsWith("UC") } ?: shortChannelIds[track.id])
                    ?.let { id -> musicRepository.channelVerification.value[id] } ?: VerifiedKind.NONE,
                channelAvatarUrl = if (route.channelId.isBlank()) track.channelAvatarUrl else it.channelAvatarUrl,
                info = cached,
                isLoading = cached == null,
                firstFrame = false,
                playerError = null,
                commentsVideoId = null,
                comments = emptyList(),
                hasMoreComments = false,
                isCommentsLoading = false,
                commentsTotalCount = null,
                commentsError = null,
                isFavorite = keyOf(index) in favKeys,
selectedQuality = pickStream(cached?.streams.orEmpty(), _state.value.qualityMode)?.qualityLabel,
            )
        }
        loadChannelVerification(track.id, index)
loadJob?.cancel()
currentStreams = emptyList()
currentVideoId = null
libraryCache.unpin("shorts")
player.stop()
player.clearMediaItems()
prefetchAround(index)
        extendChannelFeed(index)
        prefetchCommentsCount(track.id)
if (cached != null) {
playStream(pickStream(cached.streams, _state.value.qualityMode), 0L)
            if (isFastOnly(cached)) {
                loadJob = viewModelScope.launch {
                    val full2 = musicRepository.getShortPlaybackInfo(track.id)
                    if (full2 != null) {
                        putCached(track.id, full2)
                        if (_state.value.index == index) {
                            _state.update { it.copy(info = full2, isLoading = false) }
                        }
                    }
                }
            }
            return
        }
        loadJob = viewModelScope.launch {
            // Fast-path: InnerTube primeiro (1 request) -> toca na hora, igual YouTube.
            val fast = musicRepository.getShortStreamsFast(track.id)
            if (_state.value.index != index) return@launch
            if (fast.isNotEmpty()) {
                val pick = pickStream(fast, _state.value.qualityMode)
                _state.update {
                    it.copy(
                        info = YouTubeRepository.ShortPlaybackInfo(streams = fast),
                        isLoading = false,
                        selectedQuality = pick?.qualityLabel,
                    )
                }
                playStream(pick, 0L)
            }
            // Detalhes (likes, comentarios, descricao, data) chegam depois, sem reiniciar o video.
            val full = musicRepository.getShortPlaybackInfo(track.id)
            if (full != null) {
                putCached(track.id, full)
                if (_state.value.index == index) {
                    _state.update { it.copy(info = full, isLoading = false) }
                    if (fast.isEmpty()) playStream(pickStream(full.streams, _state.value.qualityMode), 0L)
                }
            } else if (fast.isEmpty() && _state.value.index == index) {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }
    @OptIn(UnstableApi::class)
    private fun playStream(stream: YouTubeRepository.ShortVideoStream?, startPosMs: Long) {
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
        }
        val audioUrl = stream.audioUrl
        items.getOrNull(_state.value.index)?.let { track ->
            currentVideoId = track.id
            libraryCache.bind("shorts", shortsCache)
            libraryCache.observe("shorts", track.copy(libraryKind = LibraryMediaKind.SHORT), listOfNotNull(stream.url, audioUrl))
        }
        if (audioUrl != null) {
            val factory = ProgressiveMediaSource.Factory(cacheDataSourceFactory)
            val video = factory.createMediaSource(MediaItem.fromUri(stream.url))
            val audio = factory.createMediaSource(MediaItem.fromUri(audioUrl))
            player.setMediaSource(MergingMediaSource(true, true, video, audio))
            if (startPosMs > 0) player.seekTo(startPosMs)
        } else {
            player.setMediaItem(MediaItem.fromUri(stream.url), startPosMs)
        }
        player.prepare()
        player.playWhenReady = !playbackSuspended
        _state.update { it.copy(selectedQuality = stream.qualityLabel, isLoading = true) }
    }
    fun selectQuality(label: String) {
        val info = _state.value.info ?: return
        val stream = info.streams.firstOrNull { it.qualityLabel == label } ?: return
        playStream(stream, player.currentPosition)
    }

    /** Modo de qualidade persistido: fica salvo ate o usuario trocar de novo. */
    fun selectQualityMode(mode: String) {
        prefs.edit().putString("quality_mode", mode).apply()
        _state.update { it.copy(qualityMode = mode) }
        val info = _state.value.info ?: return
        val pick = pickStream(info.streams, mode) ?: return
        playStream(pick, player.currentPosition)
    }
    fun togglePlayPause() {
        val nowPause = player.isPlaying
        if (nowPause) player.pause() else player.play()
        _state.update { it.copy(cueToken = System.nanoTime(), cueIsPause = nowPause) }
    }

    fun toggleMute() {
        val muted = !_state.value.isMuted
        player.volume = if (muted) 0f else 1f
        _state.update { it.copy(isMuted = muted) }
    }

    fun setSpeed(value: Float) {
        val v = value.coerceIn(0.35f, 4f)
        player.setPlaybackSpeed(v)
        _state.update { it.copy(speed = v) }
    }

    fun toggleFavorite() {
        val track = items.getOrNull(_state.value.index) ?: return
        viewModelScope.launch { favoriteTracksStore.toggle(track.copy(libraryKind = LibraryMediaKind.SHORT)) }
    }

    fun toggleFollow() {
        if (route.channelId.isBlank()) return
        viewModelScope.launch {
            followedStore.toggle(
                FollowedArtist(
                    id = route.channelId,
                    name = route.channelName,
                    thumbnailUrl = route.channelAvatarUrl,
                    isYouTubeChannel = true,
                )
            )
        }
    }

    override fun onCleared() {
        loadJob?.cancel()
        libraryCache.unpin("shorts")
        player.release() // devolve o foco de audio -> musica principal retoma.
        super.onCleared()
    }
}

internal fun YouTubeRepository.YtComment.toVzShortComment(likedIds: Set<String> = emptySet()): VzComment = VzComment(
    id, avatarUrl, handle, text, timeLabel, likeCount,
    replyCount = replyCount, channelId = channelId, parentId = parentId, hasReplies = hasReplies,
    isLiked = id in likedIds,
    replies = replies.map { it.toVzShortComment(likedIds) },
)
