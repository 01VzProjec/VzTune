#!/usr/bin/env python3
"""Apply smart YouTube / YouTube Music link handling to VzTune Search."""

from pathlib import Path
import sys

ROOT_MARKER = Path("app/src/main/kotlin/com/vztechcore/vztune")

SEARCH_LINK_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchLink.kt")
SEARCH_UI_STATE_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchUiState.kt")
SEARCH_BAR_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/search/SearchBar.kt")
SEARCH_SCREEN_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchScreen.kt")
SEARCH_VIEW_MODEL_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchViewModel.kt")
YOUTUBE_REPO_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt")
YTMUSIC_REPO_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicRepository.kt")

SEARCH_LINK_CONTENT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

enum class SearchLinkMode(val label: String) {
    VIDEO("Vídeos"),
    SONG("Músicas"),
    SHORT("Shorts"),
}

sealed interface SearchLink {
    data class Playlist(
        val listId: String,
        val isMusicDomain: Boolean,
    ) : SearchLink

    data class Channel(
        val rawId: String,
        val isMusicDomain: Boolean,
        val needsResolve: Boolean,
    ) : SearchLink

    data class Video(
        val videoId: String,
    ) : SearchLink

    data class Song(
        val videoId: String,
    ) : SearchLink

    data class Short(
        val videoId: String,
    ) : SearchLink
}

private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val ALLOWED_HOSTS = setOf("youtube.com", "music.youtube.com", "youtu.be")
private val RAW_HOST_PREFIXES = listOf(
    "www.youtube.com",
    "m.youtube.com",
    "music.youtube.com",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
    "youtube.com",
    "youtu.be",
)

fun looksLikeSearchLink(input: String): Boolean {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return false
    val lower = trimmed.lowercase()
    if (lower.startsWith("http://") || lower.startsWith("https://")) return true
    if (lower.startsWith("www.")) return true
    return RAW_HOST_PREFIXES.any { prefix ->
        lower == prefix ||
            lower.startsWith("$prefix/") ||
            lower.startsWith("$prefix?") ||
            lower.startsWith("$prefix#")
    }
}

fun parseSearchLink(input: String): SearchLink? {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null

    val lower = trimmed.lowercase()
    val withScheme = when {
        lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
        "://" in trimmed -> return null
        looksLikeSearchLink(trimmed) -> "https://$trimmed"
        else -> return null
    }

    val withoutFragment = withScheme.substringBefore('#')
    val schemeSep = withoutFragment.indexOf("://")
    if (schemeSep <= 0) return null

    val scheme = withoutFragment.substring(0, schemeSep).lowercase()
    if (scheme != "http" && scheme != "https") return null

    val rest = withoutFragment.substring(schemeSep + 3)
    val pathStart = rest.indexOfFirst { it == '/' || it == '?' }
    val authority = if (pathStart >= 0) rest.substring(0, pathStart) else rest
    val pathAndQuery = if (pathStart >= 0) rest.substring(pathStart) else ""

    if (authority.isEmpty() || '@' in authority) return null
    val rawHost = authority.substringBefore(':').lowercase()
    val normalizedHost = normalizeHost(rawHost)
    if (normalizedHost !in ALLOWED_HOSTS) return null

    val rawPath = pathAndQuery.substringBefore('?')
    val rawQuery = if ('?' in pathAndQuery) pathAndQuery.substringAfter('?') else ""
    val queryParams = parseQueryParams(rawQuery)
    val segments = rawPath.split('/').filter { it.isNotEmpty() }

    // Validate `v` strictly whenever present (case-insensitive key matching).
    val hasVideoParam = queryParams.containsKey("v")
    val videoParam = queryParams["v"]
    if (hasVideoParam && (videoParam == null || !VIDEO_ID_REGEX.matches(videoParam))) {
        return null
    }

    val listId = queryParams["list"]?.takeIf { it.isNotBlank() && it.none(Char::isWhitespace) }

    if (normalizedHost == "youtu.be") {
        // Limitation: youtu.be/<id> URLs do not distinguish Shorts from standard videos.
        if (segments.size != 1) return null
        val id = segments[0]
        if (!VIDEO_ID_REGEX.matches(id)) return null
        return SearchLink.Video(videoId = id)
    }

    val isMusicDomain = normalizedHost == "music.youtube.com"
    val first = segments.firstOrNull()?.lowercase() ?: return null

    return when {
        first == "watch" -> when {
            videoParam != null -> {
                if (isMusicDomain) SearchLink.Song(videoId = videoParam)
                else SearchLink.Video(videoId = videoParam)
            }
            listId != null -> SearchLink.Playlist(listId = listId, isMusicDomain = isMusicDomain)
            else -> null
        }

        first == "shorts" -> {
            val id = segments.getOrNull(1) ?: return null
            if (!VIDEO_ID_REGEX.matches(id)) return null
            SearchLink.Short(videoId = id)
        }

        first == "playlist" -> {
            if (listId == null) return null
            SearchLink.Playlist(listId = listId, isMusicDomain = isMusicDomain)
        }

        first == "channel" -> {
            val rawId = segments.getOrNull(1)?.takeIf { it.startsWith("UC") && it.length > 2 } ?: return null
            SearchLink.Channel(rawId = rawId, isMusicDomain = isMusicDomain, needsResolve = false)
        }

        segments[0].startsWith("@") -> {
            val handle = segments[0].takeIf { it.length > 1 } ?: return null
            SearchLink.Channel(rawId = handle, isMusicDomain = isMusicDomain, needsResolve = true)
        }

        first == "c" || first == "user" -> {
            val name = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            SearchLink.Channel(rawId = "${segments[0]}/$name", isMusicDomain = isMusicDomain, needsResolve = true)
        }

        isMusicDomain && (first == "artist" || first == "browse") -> {
            val rawId = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            SearchLink.Channel(
                rawId = rawId,
                isMusicDomain = true,
                needsResolve = !rawId.startsWith("UC"),
            )
        }

        else -> null
    }
}

private fun normalizeHost(rawHost: String): String {
    var host = rawHost
    while (host.startsWith("www.") || host.startsWith("m.")) {
        host = when {
            host.startsWith("www.") -> host.removePrefix("www.")
            else -> host.removePrefix("m.")
        }
    }
    return if (host == "youtube-nocookie.com") "youtube.com" else host
}

private fun parseQueryParams(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val result = LinkedHashMap<String, String>()
    for (part in rawQuery.split('&')) {
        if (part.isEmpty()) continue
        val eq = part.indexOf('=')
        val rawKey = if (eq >= 0) part.substring(0, eq) else part
        val rawVal = if (eq >= 0) part.substring(eq + 1) else ""
        val key = percentDecode(rawKey).lowercase()
        val value = percentDecode(rawVal)
        result.putIfAbsent(key, value)
    }
    return result
}

private fun percentDecode(value: String): String {
    if ('%' !in value && '+' !in value) return value
    val bytes = ByteArray(value.length)
    var out = 0
    var i = 0
    while (i < value.length) {
        val c = value[i]
        when {
            c == '+' -> {
                bytes[out++] = ' '.code.toByte()
                i++
            }
            c == '%' && i + 2 < value.length -> {
                val hi = value[i + 1].digitToIntOrNull(16)
                val lo = value[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    bytes[out++] = ((hi shl 4) or lo).toByte()
                    i += 3
                } else {
                    bytes[out++] = c.code.toByte()
                    i++
                }
            }
            else -> {
                val encoded = c.toString().toByteArray(Charsets.UTF_8)
                for (b in encoded) {
                    if (out < bytes.size) bytes[out++] = b
                }
                i++
            }
        }
    }
    return String(bytes, 0, out, Charsets.UTF_8)
}
'''

PATCHES = [
    # SearchUiState.kt
    (
        SEARCH_UI_STATE_PATH,
        "    val featured: SearchFeaturedProfile? = null,\n)",
        "    val featured: SearchFeaturedProfile? = null,\n    val linkMode: SearchLinkMode? = null,\n)",
        "val linkMode: SearchLinkMode? = null",
    ),
    # SearchBar.kt - signature
    (
        SEARCH_BAR_PATH,
        "    extraTab: String? = null,\n    onExtraTab: (String) -> Unit = {},\n) {",
        "    extraTab: String? = null,\n    onExtraTab: (String) -> Unit = {},\n    lockedFilterLabel: String? = null,\n) {",
        "lockedFilterLabel: String? = null",
    ),
    # SearchBar.kt - call FilterChipRow
    (
        SEARCH_BAR_PATH,
        "            FilterChipRow(selectedFilter, onFilterSelect, extraTab, onExtraTab)",
        "            FilterChipRow(selectedFilter, onFilterSelect, extraTab, onExtraTab, lockedFilterLabel)",
        "FilterChipRow(selectedFilter, onFilterSelect, extraTab, onExtraTab, lockedFilterLabel)",
    ),
    # SearchBar.kt - FilterChipRow implementation
    (
        SEARCH_BAR_PATH,
        """@Composable
private fun FilterChipRow(
    selected: SearchFilter, onSelect: (SearchFilter) -> Unit,
    extraTab: String?, onExtraTab: (String) -> Unit,
) {
    val tabs = listOf(
        SearchFilter.ALL.label to SearchFilter.ALL, SearchFilter.SONGS.label to SearchFilter.SONGS,
        SearchFilter.ALBUMS.label to SearchFilter.ALBUMS, SearchFilter.ARTISTS.label to SearchFilter.ARTISTS,
        SearchFilter.PLAYLISTS.label to SearchFilter.PLAYLISTS, "Canais" to null,
        SearchFilter.VIDEOS.label to SearchFilter.VIDEOS, "Shorts" to null,
    )
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, key = { it.first }) { (label, filter) ->
            val isSelected = if (extraTab != null) label == extraTab else filter == selected
            val bg = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f)
            val fg = if (isSelected) Color.Black else Color.White.copy(alpha = 0.75f)
            Box(Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { if (filter != null) onSelect(filter) else onExtraTab(label) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
            }
        }
    }
}""",
        """@Composable
private fun FilterChipRow(
    selected: SearchFilter, onSelect: (SearchFilter) -> Unit,
    extraTab: String?, onExtraTab: (String) -> Unit,
    lockedLabel: String? = null,
) {
    val allTabs = listOf(
        SearchFilter.ALL.label to SearchFilter.ALL, SearchFilter.SONGS.label to SearchFilter.SONGS,
        SearchFilter.ALBUMS.label to SearchFilter.ALBUMS, SearchFilter.ARTISTS.label to SearchFilter.ARTISTS,
        SearchFilter.PLAYLISTS.label to SearchFilter.PLAYLISTS, "Canais" to null,
        SearchFilter.VIDEOS.label to SearchFilter.VIDEOS, "Shorts" to null,
    )
    val tabs = if (lockedLabel != null) allTabs.filter { it.first == lockedLabel } else allTabs
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, key = { it.first }) { (label, filter) ->
            val isSelected = if (lockedLabel != null) true else if (extraTab != null) label == extraTab else filter == selected
            val bg = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f)
            val fg = if (isSelected) Color.Black else Color.White.copy(alpha = 0.75f)
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable(enabled = lockedLabel == null) { if (filter != null) onSelect(filter) else onExtraTab(label) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
            }
        }
    }
}""",
        "lockedLabel: String? = null",
    ),
    # SearchScreen.kt - derive activeExtraTab and lockedFilterLabel
    (
        SEARCH_SCREEN_PATH,
        "    var extraTab by rememberSaveable(state.query) { mutableStateOf<String?>(null) }\n    val extrasCurrent = state.extrasQuery == state.query.trim()",
        "    var extraTab by rememberSaveable(state.query) { mutableStateOf<String?>(null) }\n    val isShortLink = state.linkMode == SearchLinkMode.SHORT\n    val activeExtraTab = if (isShortLink) \"Shorts\" else extraTab\n    val lockedFilterLabel = state.linkMode?.label\n    val extrasCurrent = state.extrasQuery == state.query.trim()",
        "val isShortLink = state.linkMode == SearchLinkMode.SHORT",
    ),
    # SearchScreen.kt - SearchBar call
    (
        SEARCH_SCREEN_PATH,
        """            selectedFilter = state.selectedFilter,
            onFilterSelect = { extraTab = null; onFilterSelect(it) },
            extraTab = extraTab,
            onExtraTab = { extraTab = it },
            showFilters = state.hasSearched,""",
        """            selectedFilter = state.selectedFilter,
            onFilterSelect = { extraTab = null; onFilterSelect(it) },
            extraTab = activeExtraTab,
            onExtraTab = { if (state.linkMode == null) extraTab = it },
            lockedFilterLabel = lockedFilterLabel,
            showFilters = state.hasSearched,""",
        "lockedFilterLabel = lockedFilterLabel",
    ),
    # SearchScreen.kt - playlist filter tab condition
    (
        SEARCH_SCREEN_PATH,
        "        if (state.hasSearched && !state.showHomeState && !state.showSuggestionsState && extraTab == null && state.selectedFilter == SearchFilter.PLAYLISTS) {",
        "        if (state.hasSearched && !state.showHomeState && !state.showSuggestionsState && activeExtraTab == null && state.linkMode == null && state.selectedFilter == SearchFilter.PLAYLISTS) {",
        "activeExtraTab == null && state.linkMode == null",
    ),
    # SearchScreen.kt - extraTab loading / Canais / Shorts branches
    (
        SEARCH_SCREEN_PATH,
        """            extraTab != null && state.extrasLoading -> SearchLoadingState(video = false)
            extraTab == "Canais" -> {
                if (accountHits.isEmpty()) SearchNoResultsState(query = state.query)
                else SearchResultsContent(accountHits, false, state.isRefreshing, onRefresh, {},
                    onHitClick, onPlayNextClick, onTrackMoreClick = { selectedTrackForMenu = it }, listState = channelsScroll)
            }
            extraTab == "Shorts" -> {""",
        """            activeExtraTab != null && (state.extrasLoading || (isShortLink && state.isLoading)) -> SearchLoadingState(video = false)
            activeExtraTab == "Canais" -> {
                if (accountHits.isEmpty()) SearchNoResultsState(query = state.query)
                else SearchResultsContent(accountHits, false, state.isRefreshing, onRefresh, {},
                    onHitClick, onPlayNextClick, onTrackMoreClick = { selectedTrackForMenu = it }, listState = channelsScroll)
            }
            activeExtraTab == "Shorts" -> {""",
        "activeExtraTab != null && (state.extrasLoading || (isShortLink && state.isLoading))",
    ),
    # SearchViewModel.kt - import LibraryMediaKind
    (
        SEARCH_VIEW_MODEL_PATH,
        "import com.vztechcore.vztune.core.domain.music.Source\n",
        "import com.vztechcore.vztune.core.domain.music.LibraryMediaKind\nimport com.vztechcore.vztune.core.domain.music.Source\n",
        "import com.vztechcore.vztune.core.domain.music.LibraryMediaKind",
    ),
    # SearchViewModel.kt - onQueryChange exit linkMode and skip suggestions for link-like text
    (
        SEARCH_VIEW_MODEL_PATH,
        """        _uiState.update {
            it.copy(
                query = value,
                errorMessage = null,
                hasSearched = false,
                hits = emptyList(),
                hasMore = false,
                isLoading = false,
                isLoadingMore = false,
                isRefreshing = false,
            )
        }
        val trimmed = value.trim()""",
        """        _uiState.update {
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
        }""",
        "if (looksLikeSearchLink(trimmed))",
    ),
    # SearchViewModel.kt - ignore filter changes in linkMode
    (
        SEARCH_VIEW_MODEL_PATH,
        """    fun onFilterSelect(filter: SearchFilter) {
        if (filter == _uiState.value.selectedFilter) return""",
        """    fun onFilterSelect(filter: SearchFilter) {
        if (_uiState.value.linkMode != null) return
        if (filter == _uiState.value.selectedFilter) return""",
        "if (_uiState.value.linkMode != null) return",
    ),
    # SearchViewModel.kt - onSubmit and onRefresh link handling
    (
        SEARCH_VIEW_MODEL_PATH,
        """    fun onSubmit() {
        val query = _uiState.value.query.trim()
        if (query.isEmpty()) return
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
        loadSearchExtras(_uiState.value.query.trim())
        filterCache.clear()
        val selected = _uiState.value.selectedFilter
        runSearch(_uiState.value.query, selected, isRefresh = true, loadMore = false)
    }""",
        """    fun onSubmit() {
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
    }""",
        "private fun handleLinkSubmit(query: String",
    ),
    # SearchViewModel.kt - companion constant
    (
        SEARCH_VIEW_MODEL_PATH,
        "        const val SUGGESTION_CACHE_TTL_MS = 24L * 60 * 60 * 1000L",
        "        const val SUGGESTION_CACHE_TTL_MS = 24L * 60 * 60 * 1000L\n        const val LINK_ERROR_MESSAGE = \"Não foi possível abrir esse link. Confira o link e tente de novo.\"",
        "const val LINK_ERROR_MESSAGE =",
    ),
    # SearchViewModel.kt - ignore onLoadMore in linkMode
    (
        SEARCH_VIEW_MODEL_PATH,
        """    fun onLoadMore() {
        val state = _uiState.value
        if (state.isLoadingMore || state.isLoading || !state.hasMore) return""",
        """    fun onLoadMore() {
        val state = _uiState.value
        if (state.linkMode != null) return
        if (state.isLoadingMore || state.isLoading || !state.hasMore) return""",
        "if (state.linkMode != null) return",
    ),
    # YouTubeRepository.kt - thin public metadata helper
    (
        YOUTUBE_REPO_PATH,
        """    /**
     * Direct lookup by videoId via getStreamExtractor — no scoring needed.
     * Falls back to null on any error (removed video, private, etc).
     */
    private fun extractMetadataForId(videoId: String): VideoMetadata? {""",
        """    /** Public metadata lookup for a single YouTube video or Short by ID. */
    suspend fun getVideoMetadataById(videoId: String): VideoMetadata? = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || !NewPipeInitializer.ensureInitialized(downloader)) return@withContext null
        extractMetadataForId(videoId)
    }

    /**
     * Direct lookup by videoId via getStreamExtractor — no scoring needed.
     * Falls back to null on any error (removed video, private, etc).
     */
    private fun extractMetadataForId(videoId: String): VideoMetadata? {""",
        "suspend fun getVideoMetadataById(videoId: String)",
    ),
    # YTMusicRepository.kt - thin public song helper
    (
        YTMUSIC_REPO_PATH,
        "    suspend fun getArtistFromVideo(videoId: String): Artist? =",
        """    /** Public metadata lookup for a single YouTube Music song by video ID. */
    suspend fun getSongById(videoId: String): Track? = withContext(Dispatchers.IO) {
        val playerJson = runCatching { InnerTube.player(videoId) }.getOrNull()
            ?: return@withContext null
        val details = playerJson.optJSONObject("videoDetails")
            ?: return@withContext null
        val title = details.optString("title").takeIf { it.isNotBlank() && it != "null" }
            ?: return@withContext null
        val author = details.optString("author").takeIf { it.isNotBlank() && it != "null" }
            .orEmpty()
        val durationSeconds = details.optString("lengthSeconds").toLongOrNull() ?: 0L
        Track(
            id = videoId,
            title = title,
            artist = YTMusicTextUtils.cleanArtistName(author),
            durationSeconds = durationSeconds,
            thumbnailUrl = YTMusicThumbnailUtils.extractThumbnailFromPlayer(playerJson),
            source = Source.YOUTUBE_MUSIC,
        )
    }

    suspend fun getArtistFromVideo(videoId: String): Artist? =""",
        "suspend fun getSongById(videoId: String)",
    ),
]


def main() -> int:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path.cwd().resolve()
    if not (root / ROOT_MARKER).is_dir():
        print(f"ERROR: Could not find VzTune root at {root} (missing {ROOT_MARKER}).", file=sys.stderr)
        return 1

    # Stage all changes in memory first so we never leave partial edits on error.
    staged: dict[Path, str] = {}
    status_lines: list[str] = []

    target_link_file = root / SEARCH_LINK_PATH
    if target_link_file.exists() and target_link_file.read_text(encoding="utf-8") == SEARCH_LINK_CONTENT:
        status_lines.append(f"SKIP (already up to date): {SEARCH_LINK_PATH}")
    else:
        staged[target_link_file] = SEARCH_LINK_CONTENT
        status_lines.append(f"CREATE: {SEARCH_LINK_PATH}")

    file_cache: dict[Path, str] = {}
    for rel_path, old, new, already_marker in PATCHES:
        abs_path = root / rel_path
        if not abs_path.is_file():
            print(f"ERROR: Missing expected file: {abs_path}", file=sys.stderr)
            return 1
        if abs_path not in file_cache:
            file_cache[abs_path] = abs_path.read_text(encoding="utf-8")

        content = file_cache[abs_path]
        if already_marker in content:
            status_lines.append(f"SKIP (already patched): {rel_path} [{already_marker}]")
            continue

        count = content.count(old)
        if count != 1:
            print(
                f"ERROR: Expected 1 match for anchor in {rel_path} (marker: {already_marker}), found {count}.",
                file=sys.stderr,
            )
            return 1

        file_cache[abs_path] = content.replace(old, new, 1)
        staged[abs_path] = file_cache[abs_path]
        status_lines.append(f"PATCH: {rel_path} [{already_marker}]")

    for path, content in staged.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")

    for line in status_lines:
        print(line)
    print(f"Done. Wrote {len(staged)} file(s).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())