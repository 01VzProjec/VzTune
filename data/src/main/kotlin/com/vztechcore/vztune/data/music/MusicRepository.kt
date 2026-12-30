package com.vztechcore.vztune.data.music

import com.vztechcore.vztune.core.domain.music.VerifiedKind
import android.util.Log
import com.vztechcore.vztune.core.domain.music.Artist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.search.SearchFilter
import com.vztechcore.vztune.core.domain.search.SearchHit
import com.vztechcore.vztune.core.domain.search.SearchResult
import com.vztechcore.vztune.core.domain.search.SearchSuggestions
import com.vztechcore.vztune.data.youtube.YouTubeChannelInfo
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import com.vztechcore.vztune.data.ytmusic.ArtistResolver
import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import com.vztechcore.vztune.data.ytmusic.YTMusicTextUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicRepository @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val ytMusicRepository: YTMusicRepository,
) {

    // =====================================================================
    //  Fachada — API que os ViewModels esperam do MusicRepository
    // =====================================================================

    data class TechnicalInfo(
        val itag: String?,
        val mimeType: String?,
        val quality: String?,
    )

    suspend fun getChannelForVideo(videoId: String): YouTubeChannelInfo? =
        runCatching { youTubeRepository.getChannelForVideo(videoId) }.getOrNull()

    suspend fun getChannelForPlaylist(playlistId: String): YouTubeChannelInfo? =
        runCatching { youTubeRepository.getChannelForPlaylist(playlistId) }.getOrNull()

    /** Resolves a stream URL for one sequential attempt without changing track ID. */
    suspend fun getStreamUrlForAttempt(track: Track, attempt: Int): String? = runCatching {
        youTubeRepository.getStreamUrlForAttempt(
            videoId = track.id,
            attempt = attempt,
            isVideo = track.source == Source.YOUTUBE,
        )
    }.getOrElse { e ->
        Log.w(TAG, "getStreamUrlForAttempt($attempt) failed for ${track.id}: ${e.message}")
        null
    }

    /** Extração de áudio via NewPipe (delegado pro YouTubeRepository). */
    suspend fun getStreamUrl(track: Track): String? {
        val artistHint = track.artist
            .takeIf { it.isNotBlank() && !it.equals("Desconhecido", ignoreCase = true) }
        val url = runCatching {
            youTubeRepository.getStreamUrl(
                videoId = track.id,
                titleHint = track.title.takeIf { it.isNotBlank() },
                artistHint = artistHint,
            )
        }.getOrElse { e ->
            Log.e(TAG, "getStreamUrl failed for ${track.id}: ${e.message}", e)
            null
        }
        if (url.isNullOrBlank()) {
            Log.w(TAG, "getStreamUrl returned null for ${track.id} '${track.title}'")
        }
        return url
    }

    /** Info técnica (itag / mime / bitrate) — usada pela tela TrackInfo. */
    suspend fun getTechnicalInfo(track: Track): TechnicalInfo? = runCatching {
        val info = youTubeRepository.getAudioStreamInfo(track.id) ?: return@runCatching null
        TechnicalInfo(itag = info.itag, mimeType = info.mimeType, quality = info.quality)
    }.getOrNull()

    /** Shorts: streams de video + detalhes (views, likes, descricao, data, avatar). */
    suspend fun getShortStreamsFast(videoId: String): List<YouTubeRepository.ShortVideoStream> =
        runCatching { youTubeRepository.getShortStreamsFast(videoId) }.getOrDefault(emptyList())
    /** Comentarios reais via NewPipe CommentsExtractor, SEM conta. Delega pro YouTubeRepository. */
    suspend fun getVideoComments(videoId: String, pageSize: Int = 30, newest: Boolean = false) =
        youTubeRepository.getVideoComments(videoId, pageSize, newest)

    suspend fun loadShortReplies(videoId: String, commentId: String) =
        youTubeRepository.loadShortReplies(videoId, commentId)

    suspend fun loadShortReplyBatch(videoId: String, commentId: String, limit: Int) =
        youTubeRepository.loadShortReplyBatch(videoId, commentId, limit)

    suspend fun getMoreVideoComments(videoId: String, pageSize: Int = 30, newest: Boolean = false) =
        youTubeRepository.getMoreVideoComments(videoId, pageSize, newest)

    suspend fun getShortPlaybackInfo(videoId: String) =
        runCatching { youTubeRepository.getShortPlaybackInfo(videoId) }.getOrNull()
    /** Sugestões de busca — delegate direto pro YTMusic. */
    suspend fun suggestions(query: String): SearchSuggestions =
        ytMusicRepository.suggestions(query)

    /**
     * Fila "rádio" — escolhe o repositório certo pelo `seed.source`.
     *   YOUTUBE_MUSIC → ytMusic.buildSongQueue
     *   YOUTUBE       → youtube.buildVideoQueue
     */
    suspend fun buildRadioQueue(seed: Track): List<Track> = runCatching {
        when (seed.source) {
            Source.YOUTUBE_MUSIC -> ytMusicRepository.buildSongQueue(seed)
            Source.YOUTUBE -> youTubeRepository.buildVideoQueue(seed)
            else -> listOf(seed)
        }
    }.getOrElse { e ->
        Log.w(TAG, "buildRadioQueue failed for ${seed.id}: ${e.message}")
        listOf(seed)
    }

    /**
     * FIX 3: próximo lote do rádio infinito.
     * Estratégia pra não repetir os mesmos 50 e manter o "clima" da seed
     * (mesmo artista / artistas parecidos / mesma língua-gênero implícita na busca):
     *  1. Busca pela última faixa tocada (artista + título) -> varia o centro.
     *  2. Busca só pelo artista da seed -> volta pro núcleo.
     *  3. YT Music: topSongs dos artistas relacionados ao artista da seed.
     *  4. YouTube: buildVideoQueue da última faixa.
     * Sempre filtra os ids já tocados e embaralha.
     */
    suspend fun buildRadioContinuation(
        seed: Track,
        excludeIds: Set<String>,
        lastTrack: Track?,
    ): List<Track> = runCatching {
        val candidates = mutableListOf<Track>()
        when (seed.source) {
            Source.YOUTUBE -> {
                val anchor = lastTrack ?: seed
                candidates += youTubeRepository.buildVideoQueue(anchor)
                if (candidates.size < 15 && lastTrack != null && lastTrack.id != seed.id) {
                    candidates += youTubeRepository.buildVideoQueue(seed)
                }
            }
            else -> {
                // 1. Última faixa como âncora
                lastTrack?.let { candidates += ytMusicRepository.buildSongQueue(it) }
                // 2. Artista da seed sozinho (mais amplo que artista+título)
                if (candidates.size < 20 && seed.artist.isNotBlank()) {
                    val artistOnly = Track(
                        id = seed.id, title = "", artist = seed.artist,
                        source = Source.YOUTUBE_MUSIC,
                    )
                    candidates += ytMusicRepository.buildSongQueue(artistOnly)
                }
                // 3. Artistas relacionados: abre a página do artista e pega topSongs dos relacionados
                if (candidates.size < 20) {
                    runCatching {
                        val artistId = ytMusicRepository.resolveArtist(seed.artist)?.id
                        if (!artistId.isNullOrBlank()) {
                            val page = ytMusicRepository.browseArtist(artistId)
                            page.relatedArtists.shuffled().take(3).forEach { related ->
                                runCatching {
                                    candidates += ytMusicRepository.browseArtist(related.id).topSongs
                                }
                            }
                        }
                    }
                }
            }
        }
        candidates
            .distinctBy { "${it.source}_${it.id}" }
            .filter { it.id != seed.id && "${it.source}_${it.id}" !in excludeIds && it.id !in excludeIds }
            .shuffled()
            .take(30)
    }.getOrElse { e ->
        Log.w(TAG, "buildRadioContinuation failed for ${seed.id}: ${e.message}")
        emptyList()
    }

    // =====================================================================
    //  SEARCH
    // =====================================================================

    private data class SearchState(
        val seenKeys: MutableSet<String> = mutableSetOf(),
        var ytHasMore: Boolean = true,
        var ytmContinuation: String? = null,
        var ytmHasMore: Boolean = true,
        var topArtistsLoaded: Boolean = false,
    )

    private val searchStates = mutableMapOf<String, SearchState>()

    suspend fun search(
        query: String,
        filter: SearchFilter,
        loadMore: Boolean,
        onNetworkEvent: (suspend (YTMusicRepository.SearchNetworkEvent) -> Unit)? = null,
    ): SearchResult {
        if (query.isBlank()) return SearchResult.Success(emptyList(), false)
        val stateKey = "$query|${filter.name}"
        val state = searchStates.getOrPut(stateKey) { SearchState() }
        if (!loadMore) {
            state.seenKeys.clear()
            state.ytHasMore = true
            state.ytmContinuation = null
            state.ytmHasMore = true
            state.topArtistsLoaded = false
            // FIX 6: NÃO chama resetSession() aqui. Ele limpava TODAS as sessões do
            // NewPipe, então o prefetch de abas apagava a paginação da aba atual.
            // Cada aba já tem sua própria sessão por searchId (YouTubeRepository),
            // e uma busca nova (loadMore=false) recria a sessão daquela aba.
        }
        return when (filter) {
            SearchFilter.ALL -> searchAll(query, loadMore, state, onNetworkEvent)
            SearchFilter.VIDEOS -> searchVideos(query, loadMore, state)
            SearchFilter.SONGS -> searchSongs(query, loadMore, state, onNetworkEvent)
            SearchFilter.PLAYLISTS -> searchPlaylists(query, loadMore, state, onNetworkEvent)
            else -> searchOther(query, filter, loadMore, state, onNetworkEvent)
        }
    }

    private suspend fun searchAll(
        query: String,
        loadMore: Boolean,
        state: SearchState,
        onNetworkEvent: (suspend (YTMusicRepository.SearchNetworkEvent) -> Unit)?,
    ): SearchResult = coroutineScope {
        val pageSize = if (loadMore) 10 else 20
        val ytDeferred = async { youTubeRepository.searchVideos(query, loadMore, pageSize, searchId = "$query|ALL") }
        val ytmDeferred = async {
            if (!loadMore || state.ytmHasMore) ytMusicRepository.search(query, SearchFilter.ALL, state.ytmContinuation, onNetworkEvent)
            else YTMusicRepository.SearchPage(emptyList(), null)
        }
        val ytPage = ytDeferred.await()
        val ytmPage = ytmDeferred.await()
        state.ytHasMore = ytPage.hasMore
        if (!ytmPage.failed) {
            state.ytmContinuation = ytmPage.continuation
            state.ytmHasMore = ytmPage.continuation != null
        }
        val ytmArtists = ytmPage.items.filterIsInstance<SearchHit.ArtistHit>().map { it.artist }.distinctBy { it.id }.take(3)
        val topArtists = if (!state.topArtistsLoaded && !loadMore) {
            if (ytmArtists.isNotEmpty() || ytmPage.failed) ytmArtists
            else runCatching { ytMusicRepository.searchArtists(query) }.getOrDefault(emptyList()).take(3)
        } else {
            emptyList()
        }
        val merged = mutableListOf<SearchHit>()
        if (topArtists.isNotEmpty()) {
            topArtists.forEach { merged += SearchHit.ArtistHit(it) }
            state.topArtistsLoaded = true
        }
        val ytmTracksOnly = ytmPage.items.filterIsInstance<SearchHit.SongHit>()
        val ytmAlbums = ytmPage.items.filterIsInstance<SearchHit.AlbumHit>()
        val ytmPlaylists = ytmPage.items.filterIsInstance<SearchHit.PlaylistHit>()

        merged += interleave(ytPage.items, ytmTracksOnly.take(pageSize))

        if (!loadMore) {
            // Skip extra browseAlbum() validation bursts on the ALL tab.
            merged += ytmAlbums.take(3)
            merged += ytmPlaylists.take(3)
        }

        val newHits = merged.filter { state.seenKeys.add(it.stableKey) }
        if (ytmPage.failed && newHits.isEmpty()) return@coroutineScope ytMusicSearchFailure()
        SearchResult.Success(newHits, state.ytHasMore || state.ytmHasMore)
    }

    private suspend fun searchVideos(query: String, loadMore: Boolean, state: SearchState): SearchResult {
        val ytPage = youTubeRepository.searchVideos(query, loadMore, 30, searchId = "$query|VIDEOS")
        state.ytHasMore = ytPage.hasMore
        val newHits = ytPage.items.filter { state.seenKeys.add(it.stableKey) }
        return SearchResult.Success(newHits, state.ytHasMore)
    }

    private suspend fun searchShorts(query: String, loadMore: Boolean, state: SearchState): SearchResult {
        val shortPage = youTubeRepository.searchShorts(query, loadMore, 30, searchId = "$query|SHORTS")
        state.ytHasMore = shortPage.hasMore
        val newHits = shortPage.items.filter { state.seenKeys.add(it.stableKey) }
        return SearchResult.Success(newHits, state.ytHasMore)
    }

    private suspend fun searchSongs(query: String, loadMore: Boolean, state: SearchState, onNetworkEvent: (suspend (YTMusicRepository.SearchNetworkEvent) -> Unit)?): SearchResult {
        val ytmPage = ytMusicRepository.search(query, SearchFilter.SONGS, state.ytmContinuation, onNetworkEvent)
        if (!ytmPage.failed) {
            state.ytmContinuation = ytmPage.continuation
            state.ytmHasMore = ytmPage.continuation != null
        }
        if (ytmPage.failed) return ytMusicSearchFailure()
        val newHits = ytmPage.items.take(30).filter { state.seenKeys.add(it.stableKey) }
        return SearchResult.Success(newHits, state.ytmHasMore)
    }

    private suspend fun searchPlaylists(query: String, loadMore: Boolean, state: SearchState, onNetworkEvent: (suspend (YTMusicRepository.SearchNetworkEvent) -> Unit)?): SearchResult = coroutineScope {
        val ytDeferred = async { if (!loadMore) youTubeRepository.searchPlaylists(query, loadMore = false, searchId = "$query|PLAYLISTS") else emptyList() }
        val ytmDeferred = async { ytMusicRepository.search(query, SearchFilter.PLAYLISTS, state.ytmContinuation, onNetworkEvent) }
        val ytHits = ytDeferred.await()
        val ytmPage = ytmDeferred.await()
        if (!ytmPage.failed) {
            state.ytmContinuation = ytmPage.continuation
            state.ytmHasMore = ytmPage.continuation != null
        }
        val ytmPlaylists = ytmPage.items.filterIsInstance<SearchHit.PlaylistHit>()
        val ytFiltered = ytHits.filterNot { hit ->
            hit.playlist.title.startsWith("Mix -", ignoreCase = true) &&
                hit.playlist.id.contains("RD", ignoreCase = true)
        }
        // YouTube playlists come without view counts, so fill them in like the YT Music ones.
        val ytWithStats = ytMusicRepository.fillPlaylistStats(ytFiltered)
        val allPlaylists = (ytWithStats + ytmPlaylists).distinctBy { hit ->
            YTMusicTextUtils.normalizePlaylistBrowseId(hit.playlist.id)
        }
        val newHits = allPlaylists.filter { state.seenKeys.add(it.stableKey) }
        if (ytmPage.failed && newHits.isEmpty()) return@coroutineScope ytMusicSearchFailure()
        SearchResult.Success(newHits, state.ytmHasMore)
    }

    private suspend fun validateAlbums(albums: List<SearchHit.AlbumHit>): List<SearchHit.AlbumHit> = coroutineScope {
        if (albums.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(6)
        val deferred = albums.map { hit ->
            async<SearchHit.AlbumHit?> {
                semaphore.withPermit {
                    val hasTracks = runCatching {
                        withTimeoutOrNull(10000L) { ytMusicRepository.browseAlbum(hit.album.id).tracks.isNotEmpty() }
                    }.getOrNull()
                    if (hasTracks == false) null else hit
                }
            }
        }
        deferred.awaitAll().filterNotNull()
    }

    private suspend fun searchOther(query: String, filter: SearchFilter, loadMore: Boolean, state: SearchState, onNetworkEvent: (suspend (YTMusicRepository.SearchNetworkEvent) -> Unit)?): SearchResult = coroutineScope {
        val ytmPage = ytMusicRepository.search(query, filter, state.ytmContinuation, onNetworkEvent)
        if (!ytmPage.failed) {
            state.ytmContinuation = ytmPage.continuation
            state.ytmHasMore = ytmPage.continuation != null
        }
        if (ytmPage.failed) return@coroutineScope ytMusicSearchFailure()
        if (filter == SearchFilter.ALBUMS) {
            val albums = ytmPage.items.filterIsInstance<SearchHit.AlbumHit>()
            val validated = validateAlbums(albums)
            val newHits = validated.filter { state.seenKeys.add(it.stableKey) }
            return@coroutineScope SearchResult.Success(newHits, state.ytmHasMore)
        }
        val newHits = ytmPage.items.filter { state.seenKeys.add(it.stableKey) }
        SearchResult.Success(newHits, state.ytmHasMore)
    }

    private fun ytMusicSearchFailure() =
        SearchResult.Failure("Não foi possível buscar no YouTube Music. Tente novamente.")

    private fun <T> interleave(a: List<T>, b: List<T>): List<T> {
        val out = mutableListOf<T>()
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) {
            a.getOrNull(i)?.let { out += it }
            b.getOrNull(i)?.let { out += it }
        }
        return out
    }


    // PART 6 - Facade unificada: ViewModels usam so MusicRepository, nao YouTubeRepository direto.
    suspend fun loadCommentAuthor(id: String) = youTubeRepository.loadCommentAuthor(id)

    val channelVerification get() = youTubeRepository.channelVerification

    suspend fun browseChannelVerifiedKind(channelId: String) = youTubeRepository.browseChannelVerifiedKind(channelId)

    suspend fun browseChannel(channelIdOrHandle: String) = runCatching { youTubeRepository.browseChannel(channelIdOrHandle) }.getOrNull()
    suspend fun browseYouTubePlaylist(playlistId: String) = runCatching { youTubeRepository.browseYouTubePlaylist(playlistId) }.getOrNull()
    suspend fun getYouTubePlaylistTracks(playlistId: String): List<Track> = runCatching { youTubeRepository.getYouTubePlaylistTracks(playlistId) }.getOrDefault(emptyList())
    fun hasMoreChannelVideos(channelId: String): Boolean = youTubeRepository.hasMoreChannelVideos(channelId)
    fun hasMoreChannelPlaylists(channelId: String): Boolean = youTubeRepository.hasMoreChannelPlaylists(channelId)
    fun hasMoreChannelShorts(channelId: String): Boolean = youTubeRepository.hasMoreChannelShorts(channelId)
    suspend fun loadMoreChannelVideos(channelId: String, pageSize: Int = 500): List<Track> = runCatching { youTubeRepository.loadMoreChannelVideos(channelId, pageSize) }.getOrDefault(emptyList())
    suspend fun loadMoreChannelPlaylists(channelId: String, pageSize: Int = 500): List<com.vztechcore.vztune.core.domain.music.Playlist> = runCatching { youTubeRepository.loadMoreChannelPlaylists(channelId, pageSize) }.getOrDefault(emptyList())
    suspend fun loadMoreChannelShorts(channelId: String, pageSize: Int = 100): List<Track> = runCatching { youTubeRepository.loadMoreChannelShorts(channelId, pageSize) }.getOrDefault(emptyList())

    // =====================================================================
    //  Perfis: canal do YouTube x artista do YT Music
    // =====================================================================

    /**
     * Perfil que abre quando o usuario clica no artista/canal de uma faixa.
     * Video (Source.YOUTUBE): o canal do YouTube que postou tem PREFERENCIA; sem canal, tenta o artista do YT Music.
     * Musica (Source.YOUTUBE_MUSIC): so artista do YT Music (nunca vira canal).
     */
    suspend fun resolveProfileForTrack(track: Track, artistName: String): Artist? {
        if (track.source == Source.YOUTUBE) {
            val channel = runCatching { youTubeRepository.getChannelForVideo(track.id) }.getOrNull()
            if (channel != null) {
                return Artist(
                    id = channel.channelId,
                    name = channel.channelName.ifBlank { artistName },
                    thumbnailUrl = channel.avatarUrl,
                    source = Source.YOUTUBE,
                    verifiedKind = channelVerification.value[channel.channelId] ?: VerifiedKind.NONE,
                )
            }
        }
        return runCatching {
            ytMusicRepository.resolveArtist(
                artistName,
                trackTitle = track.title,
                albumTitle = track.album?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

    /**
     * Perfis com o MESMO nome no outro mundo, pro usuario trocar quando o app abriu o errado.
     * [wantYouTubeChannels] = true -> canais do YouTube; false -> artistas/contas do YT Music.
     * Como a busca e sempre no outro mundo, o perfil atual nunca aparece na lista.
     */
    suspend fun findSameNameProfiles(name: String, wantYouTubeChannels: Boolean): List<Artist> {
        val clean = name.trim()
        if (clean.isBlank()) return emptyList()
        val candidates = runCatching {
            if (wantYouTubeChannels) youTubeRepository.searchChannels(clean) else ytMusicRepository.searchArtists(clean)
        }.getOrDefault(emptyList())
        return candidates.filter { sameProfileName(it.name, clean) }.distinctBy { it.id }
    }

    /** Mesmo nome = igual depois de normalizar (sem acento, sem " - Topic", sem pontuacao). Nome so com simbolos compara cru. */
    private fun sameProfileName(a: String, b: String): Boolean {
        val na = ArtistResolver.normalize(a)
        val nb = ArtistResolver.normalize(b)
        if (na.isNotBlank() && nb.isNotBlank()) return na == nb
        return a.trim().equals(b.trim(), ignoreCase = true)
    }

    private companion object { const val TAG = "VzTuneMusic" }
}
