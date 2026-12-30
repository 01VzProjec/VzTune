package com.vztechcore.vztune.ui.screens.search

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vztechcore.vztune.ui.components.feedback.VzInfoCenter
import kotlinx.coroutines.flow.combine
import com.vztechcore.vztune.core.domain.music.mergeVerification
import com.vztechcore.vztune.core.domain.music.VerifiedKind
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.search.SearchFilter
import com.vztechcore.vztune.core.domain.search.SearchHit
import com.vztechcore.vztune.core.domain.search.SearchResult
import com.vztechcore.vztune.core.domain.search.SearchSuggestions
import com.vztechcore.vztune.data.download.TrackDownloadItem
import com.vztechcore.vztune.data.download.TrackDownloader
import com.vztechcore.vztune.data.music.MusicRepository
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.models.LocalPlaylist
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore
import com.vztechcore.vztune.data.prefs.store.FavoriteTracksStore
import com.vztechcore.vztune.data.prefs.store.LocalPlaylistsStore
import com.vztechcore.vztune.data.prefs.store.RecentPlayedStore
import com.vztechcore.vztune.data.prefs.store.SearchHistoryStore
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import com.vztechcore.vztune.data.prefs.store.FollowedArtistsStore
import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val ytMusicRepository: YTMusicRepository,
    private val youTubeRepository: YouTubeRepository,
    private val historyStore: SearchHistoryStore,
    private val recentPlayedStore: RecentPlayedStore,
    private val favoriteTracksStore: FavoriteTracksStore,
    private val localPlaylistsStore: LocalPlaylistsStore,
    private val downloadedTracksStore: DownloadedTracksStore,
    private val trackDownloader: TrackDownloader,
    private val playerController: PlayerController,
    private val visits: SearchProfileStore,
    private val followedArtists: FollowedArtistsStore,
) : ViewModel() {

    sealed interface NavigationEvent {
        data class OpenShort(
            val track: Track,
            val channelId: String,
            val channelName: String,
            val avatarUrl: String?,
            val handle: String?,
        ) : NavigationEvent
        data class OpenPlaylist(
            val id: String, val title: String, val owner: String?,
            val thumbnailUrl: String?, val mosaic: List<String>,
            val sourceName: String,
        ) : NavigationEvent
        data class OpenAlbum(
            val id: String, val title: String, val artist: String,
            val thumbnailUrl: String?,
        ) : NavigationEvent
        data class OpenArtist(
            val id: String, val name: String, val thumbnailUrl: String?,
            val isYouTubeChannel: Boolean = false,
            val verifiedKind: VerifiedKind = VerifiedKind.NONE,
        ) : NavigationEvent
    }

    private val _navigationEvent = MutableSharedFlow<NavigationEvent>()
    val navigationEvent: SharedFlow<NavigationEvent> = _navigationEvent.asSharedFlow()

    private data class CachedTab(val query: String, val hits: List<SearchHit>, val hasMore: Boolean)

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val favoriteKeys: StateFlow<Set<String>> = favoriteTracksStore.tracks
        .map { list -> list.map { StoredTrack.from(it).key }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val downloadedKeys: StateFlow<Set<String>> = downloadedTracksStore.items
        .map { list -> list.map { it.key }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val activeDownloads: StateFlow<Map<String, TrackDownloadItem>> = trackDownloader.downloads

    val localPlaylists: StateFlow<List<LocalPlaylist>> = localPlaylistsStore.items
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val filterCache = mutableMapOf<SearchFilter, CachedTab>()
    private var suggestJob: Job? = null
    private var relatedJob: Job? = null
    private data class CachedSuggestion(
        val suggestions: SearchSuggestions,
        val sources: Map<String, Set<Source>>,
        val expiresAtMs: Long,
    )

    private val suggestionDiskLock = Any()
    private val suggestionCacheFile by lazy { File(context.cacheDir, SUGGESTION_CACHE_FILE) }
    private val suggestionCache = object : LinkedHashMap<String, CachedSuggestion>(SUGGESTION_CACHE_MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSuggestion>?): Boolean =
            size > SUGGESTION_CACHE_MAX_ENTRIES
    }
    private var searchJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) { loadSuggestionCacheFromDisk() }
        viewModelScope.launch {
            combine(visits.items, youTubeRepository.channelVerification) { _, kinds -> kinds }
                .collect { kinds ->
                    visits.mergeVerifications(kinds)
                    _uiState.update { it.copy(profileVisits = visits.items.value) }
                }
        }
        viewModelScope.launch {
            youTubeRepository.channelVerification.collect { kinds ->
                fun refresh(hit: SearchHit.ArtistHit): SearchHit.ArtistHit {
                    val kind = kinds[hit.artist.id] ?: return hit
                    return hit.copy(artist = hit.artist.copy(verifiedKind = hit.artist.verifiedKind.mergeVerification(kind)))
                }
                _uiState.update { state ->
                    state.copy(
                        hits = state.hits.map { if (it is SearchHit.ArtistHit) refresh(it) else it },
                        accounts = state.accounts.map(::refresh),
                        featured = state.featured?.let { featured ->
                            val profile = featured.visit
                            val kind = (kinds[profile.id] ?: VerifiedKind.NONE)
                                .mergeVerification(featured.subscriptionChannelId?.let { kinds[it] } ?: VerifiedKind.NONE)
                            featured.copy(visit = profile.copy(verifiedKind = profile.verifiedKind.mergeVerification(kind)))
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            visits.queryTimes.collect { times -> _uiState.update { it.copy(historyQueryTimes = times) } }
        }
        viewModelScope.launch {
            historyStore.history.collect { list ->
                _uiState.update { it.copy(history = list, relatedQueries = emptyList()) }
                relatedJob?.cancel()
                relatedJob = viewModelScope.launch {
                    delay(350)
                    val excluded = list.map { it.lowercase() }.toSet()
                    val related = supervisorScope {
                        list.take(3).map { seed -> async { searchOr(emptyList<String>()) { ytMusicRepository.suggestions(seed).queries } } }
                            .flatMap { it.await() }
                    }.map(String::trim).filter { it.isNotEmpty() && it.lowercase() !in excluded }.distinctBy { it.lowercase() }.take(10)
                    ensureActive()
                    _uiState.update { it.copy(relatedQueries = related) }
                }
            }
        }
        viewModelScope.launch {
            recentPlayedStore.tracks.collect { list ->
                _uiState.update { it.copy(recentTracks = list.distinctBy { track -> track.source to track.id }.take(20)) }
            }
        }
    }

    fun onQueryChange(value: String) {
        suggestJob?.cancel()
        searchJob?.cancel()
        filterCache.clear()
        _uiState.update {
            val exitingLinkMode = it.linkMode != null
            it.copy(
                query = value,
                errorMessage = null,
                hasSearched = false,
                hits = emptyList(),
                hasMore = false,
                isLoading = false,
                isLoadingMore = false,
                isRefreshing = false,
                linkMode = null,
                shorts = if (exitingLinkMode) emptyList() else it.shorts,
                accounts = if (exitingLinkMode) emptyList() else it.accounts,
                featured = if (exitingLinkMode) null else it.featured,
                extrasQuery = if (exitingLinkMode) "" else it.extrasQuery,
                extrasLoading = if (exitingLinkMode) false else it.extrasLoading,
            )
        }
        val trimmed = value.trim()
        if (looksLikeSearchLink(trimmed)) {
            _uiState.update {
                it.copy(
                    suggestions = SearchSuggestions(),
                    suggestionSources = emptyMap(),
                )
            }
            return
        }
        val k = trimmed.lowercase()
        val local = _uiState.value.history.filter { it.startsWith(trimmed, true) && !it.equals(trimmed, true) }.take(5)
        val saved = getCachedSuggestion(k)
        _uiState.update { it.copy(suggestions = saved?.suggestions ?: SearchSuggestions(queries = if (trimmed.isEmpty()) emptyList() else local),
            suggestionSources = saved?.sources.orEmpty()) }
        if (trimmed.isEmpty() || saved != null) return
        suggestJob = viewModelScope.launch {
            delay(120)
            var music = SearchSuggestions()
            var video = emptyList<String>()
            fun publish() {
                if (_uiState.value.query != value) return
                val tags = mutableMapOf<String, Set<Source>>()
                music.queries.forEach { tags[it.lowercase()] = setOf(Source.YOUTUBE_MUSIC) }
                video.forEach { tags[it.lowercase()] = tags[it.lowercase()].orEmpty() + Source.YOUTUBE }
                val queries = (music.queries.take(10) + video.take(10) + local).distinctBy { it.lowercase() }
                _uiState.update { it.copy(suggestions = SearchSuggestions(queries = queries, songs = music.songs), suggestionSources = tags) }
            }
            val m = launch { music = searchOr(SearchSuggestions()) { ytMusicRepository.suggestions(trimmed) }; ensureActive(); publish() }
            val y = launch { video = searchOr(emptyList<String>()) { youTubeRepository.autocompleteQueries(trimmed) }; ensureActive(); publish() }
            m.join(); y.join()
            val current = _uiState.value
            if (current.query == value && (music.queries.isNotEmpty() || video.isNotEmpty() || music.songs.isNotEmpty())) {
                putCachedSuggestion(k, current.suggestions, current.suggestionSources)
            }
        }
    }

    suspend fun searchLyrics(text: String): List<Track> = supervisorScope {
        val q = text.trim().take(180)
        if (q.length < 5) return@supervisorScope emptyList()
        val music = async { searchOr(emptyList<Track>()) {
            ytMusicRepository.search(q, SearchFilter.SONGS, null).items.filterIsInstance<SearchHit.SongHit>().map { it.track }
        } }
        val videos = async { searchOr(emptyList<Track>()) { youTubeRepository.searchVideos(q, false, 10, "lyrics:$q").items.map { it.track } } }
        val a = music.await(); val b = videos.await()
        val candidates = (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }
            .distinctBy { it.id }.take(15)
        val top = candidates.firstOrNull() ?: return@supervisorScope emptyList()
        if (top.channelAvatarUrl != null || top.artist.isBlank()) return@supervisorScope candidates
        val portrait = withTimeoutOrNull(1_100) {
            searchOr<String?>(null) { musicRepository.resolveProfileForTrack(top, top.artist)?.thumbnailUrl }
        }
        if (portrait == null) candidates else listOf(top.copy(channelAvatarUrl = portrait)) + candidates.drop(1)
    }

    fun playVisit(visit: SearchProfileVisit, mix: Boolean) {
        viewModelScope.launch {
            val tracks = searchOr(emptyList<Track>()) {
                if (visit.channel) youTubeRepository.browseChannel(visit.id)?.videos.orEmpty()
                else ytMusicRepository.browseArtist(visit.id).topSongs
            }.distinctBy { it.id }.shuffled()
            val seed = tracks.firstOrNull() ?: return@launch
            if (mix) playRadio(seed) else {
                playerController.playQueue(tracks, 0)
                recentPlayedStore.add(seed)
            }
        }
    }

    fun followVisit(visit: SearchProfileVisit) {
        viewModelScope.launch {
            followedArtists.toggle(FollowedArtist(visit.id, visit.name, visit.avatar, visit.channel, subscriberLabel = visit.subscribers, verifiedKind = visit.verifiedKind))
        }
    }
    fun followsVisit(visit: SearchProfileVisit) = followedArtists.isFollowing(visit.id)

    private suspend fun <T> searchOr(fallback: T, action: suspend () -> T): T = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        fallback
    }

    fun onFocusChanged(focused: Boolean) {
        _uiState.update { it.copy(isFocused = focused) }
    }

    fun onFilterSelect(filter: SearchFilter) {
        if (_uiState.value.linkMode != null) return
        if (filter == _uiState.value.selectedFilter) return
        searchJob?.cancel()
        _uiState.update { it.copy(isLoading = false, isLoadingMore = false, isRefreshing = false) }
        if (_uiState.value.selectedFilter == SearchFilter.ALL && featuredTrackJob?.isActive == true) {
            featuredTrackJob?.cancel()
            _uiState.update { it.copy(isLoadingMore = false) }
        }
        val currentQuery = _uiState.value.query
        val cached = filterCache[filter]
        if (cached != null && cached.query == currentQuery) {
            _uiState.update { it.copy(selectedFilter = filter, hits = cached.hits, hasMore = cached.hasMore, hasSearched = true) }
            return
        }
        _uiState.update { it.copy(selectedFilter = filter) }
        if (currentQuery.isNotBlank()) {
            // Load an uncached tab when the user opens it.
            runSearch(currentQuery, filter, isRefresh = false, loadMore = false)
        }
    }

    fun onSubmit() {
        val query = _uiState.value.query.trim()
        if (query.isEmpty()) return
        if (looksLikeSearchLink(query)) {
            handleLinkSubmit(query)
            return
        }
        _uiState.update { it.copy(isFocused = false) }
        visits.recordQuery(query)
        loadSearchExtras(query)
        viewModelScope.launch { historyStore.add(query) }
        filterCache.clear()
        val selected = _uiState.value.selectedFilter
        runSearch(query, selected, isRefresh = false, loadMore = false)
    }

    fun onRefresh() {
        if (_uiState.value.query.isBlank()) return
        if (_uiState.value.linkMode != null) {
            handleLinkSubmit(_uiState.value.query.trim(), isRefresh = true)
            return
        }
        loadSearchExtras(_uiState.value.query.trim())
        filterCache.clear()
        val selected = _uiState.value.selectedFilter
        runSearch(_uiState.value.query, selected, isRefresh = true, loadMore = false)
    }

    private fun handleLinkSubmit(query: String, isRefresh: Boolean = false) {
        suggestJob?.cancel()
        searchJob?.cancel()
        val parsed = parseSearchLink(query)
        if (parsed == null) {
            showLinkError()
            return
        }

        when (parsed) {
            is SearchLink.Playlist -> {
                _uiState.update {
                    it.copy(
                        isFocused = false,
                        errorMessage = null,
                        isLoading = true,
                        isRefreshing = false,
                        isLoadingMore = false,
                        linkMode = null,
                        hasSearched = false,
                        hits = emptyList(),
                        shorts = emptyList(),
                        hasMore = false,
                        extrasQuery = "",
                        extrasLoading = false,
                    )
                }
                searchJob = viewModelScope.launch {
                    var title = parsed.listId
                    var owner: String? = null
                    var thumbnailUrl: String? = null
                    var sourceName = if (parsed.isMusicDomain) Source.YOUTUBE_MUSIC.name else Source.YOUTUBE.name
                    if (parsed.isMusicDomain) {
                        val page = searchOr(null) { ytMusicRepository.browsePlaylist(parsed.listId) }
                        if (page != null) {
                            title = page.title?.takeIf { it.isNotBlank() } ?: title
                            owner = page.owner?.takeIf { it.isNotBlank() }
                            thumbnailUrl = page.coverUrl
                        }
                    } else {
                        val page = searchOr(null) { musicRepository.browseYouTubePlaylist(parsed.listId) }
                        if (page != null) {
                            title = page.title?.takeIf { it.isNotBlank() } ?: title
                            owner = page.owner?.takeIf { it.isNotBlank() }
                            thumbnailUrl = page.coverUrl
                        }
                    }
                    if (_uiState.value.query.trim() != query) return@launch
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = null) }
                    _navigationEvent.emit(
                        NavigationEvent.OpenPlaylist(
                            id = parsed.listId,
                            title = title,
                            owner = owner,
                            thumbnailUrl = thumbnailUrl,
                            mosaic = emptyList(),
                            sourceName = sourceName,
                        )
                    )
                }
            }

            is SearchLink.Channel -> {
                _uiState.update {
                    it.copy(
                        isFocused = false,
                        errorMessage = null,
                        isLoading = parsed.needsResolve,
                        isRefreshing = false,
                        isLoadingMore = false,
                        linkMode = null,
                        hasSearched = false,
                        hits = emptyList(),
                        shorts = emptyList(),
                        hasMore = false,
                        extrasQuery = "",
                        extrasLoading = false,
                    )
                }
                if (!parsed.needsResolve) {
                    searchJob = viewModelScope.launch {
                        _navigationEvent.emit(
                            NavigationEvent.OpenArtist(
                                id = parsed.rawId,
                                name = parsed.rawId,
                                thumbnailUrl = null,
                                isYouTubeChannel = !parsed.isMusicDomain,
                            )
                        )
                    }
                } else {
                    searchJob = viewModelScope.launch {
                        val channel = searchOr(null) { musicRepository.browseChannel(parsed.rawId) }
                        if (_uiState.value.query.trim() != query) return@launch
                        if (channel == null) {
                            showLinkError()
                            return@launch
                        }
                        _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = null) }
                        _navigationEvent.emit(
                            NavigationEvent.OpenArtist(
                                id = parsed.rawId,
                                name = channel.channelName?.takeIf { it.isNotBlank() } ?: parsed.rawId,
                                thumbnailUrl = channel.avatarUrl,
                                isYouTubeChannel = !parsed.isMusicDomain,
                                verifiedKind = channel.verifiedKind,
                            )
                        )
                    }
                }
            }

            is SearchLink.Video -> resolveMediaLink(query, SearchLinkMode.VIDEO, parsed.videoId, isRefresh)
            is SearchLink.Song -> resolveMediaLink(query, SearchLinkMode.SONG, parsed.videoId, isRefresh)
            is SearchLink.Short -> resolveMediaLink(query, SearchLinkMode.SHORT, parsed.videoId, isRefresh)
        }
    }

    private fun resolveMediaLink(
        query: String,
        mode: SearchLinkMode,
        videoId: String,
        isRefresh: Boolean,
    ) {
        val targetFilter = when (mode) {
            SearchLinkMode.SONG -> SearchFilter.SONGS
            SearchLinkMode.VIDEO, SearchLinkMode.SHORT -> SearchFilter.VIDEOS
        }
        _uiState.update {
            it.copy(
                isFocused = false,
                errorMessage = null,
                hasSearched = true,
                linkMode = mode,
                selectedFilter = targetFilter,
                hits = emptyList(),
                shorts = emptyList(),
                accounts = emptyList(),
                featured = null,
                hasMore = false,
                isLoading = !isRefresh,
                isRefreshing = isRefresh,
                isLoadingMore = false,
                extrasQuery = if (mode == SearchLinkMode.SHORT) query else "",
                extrasLoading = false,
            )
        }
        searchJob = viewModelScope.launch {
            val resolvedTrack = when (mode) {
                SearchLinkMode.SONG -> searchOr(null) { ytMusicRepository.getSongById(videoId) }
                SearchLinkMode.VIDEO -> searchOr(null) { youTubeRepository.getVideoMetadataById(videoId) }?.let { meta ->
                    Track(
                        id = meta.videoId,
                        title = meta.title.ifBlank { meta.videoId },
                        artist = meta.channelName,
                        durationSeconds = meta.durationSeconds,
                        thumbnailUrl = meta.thumbnailUrl,
                        source = Source.YOUTUBE,
                    )
                }
                SearchLinkMode.SHORT -> searchOr(null) { youTubeRepository.getVideoMetadataById(videoId) }?.let { meta ->
                    Track(
                        id = meta.videoId,
                        title = meta.title.ifBlank { meta.videoId },
                        artist = meta.channelName,
                        durationSeconds = meta.durationSeconds,
                        thumbnailUrl = meta.thumbnailUrl,
                        source = Source.YOUTUBE,
                        libraryKind = LibraryMediaKind.SHORT,
                    )
                }
            }
            if (_uiState.value.query.trim() != query) return@launch
            if (resolvedTrack == null) {
                showLinkError()
                return@launch
            }
            _uiState.update {
                when (mode) {
                    SearchLinkMode.VIDEO -> it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        hits = listOf(SearchHit.VideoHit(resolvedTrack)),
                        shorts = emptyList(),
                        extrasQuery = "",
                        extrasLoading = false,
                        hasMore = false,
                    )
                    SearchLinkMode.SONG -> it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        hits = listOf(SearchHit.SongHit(resolvedTrack)),
                        shorts = emptyList(),
                        extrasQuery = "",
                        extrasLoading = false,
                        hasMore = false,
                    )
                    SearchLinkMode.SHORT -> it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        hits = emptyList(),
                        shorts = listOf(SearchHit.ShortHit(resolvedTrack)),
                        extrasQuery = query,
                        extrasLoading = false,
                        hasMore = false,
                    )
                }
            }
        }
    }

    private fun showLinkError() {
        _uiState.update {
            it.copy(
                isFocused = false,
                isLoading = false,
                isRefreshing = false,
                isLoadingMore = false,
                linkMode = null,
                hasSearched = true,
                hasMore = false,
                hits = emptyList(),
                shorts = emptyList(),
                extrasQuery = "",
                extrasLoading = false,
                errorMessage = LINK_ERROR_MESSAGE,
            )
        }
    }

    fun onRemoveHistory(query: String) { viewModelScope.launch { historyStore.remove(query) } }
    fun onClearHistory() {
        viewModelScope.launch {
            visits.clear()
            synchronized(suggestionCache) { suggestionCache.clear() }
            withContext(Dispatchers.IO) {
                synchronized(suggestionDiskLock) { runCatching { suggestionCacheFile.delete() } }
            }
            historyStore.clear()
        }
    }

    private fun getCachedSuggestion(key: String): CachedSuggestion? = synchronized(suggestionCache) {
        val entry = suggestionCache[key] ?: return null
        if (System.currentTimeMillis() >= entry.expiresAtMs) {
            suggestionCache.remove(key)
            return null
        }
        entry
    }

    private fun putCachedSuggestion(
        key: String,
        suggestions: SearchSuggestions,
        sources: Map<String, Set<Source>>,
    ) {
        val entry = CachedSuggestion(
            suggestions = suggestions.copy(songs = emptyList()),
            sources = sources,
            expiresAtMs = System.currentTimeMillis() + SUGGESTION_CACHE_TTL_MS,
        )
        val snapshot = synchronized(suggestionCache) {
            suggestionCache[key] = entry
            ArrayList(suggestionCache.entries.map { it.key to it.value })
        }
        viewModelScope.launch(Dispatchers.IO) { saveSuggestionCacheToDisk(snapshot) }
    }

    private fun loadSuggestionCacheFromDisk() {
        val raw = synchronized(suggestionDiskLock) {
            runCatching {
                if (!suggestionCacheFile.exists()) return
                suggestionCacheFile.readText()
            }.getOrNull() ?: return
        }
        val now = System.currentTimeMillis()
        val loaded = runCatching {
            val root = JSONObject(raw)
            val items = mutableListOf<Pair<String, CachedSuggestion>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val expiresAt = obj.optLong("exp", 0L)
                if (expiresAt <= now) continue
                val queriesArr = obj.optJSONArray("q") ?: continue
                val queries = buildList {
                    for (i in 0 until queriesArr.length()) {
                        val q = queriesArr.optString(i)
                        if (q.isNotBlank()) add(q)
                    }
                }
                if (queries.isEmpty()) continue
                val srcObj = obj.optJSONObject("s")
                val sources = mutableMapOf<String, Set<Source>>()
                if (srcObj != null) {
                    val srcKeys = srcObj.keys()
                    while (srcKeys.hasNext()) {
                        val sk = srcKeys.next()
                        val sArr = srcObj.optJSONArray(sk) ?: continue
                        val set = buildSet {
                            for (j in 0 until sArr.length()) {
                                runCatching { Source.valueOf(sArr.optString(j)) }.getOrNull()?.let(::add)
                            }
                        }
                        if (set.isNotEmpty()) sources[sk] = set
                    }
                }
                items += key to CachedSuggestion(SearchSuggestions(queries = queries), sources, expiresAt)
            }
            items.takeLast(SUGGESTION_CACHE_MAX_ENTRIES)
        }.getOrNull() ?: return
        synchronized(suggestionCache) {
            loaded.forEach { (k, v) -> suggestionCache.putIfAbsent(k, v) }
        }
    }

    private fun saveSuggestionCacheToDisk(entries: List<Pair<String, CachedSuggestion>>) {
        val now = System.currentTimeMillis()
        val payload = runCatching {
            val root = JSONObject()
            entries.takeLast(SUGGESTION_CACHE_MAX_ENTRIES).forEach { (key, entry) ->
                if (entry.expiresAtMs <= now || entry.suggestions.queries.isEmpty()) return@forEach
                val obj = JSONObject()
                obj.put("exp", entry.expiresAtMs)
                val qArr = JSONArray()
                entry.suggestions.queries.forEach { qArr.put(it) }
                obj.put("q", qArr)
                val sObj = JSONObject()
                entry.sources.forEach { (sk, set) ->
                    val sArr = JSONArray()
                    set.forEach { sArr.put(it.name) }
                    sObj.put(sk, sArr)
                }
                obj.put("s", sObj)
                root.put(key, obj)
            }
            root.toString()
        }.getOrNull() ?: return
        synchronized(suggestionDiskLock) {
            runCatching {
                val tmp = File(suggestionCacheFile.parentFile, "${suggestionCacheFile.name}.tmp")
                tmp.writeText(payload)
                if (!tmp.renameTo(suggestionCacheFile)) {
                    suggestionCacheFile.writeText(payload)
                    tmp.delete()
                }
            }
        }
    }

    private companion object {
        const val SUGGESTION_CACHE_FILE = "vztune_suggestions_cache.json"
        const val SUGGESTION_CACHE_MAX_ENTRIES = 250
        const val SUGGESTION_CACHE_TTL_MS = 24L * 60 * 60 * 1000L
        const val LINK_ERROR_MESSAGE = "Não foi possível abrir esse link. Confira o link e tente de novo."
    }

    fun onLoadMore() {
        val state = _uiState.value
        if (state.linkMode != null) return
        if (state.isLoadingMore || state.isLoading || !state.hasMore) return
        if (state.query.isBlank()) return
        _uiState.update { it.copy(isLoadingMore = true) }
        searchJob = viewModelScope.launch {
            val filter = state.selectedFilter
            when (val result = searchWithFeedback(state.query, filter, loadMore = true)) {
                is SearchResult.Success -> {
                    val merged = _uiState.value.hits + result.hits
                    filterCache[filter] = CachedTab(state.query, merged, result.hasMore)
                    _uiState.update { it.copy(isLoadingMore = false, hits = merged, hasMore = result.hasMore) }
                }
                is SearchResult.Failure -> {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    fun onHitClick(hit: SearchHit) {
        when (hit) {
            is SearchHit.SongHit -> playRadio(hit.track)
            is SearchHit.VideoHit -> playRadio(hit.track)
            is SearchHit.ShortHit -> {
                val track = hit.track
                val queryAtClick = _uiState.value.query
                viewModelScope.launch {
                    val channel = musicRepository.getChannelForVideo(track.id)
                    if (_uiState.value.query != queryAtClick) return@launch
                    _navigationEvent.emit(NavigationEvent.OpenShort(
                        track = track,
                        channelId = channel?.channelId.orEmpty(),
                        channelName = channel?.channelName?.takeIf { it.isNotBlank() } ?: track.artist,
                        avatarUrl = channel?.avatarUrl ?: track.channelAvatarUrl,
                        handle = channel?.channelUrl?.substringBefore('?')?.trimEnd('/')
                            ?.substringAfterLast('/')?.takeIf { it.startsWith("@") },
                    ))
                }
            }
            is SearchHit.PlaylistHit -> {
                viewModelScope.launch {
                    _navigationEvent.emit(
                        NavigationEvent.OpenPlaylist(
                            hit.playlist.id,
                            hit.playlist.title,
                            hit.playlist.owner,
                            hit.playlist.thumbnailUrl,
                            hit.playlist.mosaicThumbnails,
                            hit.playlist.source.name,
                        )
                    )
                }
            }
            is SearchHit.AlbumHit -> {
                viewModelScope.launch {
                    _navigationEvent.emit(
                        NavigationEvent.OpenAlbum(
                            hit.album.id,
                            hit.album.title,
                            hit.album.artist,
                            hit.album.thumbnailUrl,
                        )
                    )
                }
            }
            is SearchHit.ArtistHit -> {
                viewModelScope.launch {
                    _navigationEvent.emit(
                        NavigationEvent.OpenArtist(
                            hit.artist.id,
                            hit.artist.name,
                            hit.artist.thumbnailUrl,
                            isYouTubeChannel = hit.artist.source == Source.YOUTUBE,
                            verifiedKind = hit.artist.verifiedKind,
                        )
                    )
                }
            }
        }
    }

    fun onPlayNextClick(track: Track) {
        playerController.addToQueueNext(track)
    }

    fun onAddToQueueClick(track: Track) {
        playerController.addToQueueEnd(track)
    }

    /** Strictly toggles favorite status without triggering any automatic download. */
    fun onToggleFavorite(track: Track) {
        viewModelScope.launch {
            favoriteTracksStore.toggle(track)
        }
    }

    fun onAddToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            localPlaylistsStore.addTrack(playlistId, track)
        }
    }

    fun onDownloadTrack(track: Track) {
        trackDownloader.download(track)
    }

    fun onRemoveDownload(track: Track) {
        trackDownloader.deleteDownload(track)
    }

    fun onOpenArtistByName(artistName: String) {
        viewModelScope.launch {
            // Mais parecido por Levenshtein, nunca mais o primeiro da busca
            val found = runCatching {
                ytMusicRepository.resolveArtist(artistName)
            }.getOrNull()
            if (found != null) {
                _navigationEvent.emit(NavigationEvent.OpenArtist(found.id, found.name, found.thumbnailUrl))
            }
        }
    }

    /**
     * Clique em artista/canal DENTRO de uma faixa no Search.
     * Video: o canal do YouTube tem preferencia (fallback: artista do YT Music). Musica: artista do YT Music.
     */
    fun onOpenArtistForTrack(track: Track, artistName: String) {
        viewModelScope.launch {
            val profile = musicRepository.resolveProfileForTrack(track, artistName) ?: return@launch
            _navigationEvent.emit(
                NavigationEvent.OpenArtist(
                    profile.id, profile.name, profile.thumbnailUrl,
                    isYouTubeChannel = profile.source == Source.YOUTUBE,
                )
            )
        }
    }

    /** FIX9: Canal real do video no Search. 1) InnerTube player -> UC. 2) NewPipe StreamExtractor -> UC. Sem nome. */
    fun onOpenChannelForTrack(track: Track) {
        viewModelScope.launch {
            // FIX15: NewPipe PRIMEIRO (igual TrackMenu FIX7). InnerTube player com cliente YTMUSIC devolve a MUSICA do video,
            // nao quem postou (video do canal 'th' com musica do artista 'TH' -> devolvia UC do TH). NewPipe uploaderUrl = quem POSTOU.
            val channel = runCatching { youTubeRepository.getChannelForVideo(track.id) }.getOrNull()
            if (channel != null) {
                _navigationEvent.emit(NavigationEvent.OpenArtist(channel.channelId, channel.channelName, channel.avatarUrl, isYouTubeChannel = true))
                return@launch
            }
            // FIX19 - Sem fallback pro InnerTube: conteudo NewPipe fica SO no YouTube. Sem canal NewPipe = nao navega.
            // channel == null -> nao navega. Nunca chuta artista por nome.
        }
    }

    private fun playRadio(seed: Track) {
        if (_uiState.value.isBuildingQueue) return
        _uiState.update { it.copy(isBuildingQueue = true) }
        viewModelScope.launch { recentPlayedStore.add(seed) }
        viewModelScope.launch {
            val queue = runCatching { musicRepository.buildRadioQueue(seed) }.getOrDefault(listOf(seed))
            _uiState.update { it.copy(isBuildingQueue = false) }
            // Rádio infinito: startRadio() faz a fila crescer sozinha quando está acabando.
            playerController.startRadio(seed, queue)
        }
    }

    private var extrasJob: Job? = null

    private fun loadSearchExtras(query: String) {
        extrasJob?.cancel()
        featuredTrackJob?.cancel()
        featuredTrackPages = FeaturedTrackPages()
        _uiState.update { it.copy(extrasQuery = query, extrasLoading = true,
            isLoadingMore = if (it.selectedFilter == SearchFilter.ALL) false else it.isLoadingMore,
            accounts = emptyList(), shorts = emptyList(), featured = null) }
        extrasJob = viewModelScope.launch {
            supervisorScope {
                val channels = async { searchOr(emptyList()) { youTubeRepository.searchChannels(query, Int.MAX_VALUE) } }
                val artists = async { searchOr(emptyList()) { ytMusicRepository.searchArtists(query) } }
                val shorts = async {
                    val found = linkedMapOf<String, SearchHit.ShortHit>()
                    val key = "search-v2:$query"
                    for (page in 0 until 5) {
                        val result = searchOr(null) {
                            youTubeRepository.searchShorts(query, page != 0, pageSize = 60, searchId = key)
                        } ?: break
                        result.items.forEach { found.putIfAbsent(it.track.id, it) }
                        if (!result.hasMore || found.size >= 60) break
                    }
                    found.values.take(60)
                }
                val channelResults = channels.await()
                val artistResults = artists.await()
                val kinds = youTubeRepository.channelVerification.value
                fun profileHit(artist: com.vztechcore.vztune.core.domain.music.Artist): SearchHit.ArtistHit =
                    SearchHit.ArtistHit(artist.copy(verifiedKind = artist.verifiedKind.mergeVerification(kinds[artist.id] ?: VerifiedKind.NONE)))
                val accounts = channelResults.map(::profileHit)
                val candidates = (accounts + artistResults.map(::profileHit))
                    .distinctBy { it.artist.source to it.artist.id }
                val target = normalizedProfileName(query)
                val exact = candidates.firstOrNull { target.isNotEmpty() && normalizedProfileName(it.artist.name) == target }
                val byHandle = if (exact == null && query.trim().startsWith("@")) {
                    accounts.firstNotNullOfOrNull { hit ->
                        searchOr(null) { loadFeaturedProfile(hit) }?.takeIf {
                            it.handle?.trim()?.equals(query.trim(), ignoreCase = true) == true
                        }
                    }
                } else null
                val featured = exact?.let { hit -> searchOr(null) { loadFeaturedProfile(hit) } } ?: byHandle
                val shortHits = shorts.await()
                _uiState.update {
                    if (it.query.trim() != query || it.extrasQuery != query) it else
                        it.copy(extrasLoading = false, accounts = if (featured != null) candidates else accounts.take(30),
                            shorts = shortHits, featured = featured)
                }
            }
        }
    }

    internal suspend fun fillAllPlaylistMosaic(query: String, initial: List<SearchHit.PlaylistHit>): List<SearchHit.PlaylistHit> {
        val found = linkedMapOf<String, SearchHit.PlaylistHit>()
        initial.forEach { found.putIfAbsent(it.playlist.id.removePrefix("VL"), it) }
        for (term in listOf(query, "$query playlist", "$query músicas").distinct()) {
            if (found.size >= 4) break
            findAllCollections(term, 8, includeAlbums = false).filterIsInstance<SearchHit.PlaylistHit>().forEach {
                found.putIfAbsent(it.playlist.id.removePrefix("VL"), it)
            }
        }
        return found.values.take(4)
    }

    // Separate continuations and search IDs: never consume the other tabs' pages.
    internal suspend fun findAllCollections(query: String, limit: Int, includeAlbums: Boolean): List<SearchHit> = supervisorScope {
        if (query.isBlank()) return@supervisorScope emptyList()
        val albums = async {
            if (includeAlbums) collectMusicPages(query, SearchFilter.ALBUMS, limit) { it is SearchHit.AlbumHit }
            else emptyList()
        }
        val musicPlaylists = async { collectMusicPages(query, SearchFilter.PLAYLISTS, limit) { it is SearchHit.PlaylistHit } }
        val videoPlaylists = async {
            val found = linkedMapOf<String, SearchHit.PlaylistHit>()
            for (page in 0 until 6) {
                val hits = searchOr(emptyList()) {
                    youTubeRepository.searchPlaylists(query, loadMore = page > 0, pageSize = 30,
                        searchId = "all-collections:$includeAlbums:$query")
                }
                val before = found.size
                hits.forEach { found.putIfAbsent(it.playlist.id.removePrefix("VL"), it) }
                if (found.size >= limit || (page > 0 && found.size == before && hits.isEmpty())) break
            }
            found.values.toList()
        }
        (albums.await() + musicPlaylists.await() + videoPlaylists.await()).distinctBy { hit ->
            if (hit is SearchHit.PlaylistHit) "playlist:${hit.playlist.id.removePrefix("VL")}" else hit.stableKey
        }.let { if (includeAlbums) it else it.take(limit) }
    }

    private suspend fun collectMusicPages(
        query: String, filter: SearchFilter, limit: Int, accept: (SearchHit) -> Boolean,
    ): List<SearchHit> {
        val found = linkedMapOf<String, SearchHit>()
        val usedTokens = mutableSetOf<String>()
        var token: String? = null
        repeat(6) {
            val page = searchOr(null) { ytMusicRepository.search(query, filter, token) } ?: return found.values.toList()
            page.items.filter(accept).forEach { found.putIfAbsent(it.stableKey, it) }
            val next = page.continuation
            if (found.size >= limit || next == null || !usedTokens.add(next)) return found.values.take(limit)
            token = next
        }
        return found.values.take(limit)
    }

    private class FeaturedTrackPages {
        var songToken: String? = null
        var songSearch = 0
        var videoSearch = 0
        var videoMore = false
        val songs = linkedMapOf<String, SearchHit.SongHit>()
        val videos = linkedMapOf<String, SearchHit.VideoHit>()
    }

    private var featuredTrackPages = FeaturedTrackPages()
    private var featuredTrackJob: kotlinx.coroutines.Job? = null

    internal fun loadMoreFeaturedTracks() {
        val state = _uiState.value
        val featured = state.featured ?: return
        if (state.selectedFilter != SearchFilter.ALL || state.isLoading || state.isRefreshing || state.extrasLoading ||
            state.isLoadingMore || featuredTrackJob?.isActive == true) return
        val query = state.query.trim()
        if (query.isBlank() || state.extrasQuery != query) return
        val pages = featuredTrackPages
        val seen = (state.hits + featured.recent).mapTo(hashSetOf()) { it.stableKey }
        val variants = listOf(query, "$query música", "$query oficial", "$query ao vivo", "$query acústico", "$query clipe")
        _uiState.update { it.copy(isLoadingMore = true, hasMore = true) }
        featuredTrackJob = viewModelScope.launch {
            try {
                supervisorScope {
                    val songs = async {
                        pages.songs.keys.removeAll(seen)
                        for (attempt in 0 until 6) {
                            if (pages.songs.size >= 10) break
                            val term = variants[pages.songSearch % variants.size]
                            val result = searchOr(null) { ytMusicRepository.search(term, SearchFilter.SONGS, pages.songToken) }
                            if (result == null) break
                            result.items.filterIsInstance<SearchHit.SongHit>().forEach {
                                if (it.stableKey !in seen) pages.songs.putIfAbsent(it.stableKey, it)
                            }
                            val previous = pages.songToken
                            pages.songToken = result.continuation?.takeUnless { it == previous }
                            if (pages.songToken == null) pages.songSearch++
                        }
                    }
                    val videos = async {
                        pages.videos.keys.removeAll(seen)
                        for (attempt in 0 until 6) {
                            if (pages.videos.size >= 10) break
                            val term = variants[pages.videoSearch % variants.size]
                            val result = searchOr(null) { youTubeRepository.searchVideos(term, pages.videoMore, 30,
                                "all-featured:$query:${pages.videoSearch % variants.size}") } ?: break
                            result.items.forEach {
                                if (it.stableKey !in seen) pages.videos.putIfAbsent(it.stableKey, it)
                            }
                            pages.videoMore = result.hasMore && result.items.isNotEmpty()
                            if (!pages.videoMore) pages.videoSearch++
                        }
                    }
                    songs.await()
                    videos.await()
                }
                val current = _uiState.value
                if (featuredTrackPages !== pages || current.query.trim() != query || current.selectedFilter != SearchFilter.ALL ||
                    current.featured?.hit?.stableKey != featured.hit.stableKey) return@launch
                val ready = pages.songs.size >= 10 && pages.videos.size >= 10
                val batch = if (ready) (pages.songs.values.take(10) + pages.videos.values.take(10)).shuffled() else emptyList()
                batch.forEach { pages.songs.remove(it.stableKey); pages.videos.remove(it.stableKey) }
                val merged = (current.hits + batch).distinctBy { it.stableKey }
                filterCache[SearchFilter.ALL] = CachedTab(current.query, merged, ready)
                _uiState.update { it.copy(hits = merged, hasMore = ready) }
            } finally {
                if (featuredTrackPages === pages && _uiState.value.query.trim() == query &&
                    _uiState.value.selectedFilter == SearchFilter.ALL) {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    internal suspend fun completeMosaicPlaylist(hit: SearchHit.PlaylistHit): SearchHit.PlaylistHit {
        val playlist = hit.playlist
        if (playlist.source != Source.YOUTUBE) return hit
        val details = searchOr(null as YouTubeRepository.YouTubePlaylistPage?) {
            youTubeRepository.browseYouTubePlaylist(playlist.id)
        } ?: return hit
        return SearchHit.PlaylistHit(playlist.copy(
            title = details.title?.takeIf { it.isNotBlank() } ?: playlist.title,
            owner = details.owner?.takeIf { it.isNotBlank() } ?: playlist.owner,
            thumbnailUrl = details.coverUrl?.takeIf { it.isNotBlank() } ?: playlist.thumbnailUrl,
        ))
    }

    internal fun runMosaicPlaylistAction(
        playlist: com.vztechcore.vztune.core.domain.music.Playlist,
        next: Boolean = false,
        save: Boolean = false,
        albumId: String? = null,
    ) {
        viewModelScope.launch {
            val tracks = searchOr(emptyList<Track>()) {
                if (albumId != null) ytMusicRepository.browseAlbum(albumId).tracks
                else if (playlist.source == Source.YOUTUBE) musicRepository.getYouTubePlaylistTracks(playlist.id)
                else ytMusicRepository.browsePlaylist(playlist.id).tracks
            }
            if (tracks.isEmpty()) return@launch
            when {
                save -> localPlaylistsStore.addFirst(LocalPlaylist(
                    id = playlist.id, name = playlist.title, coverPath = playlist.thumbnailUrl,
                    tracks = tracks.map { StoredTrack.from(it) },
                ))
                next -> tracks.asReversed().forEach { playerController.addToQueueNext(it) }
                else -> tracks.forEach { playerController.addToQueueEnd(it) }
            }
        }
    }

    private suspend fun loadFeaturedProfile(hit: SearchHit.ArtistHit): SearchFeaturedProfile? {
        val a = hit.artist
        if (a.source == Source.YOUTUBE) {
            val channel = youTubeRepository.browseChannel(a.id) ?: return null
            val videos = channel.videos.distinctBy { it.id }.take(20)
                return SearchFeaturedProfile(hit,
                SearchProfileVisit(a.id, channel.channelName ?: a.name, channel.avatarUrl ?: a.thumbnailUrl,
                    true, channel.subscriberCount, verifiedKind = a.verifiedKind.mergeVerification(channel.verifiedKind)),
                channel.channelHandle, channel.videoCountText, videos.map { SearchHit.VideoHit(it) })
        }
        val artist = ytMusicRepository.browseArtist(a.id)
        val songs = artist.topSongs.distinctBy { it.id }.take(21)
        return SearchFeaturedProfile(hit,
            SearchProfileVisit(a.id, a.name, artist.thumbnailUrl ?: a.thumbnailUrl, false, artist.subscribers,
                verifiedKind = artist.verifiedKind.mergeVerification(a.verifiedKind)),
            null, null, songs.map { SearchHit.SongHit(it) }, artist.subscriptionChannelId)
    }

    private fun normalizedProfileName(value: String): String =
        java.text.Normalizer.normalize(value.lowercase(), java.text.Normalizer.Form.NFD)
            .filter { it.isLetterOrDigit() }

    private suspend fun searchWithFeedback(query: String, filter: SearchFilter, loadMore: Boolean): SearchResult {
        var noticeId: Long? = null
        var networkStatus: String? = null
        try {
            return musicRepository.search(query, filter, loadMore) { event ->
                withContext(Dispatchers.Main.immediate) {
                    val current = _uiState.value
                    if (current.query.trim() != query.trim() || current.selectedFilter != filter) return@withContext
                    when (event) {
                        is YTMusicRepository.SearchNetworkEvent.Slow -> {
                            val status = networkStatus ?: readSearchNetworkStatus().also { networkStatus = it }
                            val text = "$status • YouTube Music ainda buscando (${event.secondsLeft} s)."
                            val id = noticeId
                            if (id == null) noticeId = VzInfoCenter.showSearchWarning(text)
                            else VzInfoCenter.updateSearchWarning(id, text)
                        }
                        is YTMusicRepository.SearchNetworkEvent.Finished -> {
                            val id = noticeId
                            if (event.timedOut || (event.failed && id != null)) {
                                val text = if (event.timedOut) "A busca no YouTube Music demorou demais. Tente novamente."
                                    else "Não foi possível concluir a busca no YouTube Music. Tente novamente."
                                if (id != null) VzInfoCenter.updateSearchWarning(id, text, timedOut = true)
                                else VzInfoCenter.showError(VzInfoCenter.GLOBAL, text)
                                noticeId = null
                            } else if (id != null) {
                                VzInfoCenter.clearIfCurrent(VzInfoCenter.GLOBAL, id)
                                noticeId = null
                            }
                        }
                    }
                }
            }
        } finally {
            noticeId?.let { VzInfoCenter.clearIfCurrent(VzInfoCenter.GLOBAL, it) }
        }
    }

    private fun readSearchNetworkStatus(): String = try {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val capabilities = if (manager != null && network != null) manager.getNetworkCapabilities(network) else null
        val transport = when {
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Dados móveis"
            else -> "Rede"
        }
        when {
            manager == null -> "Estado da rede indisponível"
            network == null -> "Sem rede ativa"
            capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true -> "$transport com internet detectada"
            else -> "Internet não confirmada ($transport)"
        }
    } catch (_: SecurityException) {
        "Estado da rede indisponível"
    }

    private fun runSearch(query: String, filter: SearchFilter, isRefresh: Boolean, loadMore: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && !loadMore,
                    isLoadingMore = false,
                    isRefreshing = isRefresh,
                    hasSearched = true,
                    errorMessage = null,
                )
            }
            when (val result = searchWithFeedback(query, filter, loadMore)) {
                is SearchResult.Success -> {
                    filterCache[filter] = CachedTab(query, result.hits, result.hasMore)
                    // Só mostra se a query/aba ainda for essa (prefetch ou troca de aba
                    // no meio da busca não pode sobrescrever a aba atual).
                    if (_uiState.value.query.trim() == query.trim() && _uiState.value.selectedFilter == filter) {
                        _uiState.update { it.copy(isLoading = false, isRefreshing = false, hits = result.hits, hasMore = result.hasMore) }
                    }
                }
                is SearchResult.Failure -> {
                    if (_uiState.value.query.trim() == query.trim() && _uiState.value.selectedFilter == filter) {
                        _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = result.message) }
                    }
                }
            }
        }
    }

}
