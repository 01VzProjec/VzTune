/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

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
import com.vztechcore.vztune.ui.components.text.VzSubscribeButton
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
import com.vztechcore.vztune.ui.components.text.VzAuth
import com.vztechcore.vztune.ui.components.text.VzLoginExplainerSheet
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
                                        if (featured != null) ShortCard(hit.track, { onHitClick(hit) }, { shortMenu = hit.track })
                                        else ShortResultCard(hit, { onHitClick(hit) }, { selectedTrackForMenu = hit.track })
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
                    middle = if (featured != null || mosaic.size != 4) null else {{
                        SearchPlaylistMosaic(mosaic, onHitClick)
                    }},
                    profileRow = { SearchProfileResult(it, onHitClick, onVisitPlay, onVisitFollow, followsVisit) },
                )
            }
            state.selectedFilter == SearchFilter.ALL || state.isEmptyResult || (state.selectedFilter == SearchFilter.PLAYLISTS && displayedHits.isEmpty()) ||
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
    typeOnly: Boolean = false,
    collectionType: String = "Playlist",
    onMore: (() -> Unit)? = null,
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
        if (onMore == null) {
            Text(
                text = hit.playlist.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = hit.playlist.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onMore) { Icon(VzIcons.MoreVert, "Opções de ${hit.playlist.title}", tint = Color.White) }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (typeOnly) collectionType else "${hit.playlist.owner} • Playlist",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchVerticalProfile(hit: SearchHit.ArtistHit, open: () -> Unit, more: (() -> Unit)?) {
    val artist = hit.artist
    val type = if (artist.source == Source.YOUTUBE) "Canal" else "Artista"
    Box(Modifier.width(152.dp)) {
        Column(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(104.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center) {
                if (artist.thumbnailUrl.isNullOrBlank()) Text(artist.name.take(1).uppercase(), color = Color.White)
                else AsyncImage(artist.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.height(8.dp))
            Text(artist.name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            listOfNotNull(type, artist.subscribers?.takeIf { it.isNotBlank() }).forEach { value ->
                Text(value, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        if (more != null) IconButton(onClick = more, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(VzIcons.MoreVert, "Opções de ${artist.name}", tint = Color.White)
        }
    }
}

@Composable
private fun SearchFeaturedCollections(hits: List<SearchHit>, open: (SearchHit) -> Unit, model: SearchViewModel) {
    if (hits.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    var menu by remember(hits) { mutableStateOf<SearchHit?>(null) }
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
        items(hits, key = { it.stableKey }) { hit ->
            hit.asAllCollection()?.let { collection ->
                SearchYouTubePlaylistCard(SearchHit.PlaylistHit(collection), { open(hit) },
                    Modifier.width(164.dp), square = true, typeOnly = true,
                    collectionType = if (hit is SearchHit.AlbumHit) "Álbum" else "Playlist",
                    onMore = { menu = hit })
            }
        }
    }
    val selected = menu
    selected?.asAllCollection()?.let { collection ->
        val albumId = (selected as? SearchHit.AlbumHit)?.album?.id
        PlaylistOptionsSheet(collection, onDismiss = { menu = null },
            onPlayNext = { model.runMosaicPlaylistAction(it, next = true, albumId = albumId) },
            onAddToQueue = { model.runMosaicPlaylistAction(it, albumId = albumId) },
            onSaveToLibrary = { model.runMosaicPlaylistAction(it, save = true, albumId = albumId) },
            onShare = { item ->
                val host = if (item.source == Source.YOUTUBE) "www.youtube.com" else "music.youtube.com"
                val id = item.id.removePrefix("YT:").removePrefix("VL")
                val builder = android.net.Uri.Builder().scheme("https").authority(host)
                val url = if (albumId != null && !id.startsWith("PL") && !id.startsWith("OL")) {
                    builder.appendPath("browse").appendPath(id).build()
                } else builder.path("playlist").appendQueryParameter("list", id).build()
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "${item.title}\n$url")
                }
                context.startActivity(android.content.Intent.createChooser(send, "Compartilhar"))
            })
    }
}

private fun SearchHit.asAllCollection(): Playlist? = when (this) {
    is SearchHit.PlaylistHit -> playlist
    is SearchHit.AlbumHit -> Playlist(id = album.id, title = album.title, owner = album.artist,
        thumbnailUrl = album.thumbnailUrl, source = album.source)
    else -> null
}

@Composable
private fun SearchPlaylistMosaic(hits: List<SearchHit.PlaylistHit>, onHitClick: (SearchHit) -> Unit) {
    val model: SearchViewModel = hiltViewModel()
    val context = androidx.compose.ui.platform.LocalContext.current
    var menu by remember(hits) { mutableStateOf<com.vztechcore.vztune.core.domain.music.Playlist?>(null) }
    if (hits.isEmpty()) return
    val visibleHits = hits.map { hit ->
        androidx.compose.runtime.key(hit.stableKey) {
            val resolved by androidx.compose.runtime.produceState(hit, hit) {
                value = model.completeMosaicPlaylist(hit)
            }
            resolved
        }
    }
    val colors = mutableListOf<Color>()
    for (hit in visibleHits) {
        val cover = hit.playlist.thumbnailUrl ?: hit.playlist.mosaicThumbnails.firstOrNull()
        colors += lerp(rememberDominantColor(cover), Color.Black, 0.55f)
    }
    if (colors.size == 1) colors += lerp(colors.first(), Color.Black, 0.25f)
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp))
        .background(Brush.linearGradient(colors)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Playlists", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Image(painterResource(com.vztechcore.vztune.R.drawable.app_icon), null,
                Modifier.size(30.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        }
        visibleHits.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { hit ->
                    val playlist = hit.playlist
                    Column(Modifier.weight(1f)) {
                        AsyncImage(playlist.thumbnailUrl ?: playlist.mosaicThumbnails.firstOrNull(), null,
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.22f)).clickable { onHitClick(hit) },
                            contentScale = ContentScale.Fit)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { onHitClick(hit) }) {
                                Text(playlist.title, color = Color.White, style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("Playlist", color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { menu = playlist }) {
                                Icon(VzIcons.MoreVert, "Opções de ${playlist.title}", tint = Color.White)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    menu?.let { playlist ->
        PlaylistOptionsSheet(playlist = playlist, onDismiss = { menu = null },
            onPlayNext = { model.runMosaicPlaylistAction(it, next = true) },
            onAddToQueue = { model.runMosaicPlaylistAction(it) },
            onSaveToLibrary = { model.runMosaicPlaylistAction(it, save = true) },
            onShare = { item ->
                val host = if (item.source == Source.YOUTUBE) "www.youtube.com" else "music.youtube.com"
                val id = item.id.removePrefix("YT:").removePrefix("VL")
                val url = android.net.Uri.Builder().scheme("https").authority(host).path("playlist")
                    .appendQueryParameter("list", id).build()
                val action = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "${item.title}\n$url")
                }
                context.startActivity(android.content.Intent.createChooser(action, "Compartilhar playlist"))
            })
    }
}

@Composable
private fun SearchAllProfiles(
    profiles: List<SearchHit.ArtistHit>, onHitClick: (SearchHit) -> Unit,
    onPlay: (SearchProfileVisit, Boolean) -> Unit, onFollow: (SearchProfileVisit) -> Unit,
    follows: (SearchProfileVisit) -> kotlinx.coroutines.flow.Flow<Boolean>,
) {
    if (profiles.isEmpty()) return
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
        items(profiles, key = { it.stableKey }) { hit ->
            val artist = hit.artist
            val isChannel = artist.source == Source.YOUTUBE
            val visit = SearchProfileVisit(artist.id, artist.name, artist.thumbnailUrl, isChannel, artist.subscribers)
            val open = { onHitClick(hit) }
            if (isChannel) SearchVerticalProfile(hit, open, null)
            else SearchVisitRow(visit, open, { onPlay(visit, it) }, { onFollow(visit) }, follows) { more ->
                SearchVerticalProfile(hit, open, more)
            }
        }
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
    var login by remember(profile.key) { mutableStateOf(false) }
    val render: @Composable (SearchHit) -> Unit = { hit ->
        when (hit) {
            is SearchHit.VideoHit -> VideoResultCard(hit, { onHitClick(hit) }, { onMore(hit.track) })
            is SearchHit.SongHit -> SearchResultCard(hit, { onHitClick(hit) }, { onMore(hit.track) }, onNext, onQueue)
            else -> Unit
        }
    }
    val accent = rememberDominantColor(profile.avatar)
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp))
        .background(lerp(accent, Color.Black, 0.65f)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(profile.avatar, null, Modifier.size(56.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) {
                Text(profile.name, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                featured.handle?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.bodySmall) }
                profile.subscribers?.let { Text(it, color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.bodySmall) }
                featured.total?.let { Text(it, color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.bodySmall) }
            }
            Image(
                painter = painterResource(com.vztechcore.vztune.R.drawable.app_icon),
                contentDescription = null,
                modifier = Modifier.align(Alignment.Top).size(30.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (profile.channel) {
                VzSubscribeButton(
                    vzSubscribed = following,
                    ytSubscribed = VzAuth.isSubscribed(profile.id),
                    hasAccount = VzAuth.isLoggedIn,
                    onVzToggle = { onFollow(profile) },
                    onYtClick = { VzAuth.openSubscribe(profile.id) },
                    onNeedLogin = { login = true },
                )
            } else {
                val artistState = remember(profile.key, featured.subscriptionChannelId) {
                    ArtistUiState(artistId = profile.id, name = profile.name, subscriptionChannelId = featured.subscriptionChannelId)
                }
                val remote = rememberArtistSubscription(artistState)
                ArtistSubscribeButton(
                    vzSubscribed = following, ytSubscribed = remote.subscribed, hasAccount = remote.hasAccount,
                    checking = remote.checking, onRecheck = remote.retry, onVzToggle = { onFollow(profile) },
                    onYtClick = { remote.channelId?.let(VzAuth::openSubscribe) }, onNeedLogin = { login = true },
                    allowYouTube = remote.channelId != null,
                )
            }
            OutlinedButton(onClick = { onHitClick(featured.hit) }) {
                Text(if (profile.channel) "Ver canal" else "Ver artista", color = Color.White)
            }
        }
        if (featured.recent.isNotEmpty()) {
            Text(if (profile.channel) "Vídeos mais recentes" else "Músicas do artista",
                color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
            val pages = featured.recent.chunked(if (profile.channel) 1 else 3)
            val pager = rememberPagerState { pages.size }
            val previewNext = profile.channel && pages.size > 1
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth(),
                pageSpacing = if (previewNext) 8.dp else 0.dp,
                pageSize = if (previewNext) object : PageSize {
                    override fun androidx.compose.ui.unit.Density.calculateMainAxisPageSize(
                        availableSpace: Int, pageSpacing: Int,
                    ): Int = (availableSpace - 36.dp.roundToPx()).coerceAtLeast(1)
                } else PageSize.Fill,
            ) { page ->
                Column(Modifier.fillMaxWidth()) { pages[page].forEach { render(it) } }
            }
        }
    }
    if (login) VzLoginExplainerSheet(onDismiss = { login = false })
}
