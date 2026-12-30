/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyListState
import com.vztechcore.vztune.ui.components.cards.ChannelPlaylistCard
import com.vztechcore.vztune.ui.components.search.SearchVisitRow
import com.vztechcore.vztune.ui.components.sheets.SearchAudioSheet

import com.vztechcore.vztune.ui.components.subscribe.SubscribePlatform
import com.vztechcore.vztune.ui.components.subscribe.VzSubscribeButton

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import com.vztechcore.vztune.ui.components.cards.ShortCard
import com.vztechcore.vztune.ui.components.cards.ShortsOptionsSheet
import com.vztechcore.vztune.core.domain.music.Playlist
import com.vztechcore.vztune.ui.components.cards.PlaylistOptionsSheet
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import androidx.compose.foundation.pager.PageSize
import androidx.compose.ui.res.painterResource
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.ui.components.feedback.rememberDominantColor
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.auth.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.screens.artist.ArtistUiState
import com.vztechcore.vztune.ui.screens.artist.rememberArtistSubscription
import com.vztechcore.vztune.ui.components.search.SearchResultCard
import com.vztechcore.vztune.ui.components.search.ShortsGridContent
import com.vztechcore.vztune.ui.components.search.VideoResultCard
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
import com.vztechcore.vztune.ui.components.search.PlaylistFilterType
import com.vztechcore.vztune.ui.components.search.SearchAutocomplete
import com.vztechcore.vztune.ui.components.search.SearchBar
import com.vztechcore.vztune.ui.components.search.SearchHome
import com.vztechcore.vztune.ui.components.search.SearchErrorState
import com.vztechcore.vztune.ui.components.search.SearchLoadingState
import com.vztechcore.vztune.ui.components.search.SearchNoResultsState
import com.vztechcore.vztune.ui.components.search.SearchPlaylistFilterTab
import com.vztechcore.vztune.ui.components.search.SearchResultsContent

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
        com.vztechcore.vztune.ui.components.sheets.PlaylistDetailsSheet(
            onDismiss = { createFromAudio = null },
            onSave = { name, cover, description, _ ->
                if (onCreatePlaylistWithDescription != null) onCreatePlaylistWithDescription(name, cover, track, description)
                else onCreatePlaylist(name, cover, track)
                createFromAudio = null
            },
        )
    }
    var extraTab by rememberSaveable(state.query) { mutableStateOf<String?>(null) }
    val isShortLink = state.linkMode == SearchLinkMode.SHORT
    val activeExtraTab = if (isShortLink) "Shorts" else extraTab
    val lockedFilterLabel = state.linkMode?.label
    val extrasCurrent = state.extrasQuery == state.query.trim()
    val featured = state.featured.takeIf { extrasCurrent }
    val shortHits = if (extrasCurrent) state.shorts else emptyList()
    val accountHits = if (extrasCurrent) state.accounts else emptyList()
    var playlistFilter by rememberSaveable(state.query) { mutableStateOf(PlaylistFilterType.ALL) }
    val playlistAllScroll = rememberSaveable(state.query, saver = LazyListState.Saver) { LazyListState() }
    val playlistMusicScroll = rememberSaveable(state.query, saver = LazyListState.Saver) { LazyListState() }
    val playlistYouTubeScroll = rememberSaveable(state.query, saver = LazyListState.Saver) { LazyListState() }
    val channelsScroll = rememberSaveable(state.query, saver = LazyListState.Saver) { LazyListState() }
    val playlistScroll = when (playlistFilter) {
        PlaylistFilterType.ALL -> playlistAllScroll
        PlaylistFilterType.MUSIC -> playlistMusicScroll
        PlaylistFilterType.VIDEO -> playlistYouTubeScroll
    }
    var searchShortMenu by remember { mutableStateOf<Track?>(null) }
    var searchPlaylistMenu by remember { mutableStateOf<SearchHit.PlaylistHit?>(null) }
    searchShortMenu?.let { track ->
        ShortsOptionsSheet(track, StoredTrack.from(track).key in favoriteKeys, onToggleFavorite,
            onDismiss = { searchShortMenu = null })
    }
    searchPlaylistMenu?.let { hit ->
        SearchPlaylistMenu(hit.playlist, onDismiss = { searchPlaylistMenu = null })
    }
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
            extraTab = activeExtraTab,
            onExtraTab = { if (state.linkMode == null) extraTab = it },
            lockedFilterLabel = lockedFilterLabel,
            showFilters = state.hasSearched,
            onHome = { focus.clearFocus(); onHome() },
            onVoice = { focus.clearFocus(); audioMode = false },
            onSing = { focus.clearFocus(); audioMode = true },
        )

        if (state.hasSearched && !state.showHomeState && !state.showSuggestionsState && activeExtraTab == null && state.linkMode == null && state.selectedFilter == SearchFilter.PLAYLISTS) {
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
            activeExtraTab != null && (state.extrasLoading || (isShortLink && state.isLoading)) -> SearchLoadingState(video = false)
            activeExtraTab == "Canais" -> {
                if (accountHits.isEmpty()) SearchNoResultsState(query = state.query)
                else SearchResultsContent(accountHits, false, state.isRefreshing, onRefresh, {},
                    onHitClick, onPlayNextClick, onTrackMoreClick = { selectedTrackForMenu = it }, listState = channelsScroll)
            }
            activeExtraTab == "Shorts" -> {
                if (shortHits.isEmpty()) SearchNoResultsState(query = state.query)
                else ShortsGridContent(shortHits.take(60), false, state.isRefreshing, onRefresh, {},
                    onHitClick, onTrackMoreClick = { searchShortMenu = it }, columns = 3, channelStyle = true)
            }
            state.isLoading -> SearchLoadingState(video = state.selectedFilter == SearchFilter.VIDEOS)
            state.errorMessage != null -> SearchErrorState(
                message = state.errorMessage,
                onRetry = onSubmit,
            )
            state.selectedFilter == SearchFilter.ALL && state.extrasLoading -> SearchLoadingState(video = false)
            state.selectedFilter == SearchFilter.ALL &&
                (featured != null || displayedHits.isNotEmpty() || shortHits.isNotEmpty() || accountHits.isNotEmpty()) -> {
                val profiles = (displayedHits.filterIsInstance<SearchHit.ArtistHit>() + accountHits)
                    .distinctBy { it.artist.source to it.artist.id }
                val artists = profiles.filter { it.artist.source != Source.YOUTUBE }
                val channels = profiles.filter { it.artist.source == Source.YOUTUBE }
                val songs = displayedHits.filterIsInstance<SearchHit.SongHit>()
                val collections = displayedHits.filter { it is SearchHit.PlaylistHit || it is SearchHit.AlbumHit }
                    .distinctBy { it.stableKey }
                val playlists = collections.filterIsInstance<SearchHit.PlaylistHit>()
                val allModel: SearchViewModel = hiltViewModel()
                val featuredCollections = androidx.compose.runtime.produceState<List<SearchHit>>(
                    emptyList(), state.query, featured?.hit?.stableKey, state.extrasLoading, state.isRefreshing,
                ) {
                    value = emptyList()
                    if (featured != null && !state.extrasLoading && !state.isRefreshing) {
                        value = allModel.findAllCollections(state.query.trim(), 30, includeAlbums = true)
                    }
                }.value
                val initialMosaic = playlists.distinctBy { it.playlist.id.removePrefix("VL") }.take(4)
                val mosaic = androidx.compose.runtime.produceState(
                    initialMosaic, state.query, initialMosaic, featured?.hit?.stableKey, state.extrasLoading,
                ) {
                    value = initialMosaic
                    if (featured == null && !state.extrasLoading && initialMosaic.size < 4) {
                        value = allModel.fillAllPlaylistMosaic(state.query.trim(), initialMosaic)
                    }
                }.value
                val firstFeatured = featured?.recent?.firstOrNull {
                    it is SearchHit.SongHit || it is SearchHit.VideoHit
                }
                val firstSongs = if (featured == null) songs.take(5) else emptyList()
                val excluded = (firstSongs + featured?.recent.orEmpty()).map { it.stableKey }.toSet()
                val tracks = displayedHits.filter {
                    (it is SearchHit.SongHit || it is SearchHit.VideoHit) && it.stableKey !in excluded
                }
                val ordered = remember(tracks, featured, state.query) {
                    if (featured != null) return@remember tracks
                    val music = tracks.filterIsInstance<SearchHit.SongHit>().iterator()
                    val videos = tracks.filterIsInstance<SearchHit.VideoHit>().iterator()
                    buildList<SearchHit> {

                        while (music.hasNext() || videos.hasNext()) {
                            if (videos.hasNext()) add(videos.next())
                            if (music.hasNext()) add(music.next())
                        }
                    }
                }
                val insertSeed = remember(state.query) { kotlin.random.Random.nextInt() }
                var shortMenu by remember(state.query, featured?.hit?.stableKey) { mutableStateOf<Track?>(null) }
                shortMenu?.let { track ->
                    ShortsOptionsSheet(track, StoredTrack.from(track).key in favoriteKeys,
                        onToggleFavorite, onDismiss = { shortMenu = null })
                }
                SearchResultsContent(
                    ordered, state.isLoadingMore, state.isRefreshing, onRefresh,
                    if (featured != null) allModel::loadMoreFeaturedTracks else onLoadMore,
                    onHitClick, onPlayNextClick, onAddToQueueClick,
                    onTrackMoreClick = { selectedTrackForMenu = it }, forceCompact = true,
                    header = {
                        if (featured != null) {
                            when (val top = firstFeatured) {
                                is SearchHit.SongHit -> SearchResultCard(top, { onHitClick(top) },
                                    { selectedTrackForMenu = top.track }, onPlayNextClick, onAddToQueueClick)
                                is SearchHit.VideoHit -> VideoResultCard(top, { onHitClick(top) },
                                    { selectedTrackForMenu = top.track })
                                else -> Unit
                            }
                            SearchFeaturedSection(featured, onHitClick, onPlayNextClick, onAddToQueueClick,
                                { selectedTrackForMenu = it }, onVisitFollow, followsVisit)
                            val mixedCollections = remember(state.query, featuredCollections, collections) {
                                (featuredCollections + collections).distinctBy {
                                    if (it is SearchHit.PlaylistHit) "playlist:${it.playlist.id.removePrefix("VL")}"
                                    else it.stableKey
                                }
                                    .shuffled(kotlin.random.Random(state.query.hashCode())).take(30)
                            }
                            SearchFeaturedCollections(mixedCollections, onHitClick, allModel)
                        } else {
                            SearchAllProfiles(artists, onHitClick, onVisitPlay, onVisitFollow, followsVisit)
                            firstSongs.forEach { hit ->
                                SearchResultCard(hit, { onHitClick(hit) }, { selectedTrackForMenu = hit.track }, onPlayNextClick, onAddToQueueClick)
                            }
                            SearchAllProfiles(channels, onHitClick, onVisitPlay, onVisitFollow, followsVisit)
                        }
                        if (shortHits.isNotEmpty()) {
                            Text("Shorts", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(shortHits.distinctBy { it.track.id }.take(30), key = { it.stableKey }) { hit ->
                                    Box(Modifier.width(128.dp)) {
                                        ShortCard(hit.track, { onHitClick(hit) }, { shortMenu = hit.track },
                                            thumbnailPlaceholderRes = com.vztechcore.vztune.R.drawable.holder_short)
                                    }
                                }
                            }
                        }
                        if (featured != null) {
                            artists.take(3).forEach { hit ->
                                SearchProfileResult(hit, onHitClick, onVisitPlay, onVisitFollow, followsVisit)
                            }
                            SearchAllProfiles(channels, onHitClick, onVisitPlay, onVisitFollow, followsVisit)
                        }
                    },
                    repeatNearEnd = featured != null,
                    retryAtEnd = featured != null && !state.isLoadingMore && !state.hasMore,
                    middleIndex = if (ordered.size < 2) ordered.size else 1 + Math.floorMod(insertSeed, minOf(ordered.size - 1, 14)),
                    middle = if (featured != null || (mosaic.size != 4 && collections.isEmpty())) null else {{
                        val mosaicIds = if (mosaic.size == 4) {
                            SearchPlaylistMosaic(mosaic, onHitClick)
                            mosaic.map { it.playlist.id.removePrefix("VL") }.toSet()
                        } else emptySet()
                        SearchFeaturedCollections(
                            collections.filterNot { it is SearchHit.PlaylistHit && it.playlist.id.removePrefix("VL") in mosaicIds },
                            onHitClick, allModel,
                        )
                    }},
                    profileRow = { SearchProfileResult(it, onHitClick, onVisitPlay, onVisitFollow, followsVisit) },
                )
            }
            state.selectedFilter == SearchFilter.ALL || state.isEmptyResult || (state.selectedFilter == SearchFilter.PLAYLISTS && displayedHits.isEmpty()) ||
                (state.selectedFilter == SearchFilter.ARTISTS && displayedHits.none {
                    it is SearchHit.ArtistHit && it.artist.source != Source.YOUTUBE
                }) -> SearchNoResultsState(query = state.query)
            else -> SearchResultsContent(
                listState = playlistScroll.takeIf { state.selectedFilter == SearchFilter.PLAYLISTS },
                playlistRow = if (state.selectedFilter == SearchFilter.PLAYLISTS && playlistFilter == PlaylistFilterType.VIDEO) {{ hit ->
                    ChannelPlaylistCard(hit.playlist, { onHitClick(hit) }, { searchPlaylistMenu = hit })
                }} else null,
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
