/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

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
            onFilterSelect = onFilterSelect,
            showFilters = state.hasSearched,
            onHome = { focus.clearFocus(); onHome() },
            onVoice = { focus.clearFocus(); audioMode = false },
            onSing = { focus.clearFocus(); audioMode = true },
        )

        if (state.hasSearched && !state.showHomeState && !state.showSuggestionsState && state.selectedFilter == SearchFilter.PLAYLISTS) {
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
            state.isLoading -> SearchLoadingState(video = state.selectedFilter == SearchFilter.VIDEOS)
            state.errorMessage != null -> SearchErrorState(
                message = state.errorMessage,
                onRetry = onSubmit,
            )
            state.isEmptyResult || (state.selectedFilter == SearchFilter.PLAYLISTS && displayedHits.isEmpty()) -> SearchNoResultsState(query = state.query)
            else -> SearchResultsContent(
                hits = displayedHits,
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
    modifier: Modifier = Modifier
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
                .aspectRatio(16f / 9f)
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
