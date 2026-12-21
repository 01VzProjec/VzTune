/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.ui.components.feedback.rememberDominantColor
import com.vztechcore.vztune.ui.components.text.VzAuth
import com.vztechcore.vztune.ui.components.text.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.ChevronRight
import com.vztechcore.vztune.ui.screens.artist.ArtistSubscribeButton
import com.vztechcore.vztune.ui.screens.artist.ArtistUiState
import com.vztechcore.vztune.ui.screens.artist.rememberArtistSubscription
import com.vztechcore.vztune.ui.screens.search.components.SearchResultCard
import com.vztechcore.vztune.ui.screens.search.components.ShortResultCard
import com.vztechcore.vztune.ui.screens.search.components.ShortsGridContent
import com.vztechcore.vztune.ui.screens.search.components.VideoResultCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import android.net.Uri
import com.vztechcore.vztune.core.domain.music.Album
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.search.SearchFilter
import com.vztechcore.vztune.core.domain.search.SearchHit
import com.vztechcore.vztune.data.download.TrackDownloadItem
import com.vztechcore.vztune.data.prefs.models.LocalPlaylist
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.ui.components.sheets.TrackOptionsSheet
import com.vztechcore.vztune.ui.screens.search.components.PlaylistFilterType
import com.vztechcore.vztune.ui.screens.search.components.SearchAutocomplete
import com.vztechcore.vztune.ui.screens.search.components.SearchBar
import com.vztechcore.vztune.ui.screens.search.components.SearchHome
import com.vztechcore.vztune.ui.screens.search.components.SearchErrorState
import com.vztechcore.vztune.ui.screens.search.components.SearchLoadingState
import com.vztechcore.vztune.ui.screens.search.components.SearchNoResultsState
import com.vztechcore.vztune.ui.screens.search.components.SearchPlaylistFilterTab
import com.vztechcore.vztune.ui.screens.search.components.SearchResultsContent

@Composable
fun SearchScreen(
    state: SearchUiState,
    favoriteKeys: Set<String> = emptySet(),
    downloadedKeys: Set<String> = emptySet(),
    activeDownloads: Map<String, TrackDownloadItem> = emptyMap(),
    localPlaylists: List<LocalPlaylist> = emptyList(),
    resolvedAlbum: Album? = null,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onFilterSelect: (SearchFilter) -> Unit,
    onSubmit: () -> Unit,
    onRefresh: () -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onLoadMore: () -> Unit,
    onHitClick: (SearchHit) -> Unit = {},
    onPlayNextClick: (Track) -> Unit = {},
    onAddToQueueClick: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit = {},
    onAddToPlaylist: (playlistId: String, track: Track) -> Unit = { _, _ -> },
    onRemoveFromPlaylist: (playlistId: String, track: Track) -> Unit = { _, _ -> },
    onCreatePlaylist: (name: String, coverUri: Uri?, track: Track) -> Unit = { _, _, _ -> },
    onDownloadTrack: (Track) -> Unit = {},
    onRemoveDownload: (Track) -> Unit = {},
    onOpenDownloadsScreen: () -> Unit = {},
    onPrepareTrackMenu: (Track) -> Unit = {},
    onOpenAlbum: (Album) -> Unit = {},
    onOpenArtistByName: (String) -> Unit = {},
    onOpenArtistForTrack: (Track, String) -> Unit = { _, _ -> },
    onOpenChannelForTrack: (Track) -> Unit = {},
    onTrackInfoClick: (Track) -> Unit = {},
    modifier: Modifier = Modifier,
    onHome: () -> Unit = {},
    onOpenVisit: (SearchProfileVisit) -> Unit = {},
    onVisitPlay: (SearchProfileVisit, Boolean) -> Unit = { _, _ -> },
    onVisitFollow: (SearchProfileVisit) -> Unit = {},
    followsVisit: (SearchProfileVisit) -> kotlinx.coroutines.flow.Flow<Boolean> = { kotlinx.coroutines.flow.flowOf(false) },
    searchByLyrics: suspend (String) -> List<Track> = { emptyList() },
    onCreatePlaylistWithDescription: ((String, Uri?, Track, String?) -> Unit)? = null,
) {
    var audioMode by remember { mutableStateOf<Boolean?>(null) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var saveFromAudio by remember { mutableStateOf<Track?>(null) }
    var createFromAudio by remember { mutableStateOf<Track?>(null) }
    audioMode?.let { singing ->
        SearchAudioSheet(singing, { audioMode = null }, { text ->
            audioMode = null
            onQueryChange(text)
            onSubmit()
        }, searchByLyrics, { track ->
            onHitClick(if (track.source == Source.YOUTUBE) SearchHit.VideoHit(track) else SearchHit.SongHit(track))
        }, { saveFromAudio = it })
    }
    saveFromAudio?.let { track ->
        com.vztechcore.vztune.ui.components.sheets.PlaylistPickerSheet(
            playlists = localPlaylists, track = track,
            onPick = { onAddToPlaylist(it.id, track); saveFromAudio = null },
            onRemove = { onRemoveFromPlaylist(it.id, track); saveFromAudio = null },
            onCreateClick = { saveFromAudio = null; createFromAudio = track },
            onDismiss = { saveFromAudio = null },
        )
    }
    createFromAudio?.let { track ->
        com.vztechcore.vztune.ui.screens.library.PlaylistDetailsSheet(
            onDismiss = { createFromAudio = null },
            onSave = { name, cover, description, _ ->
                if (onCreatePlaylistWithDescription != null) onCreatePlaylistWithDescription(name, cover, track, description)
                else onCreatePlaylist(name, cover, track)
                createFromAudio = null
            },
        )
    }
    var extraTab by remember(state.query) { mutableStateOf<String?>(null) }
    val extrasCurrent = state.extrasQuery == state.query.trim()
    val featured = state.featured.takeIf { extrasCurrent }
    val shortHits = if (extrasCurrent) state.shorts else emptyList()
    val accountHits = if (extrasCurrent) state.accounts else emptyList()
    var playlistFilter by remember { mutableStateOf(PlaylistFilterType.ALL) }
    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }

    LaunchedEffect(selectedTrackForMenu) {
        selectedTrackForMenu?.let { onPrepareTrackMenu(it) }
    }

    selectedTrackForMenu?.let { track ->
        val key = StoredTrack.from(track).key
        val isFav = key in favoriteKeys
        val isDownloaded = key in downloadedKeys
        val downloadItem = activeDownloads[key]
        TrackOptionsSheet(
            track = track,
            resolvedAlbum = resolvedAlbum,
            isFavorite = isFav,
            isDownloaded = isDownloaded,
            downloadItem = downloadItem,
            localPlaylists = localPlaylists,
            onDismiss = { selectedTrackForMenu = null },
            onToggleFavorite = onToggleFavorite,
            onAddToPlaylist = onAddToPlaylist,
            onRemoveFromPlaylist = onRemoveFromPlaylist,
            onCreatePlaylist = onCreatePlaylist,
            onCreatePlaylistWithDescription = onCreatePlaylistWithDescription,
            onPlayNext = onPlayNextClick,
            onAddToQueue = onAddToQueueClick,
            onDownload = onDownloadTrack,
            onRemoveDownload = onRemoveDownload,
            onOpenDownloadsScreen = onOpenDownloadsScreen,
            onOpenAlbum = onOpenAlbum,
            onOpenArtistByName = onOpenArtistByName,
            onOpenArtistForTrack = onOpenArtistForTrack,
            onOpenChannelForTrack = onOpenChannelForTrack,
            onTrackInfo = onTrackInfoClick,
        )
    }

    val displayedHits = remember(state.hits, state.selectedFilter, playlistFilter) {
        if (state.selectedFilter == SearchFilter.PLAYLISTS) {
            val playlistHits = state.hits.filterIsInstance<SearchHit.PlaylistHit>()
            val otherHits = state.hits.filter { it !is SearchHit.PlaylistHit }

            val filteredPlaylists = when (playlistFilter) {
                PlaylistFilterType.MUSIC -> playlistHits.filter { it.playlist.source == Source.YOUTUBE_MUSIC }
                PlaylistFilterType.VIDEO -> playlistHits.filter { it.playlist.source == Source.YOUTUBE }
                PlaylistFilterType.ALL -> {
                    val ytm = playlistHits.filter { it.playlist.source == Source.YOUTUBE_MUSIC }
                    val yt = playlistHits.filter { it.playlist.source == Source.YOUTUBE }
                    val interleaved = mutableListOf<SearchHit.PlaylistHit>()
                    val maxLen = maxOf(ytm.size, yt.size)
                    for (i in 0 until maxLen) {
                        if (i < ytm.size) interleaved.add(ytm[i])
                        if (i < yt.size) interleaved.add(yt[i])
                    }
                    interleaved
                }
            }
            otherHits + filteredPlaylists
        } else {
            state.hits
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        SearchBar(
            query = state.query,
            onQueryChange = onQueryChange,
            onFocusChanged = onFocusChanged,
            onSubmit = onSubmit,
            selectedFilter = state.selectedFilter,
            onFilterSelect = { extraTab = null; onFilterSelect(it) },
            extraTab = extraTab,
            onExtraTab = { extraTab = it },
            showFilters = state.hasSearched,
            onHome = { focus.clearFocus(); onHome() },
            onVoice = { focus.clearFocus(); audioMode = false },
            onSing = { focus.clearFocus(); audioMode = true },
        )

        if (state.hasSearched && !state.showHomeState && !state.showSuggestionsState && extraTab == null && state.selectedFilter == SearchFilter.PLAYLISTS) {
            SearchPlaylistFilterTab(
                selected = playlistFilter,
                onSelect = { playlistFilter = it }
            )
        }

        when {
            state.showHomeState -> SearchHome(
                recentTracks = state.recentTracks,
                history = state.history,
                related = state.relatedQueries,
                visits = state.profileVisits,
                queryTimes = state.historyQueryTimes,
                onReuseQuery = { q -> onQueryChange(q) },
                onOpenVisit = onOpenVisit,
                onVisitPlay = onVisitPlay,
                onVisitFollow = onVisitFollow,
                followsVisit = followsVisit,
                onPickTrack = { track ->
                    val hit = if (track.source == Source.YOUTUBE) SearchHit.VideoHit(track) else SearchHit.SongHit(track)
                    onHitClick(hit)
                },
                onPickQuery = { q ->
                    onQueryChange(q)
                    onSubmit()
                },
                onRemoveHistory = onRemoveHistory,
                onClearHistory = onClearHistory,
            )
            state.showSuggestionsState -> SearchAutocomplete(
                query = state.query,
                suggestions = state.suggestions,
                sources = state.suggestionSources,
                onPickQuery = { q ->
                    onQueryChange(q)
                    onSubmit()
                },
                onPickSong = { track -> onHitClick(SearchHit.SongHit(track)) },
            )
            extraTab != null && state.extrasLoading -> SearchLoadingState(video = false)
            extraTab == "Contas" -> {
                if (accountHits.isEmpty()) SearchNoResultsState(query = state.query)
                else SearchResultsContent(accountHits, false, state.isRefreshing, onRefresh, {},
                    onHitClick, onPlayNextClick, onTrackMoreClick = { selectedTrackForMenu = it })
            }
            extraTab == "Shorts" -> {
                if (shortHits.isEmpty()) SearchNoResultsState(query = state.query)
                else ShortsGridContent(shortHits.take(60), false, state.isRefreshing, onRefresh, {},
                    onHitClick, onTrackMoreClick = { selectedTrackForMenu = it }, columns = 3)
            }
            state.isLoading -> SearchLoadingState(video = state.selectedFilter == SearchFilter.VIDEOS)
            state.errorMessage != null -> SearchErrorState(
                message = state.errorMessage,
                onRetry = onSubmit,
            )
            state.selectedFilter == SearchFilter.ALL && featured != null -> {
                val playlists = displayedHits.filterIsInstance<SearchHit.PlaylistHit>().take(20)
                val ordered = remember(displayedHits, featured) {
                    val seed = featured.recent.first().stableKey
                    val remaining = displayedHits.filter { it.stableKey != seed && it !is SearchHit.ShortHit }
                    val songs = remaining.filterIsInstance<SearchHit.SongHit>().iterator()
                    val videos = remaining.filterIsInstance<SearchHit.VideoHit>().iterator()
                    val tracks = buildList<SearchHit> {
                        while (songs.hasNext() || videos.hasNext()) {
                            if (songs.hasNext()) add(songs.next())
                            if (videos.hasNext()) add(videos.next())
                        }
                    }
                    val other = remaining.filterNot { it is SearchHit.SongHit || it is SearchHit.VideoHit }
                    val tail = tracks.drop(10).chunked(3)
                    tracks.take(10) + buildList {
                        for (i in 0 until maxOf(tail.size, other.size)) {
                            tail.getOrNull(i)?.let { addAll(it) }
                            other.getOrNull(i)?.let { add(it) }
                        }
                    }
                }
                SearchResultsContent(
                    ordered, state.isLoadingMore, state.isRefreshing, onRefresh, onLoadMore,
                    onHitClick, onPlayNextClick, onAddToQueueClick,
                    onTrackMoreClick = { selectedTrackForMenu = it }, forceCompact = true,
                    header = {
                        SearchFeaturedSection(featured, onHitClick, onPlayNextClick, onAddToQueueClick,
                            { selectedTrackForMenu = it }, onVisitFollow, followsVisit)
                        if (playlists.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Playlists", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                IconButton(onClick = { onFilterSelect(SearchFilter.PLAYLISTS) }) {
                                    Icon(VzIcons.ChevronRight, "Ver todas as playlists")
                                }
                            }
                            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                                items(playlists, key = { it.stableKey }) { hit ->
                                    SearchYouTubePlaylistCard(hit, { onHitClick(hit) }, Modifier.width(164.dp), square = true)
                                }
                            }
                        }
                    },
                    middleIndex = minOf(10, ordered.count { it is SearchHit.SongHit || it is SearchHit.VideoHit }),
                    middle = if (shortHits.isEmpty()) null else {{
                        Text("Shorts", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(shortHits.take(30), key = { it.stableKey }) { hit ->
                                androidx.compose.foundation.layout.Box(Modifier.width(128.dp)) {
                                    ShortResultCard(hit, { onHitClick(hit) }, { selectedTrackForMenu = hit.track })
                                }
                            }
                        }
                    }},
                    profileRow = { SearchProfileResult(it, onHitClick, onVisitPlay, onVisitFollow, followsVisit) },
                )
            }
            state.isEmptyResult || (state.selectedFilter == SearchFilter.PLAYLISTS && displayedHits.isEmpty()) ||
                (state.selectedFilter == SearchFilter.ARTISTS && displayedHits.none {
                    it is SearchHit.ArtistHit && it.artist.source != Source.YOUTUBE
                }) -> SearchNoResultsState(query = state.query)
            else -> SearchResultsContent(
                hits = if (state.selectedFilter == SearchFilter.ARTISTS) displayedHits.filterNot {
                    it is SearchHit.ArtistHit && it.artist.source == Source.YOUTUBE
                } else displayedHits,
                profileRow = if (state.selectedFilter == SearchFilter.ALL || state.selectedFilter == SearchFilter.ARTISTS) {{ hit ->
                    SearchProfileResult(hit, onHitClick, onVisitPlay, onVisitFollow, followsVisit)
                }} else null,
                isLoadingMore = state.isLoadingMore,
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                onLoadMore = onLoadMore,
                onHitClick = onHitClick,
                onPlayNextClick = onPlayNextClick,
                onTrackMoreClick = { track -> selectedTrackForMenu = track },
            )
        }
    }
}

@Composable
fun SearchYouTubePlaylistCard(
    hit: SearchHit.PlaylistHit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    square: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (square) 1f else 16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            AsyncImage(
                model = hit.playlist.thumbnailUrl,
                contentDescription = hit.playlist.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = hit.playlist.title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${hit.playlist.owner} • Playlist",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchProfileResult(
    hit: SearchHit.ArtistHit, onHitClick: (SearchHit) -> Unit,
    onPlay: (SearchProfileVisit, Boolean) -> Unit, onFollow: (SearchProfileVisit) -> Unit,
    follows: (SearchProfileVisit) -> kotlinx.coroutines.flow.Flow<Boolean>,
) {
    val a = hit.artist
    val profile = SearchProfileVisit(a.id, a.name, a.thumbnailUrl, a.source == Source.YOUTUBE)
    if (profile.channel) SearchResultCard(hit, { onHitClick(hit) }, {}, {})
    else SearchVisitRow(profile, { onHitClick(hit) }, { onPlay(profile, it) }, { onFollow(profile) }, follows) { menu ->
        SearchResultCard(hit, { onHitClick(hit) }, menu, {}, showArtistMenu = true)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchFeaturedSection(
    featured: SearchFeaturedProfile, onHitClick: (SearchHit) -> Unit,
    onNext: (Track) -> Unit, onQueue: (Track) -> Unit, onMore: (Track) -> Unit,
    onFollow: (SearchProfileVisit) -> Unit,
    follows: (SearchProfileVisit) -> kotlinx.coroutines.flow.Flow<Boolean>,
) {
    val profile = featured.visit
    val following by remember(profile.key, follows) { follows(profile) }.collectAsStateWithLifecycle(initialValue = false)
    val artistState = remember(profile.key, featured.subscriptionChannelId) {
        ArtistUiState(artistId = profile.id, name = profile.name, subscriptionChannelId = featured.subscriptionChannelId)
    }
    val remote = rememberArtistSubscription(artistState)
    var login by remember(profile.key) { mutableStateOf(false) }
    val render: @Composable (SearchHit) -> Unit = { hit ->
        when (hit) {
            is SearchHit.VideoHit -> VideoResultCard(hit, { onHitClick(hit) }, { onMore(hit.track) })
            is SearchHit.SongHit -> SearchResultCard(hit, { onHitClick(hit) }, { onMore(hit.track) }, onNext, onQueue)
            else -> Unit
        }
    }
    render(featured.recent.first())
    val accent = rememberDominantColor(profile.avatar)
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp))
        .background(lerp(accent, Color.Black, 0.65f)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(profile.avatar, null, Modifier.size(56.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) {
                Text(profile.name, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                featured.handle?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color.White) }
                profile.subscribers?.let { Text(it, color = Color.White) }
                featured.total?.let { Text(it, color = Color.White) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtistSubscribeButton(
                vzSubscribed = following, ytSubscribed = remote.subscribed, hasAccount = remote.hasAccount,
                checking = remote.checking, onRecheck = remote.retry, onVzToggle = { onFollow(profile) },
                onYtClick = { remote.channelId?.let(VzAuth::openSubscribe) }, onNeedLogin = { login = true },
                allowYouTube = remote.channelId != null,
            )
            OutlinedButton(onClick = { onHitClick(featured.hit) }) { Text("Ver canal", color = Color.White) }
        }
        Text(if (profile.channel) "Vídeos mais recentes" else "Músicas do artista",
            color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
        val pages = featured.recent.chunked(if (profile.channel) 1 else 3)
        val pager = rememberPagerState { pages.size }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
            Column(Modifier.fillMaxWidth()) { pages[page].forEach { render(it) } }
        }
    }
    if (login) VzLoginExplainerSheet(onDismiss = { login = false })
}
