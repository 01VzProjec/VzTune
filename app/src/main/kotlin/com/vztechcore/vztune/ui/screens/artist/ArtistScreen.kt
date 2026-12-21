/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Renders artist shelves, the popular-tracks pager, and the saved-tracks destination.
package com.vztechcore.vztune.ui.screens.artist

import com.vztechcore.vztune.ui.components.headers.ArtistHeader
import com.vztechcore.vztune.ui.components.headers.ChannelAboutSection

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.core.domain.music.Album
import com.vztechcore.vztune.core.domain.music.Artist
import com.vztechcore.vztune.core.domain.music.ArtistListKind
import com.vztechcore.vztune.core.domain.music.BrowseRef
import com.vztechcore.vztune.core.domain.music.Playlist
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.components.AppCredits
import com.vztechcore.vztune.ui.components.cards.CoverCard
import com.vztechcore.vztune.ui.components.cards.TrackListRow
import com.vztechcore.vztune.ui.components.cards.ChannelPlaylistCard
import com.vztechcore.vztune.ui.components.cards.ChannelVideoCard
import com.vztechcore.vztune.ui.components.cards.VzVideoCard
import com.vztechcore.vztune.ui.components.cards.PlaylistOptionsSheet
import com.vztechcore.vztune.ui.components.cards.ShortsGridRows
import com.vztechcore.vztune.ui.components.cards.ShortsOptionsSheet
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.ui.components.feedback.VzLoading
import com.vztechcore.vztune.ui.components.player.MediaThumbnail
import com.vztechcore.vztune.ui.components.player.ThumbnailShape
import com.vztechcore.vztune.R
import com.vztechcore.vztune.ui.components.layout.SectionHeader
import com.vztechcore.vztune.ui.components.search.SearchBar
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.player.playbackOf
import com.vztechcore.vztune.ui.screens.medialist.CollapsedHeaderHost
import com.vztechcore.vztune.ui.components.medialist.MediaListCollapsedHeader
import com.vztechcore.vztune.ui.components.medialist.MediaListVideoCard
import com.vztechcore.vztune.ui.screens.medialist.rememberHeaderCollapsed
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import com.vztechcore.vztune.ui.icons.VzIcons
import kotlinx.coroutines.launch
import com.vztechcore.vztune.ui.icons.actions.ChevronRight
import com.vztechcore.vztune.ui.icons.actions.ExpandMore
import com.vztechcore.vztune.ui.icons.player.Play
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import com.vztechcore.vztune.ui.screens.medialist.MediaListCircleButton
import androidx.compose.foundation.layout.statusBarsPadding
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.components.sheets.FoundProfilesSheet
import com.vztechcore.vztune.ui.components.sheets.ProfileOptionsSheet
import androidx.compose.ui.draw.blur
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.components.text.LinkifiedText
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.auth.VzAuthGateSheet
import com.vztechcore.vztune.ui.components.auth.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.components.subscribe.VzSubscribeButton
import com.vztechcore.vztune.ui.components.feedback.VzLoadMoreContent

internal val RowPadding = PaddingValues(horizontal = 16.dp)
private val CoverWidth = 160.dp
private val VideoWidth = 280.dp
private val RelatedArtistSize = 124.dp
internal val SectionGap = 24.dp

/**
 * Artist profile. Sections (hidden when empty), in order:
 * popular songs, albums, singles, videos, featured, related artists, description, credits.
 * The whole screen sits on a backdrop tinted with the photo color; once the hero scrolls away,
 * a sticky bar (close + photo + name) fades in.
 */
@Composable
fun ArtistScreen(
    state: ArtistUiState,
    onBackClick: () -> Unit,
    onRandomClick: () -> Unit,
    onPlayAllClick: () -> Unit = onRandomClick,
    onFollowClick: () -> Unit,
    onSongClick: (Track) -> Unit,
    onVideoClick: (Track) -> Unit,
    onTrackInfoClick: (Track) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onArtistClick: (Artist) -> Unit,
    onSeeAllClick: (ArtistListKind, BrowseRef) -> Unit,
    favoriteKeys: Set<String> = emptySet(),
    onShortClick: (Track) -> Unit = onVideoClick,
    onToggleFavorite: (Track) -> Unit = {},
    onPlaylistPlayNext: (Playlist) -> Unit = {},
    onPlaylistAddToQueue: (Playlist) -> Unit = {},
    onSavePlaylistToLibrary: (Playlist) -> Unit = {},
    onLoadMoreChannelVideos: () -> Unit = {},
    onLoadMoreChannelPlaylists: () -> Unit = {},
    onLoadMoreChannelShorts: () -> Unit = {},
    onToggleYouTubeSubscribe: () -> Unit = {},
    onProfileClick: (Artist) -> Unit = {},
    onChannelTabSelected: (Int) -> Unit = {},
    onChannelScrollSaved: (Int, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    // Keep the subscription check at the destination level, outside its lazy header.
    val artistSubscription = if (state.isYouTubeChannel) null else rememberArtistSubscription(state)
    var libraryOpen by rememberSaveable(state.artistId) { mutableStateOf(false) }
    if (!state.isYouTubeChannel && libraryOpen) {
        ArtistLibraryUsageScreen(state.name, state.libraryUsage) { libraryOpen = false }
        return
    }
    val isCollapsed by rememberHeaderCollapsed(listState)
    // FIX ABA+SCROLL: aba vem do ViewModel (nao reseta ao voltar). Scroll por aba: salva ao rolar, restaura ao trocar.
    val selectedChannelTab = state.selectedChannelTab
    LaunchedEffect(selectedChannelTab) {
        val savedIndex = state.channelScrollIndexByTab[selectedChannelTab] ?: 0
        val savedOffset = state.channelScrollOffsetByTab[selectedChannelTab] ?: 0
        if (savedIndex != 0 || savedOffset != 0) {
            runCatching { listState.scrollToItem(savedIndex, savedOffset) }
        } else {
            runCatching { listState.scrollToItem(0) }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, off) -> onChannelScrollSaved(selectedChannelTab, idx, off) }
    }
    val nowPlaying = LocalNowPlaying.current
    var showLoginGate by remember { mutableStateOf(false) }
    var showLoginExplainer by remember { mutableStateOf(false) }
    var loginGateTitle by remember { mutableStateOf("Nao da pra interagir sem conta") }
    var channelVideosSort by remember { mutableStateOf(0) } // 0 = Recentes, 1 = Em alta (mais vistos)
    var channelSort by remember { mutableStateOf(0) } // 0 = Mais recentes, 1 = Em alta, 2 = Mais antigos
    var channelDescExpanded by remember { mutableStateOf(false) }
var shortMenu by remember { mutableStateOf<Track?>(null) }
var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var playlistMenu by remember { mutableStateOf<Playlist?>(null) }
    // Menu de 3 pontinhos (Canais/Contas encontradas + Compartilhar) e a lista de perfis com o mesmo nome.
    var profileMenuOpen by remember { mutableStateOf(false) }
    var foundProfilesOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // FIX20 - Inicio: quantos mostrar em cada secao (4+4 infinito). Comeca em 4.
    var homeVideosVisible by remember { mutableStateOf(4) }
    var homeTopVideosVisible by remember { mutableStateOf(4) }
    var homePlaylistsVisible by remember { mutableStateOf(4) }
    // Busca dentro do canal (lupa do topo): filtra os videos/playlists ja carregados pelo titulo. Vazio = tudo.
    var channelSearchOpen by remember { mutableStateOf(false) }
    var channelSearchQuery by remember { mutableStateOf("") }
    val displayState = if (channelSearchQuery.isBlank()) state else state.copy(
        videos = state.videos.filter { it.title.contains(channelSearchQuery, ignoreCase = true) },
        shorts = state.shorts.filter { it.title.contains(channelSearchQuery, ignoreCase = true) },
        channelPlaylists = state.channelPlaylists.filter { it.title.contains(channelSearchQuery, ignoreCase = true) },
    )

    // Abas do canal: Inicio e Sobre sempre; Videos / Playlists (Albuns) / Shorts so aparecem quando tem conteudo.
    val hasChannelVideos = state.videos.isNotEmpty()
    val hasChannelShorts = state.shorts.isNotEmpty()
    val hasChannelPlaylists = state.channelPlaylists.isNotEmpty()
    val channelPlaylistsLabel = state.playlistsLabel ?: "Playlists"

    // Fundo sempre preto AMOLED - camaleao desativado por enquanto

    fun seeAll(kind: ArtistListKind, ref: BrowseRef?): (() -> Unit)? =
        ref?.let { { onSeeAllClick(kind, it) } }

    val context = LocalContext.current
    // Compartilhar artista: abre a barra de compartilhar do Android com link do YouTube Music
    val onShareClick: () -> Unit = {
        val url = if (state.isYouTubeChannel) "https://www.youtube.com/channel/${state.artistId}" else "https://music.youtube.com/browse/${state.artistId}"
        val kindLabel = if (state.isYouTubeChannel) "esse canal" else "esse artista"
        val shareText = "Confere $kindLabel no VzTune 🎧\n${state.name}\n$url"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, state.name)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(sendIntent, if (state.isYouTubeChannel) "Compartilhar canal" else "Compartilhar artista"))
    }

    playlistMenu?.let { pl ->
        PlaylistOptionsSheet(playlist = pl, onDismiss = { playlistMenu = null }, onPlayNext = { onPlaylistPlayNext(it); playlistMenu = null }, onAddToQueue = { onPlaylistAddToQueue(it); playlistMenu = null }, onSaveToLibrary = { onSavePlaylistToLibrary(it); playlistMenu = null }, onShare = { p -> val url = "https://www.youtube.com/playlist?list=" + p.id; val si = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, p.title + "\n" + url) }; context.startActivity(Intent.createChooser(si, "Compartilhar playlist")); playlistMenu = null })
    }
    // Menu de 3 pontinhos: "Canais/Contas encontradas" + Compartilhar. O primeiro abre a lista de perfis com o mesmo nome.
shortMenu?.let { sh ->
    val shKey = StoredTrack.from(sh).key
    if (showLoginGate) { VzAuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }
    if (showLoginExplainer) { VzLoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }

    ShortsOptionsSheet(
        track = sh,
        isFavorite = shKey in favoriteKeys,
        onToggleFavorite = onToggleFavorite,
        onDismiss = { shortMenu = null },
    )
}
    if (profileMenuOpen) {
        ProfileOptionsSheet(
            isYouTubeChannel = state.isYouTubeChannel,
            foundCount = state.foundProfiles.size,
            isLoadingFound = state.isLoadingFoundProfiles,
            onFoundProfilesClick = { profileMenuOpen = false; foundProfilesOpen = true },
            onShareClick = onShareClick,
            onDismiss = { profileMenuOpen = false },
        )
    }
    if (foundProfilesOpen) {
        FoundProfilesSheet(
            isYouTubeChannel = state.isYouTubeChannel,
            profiles = state.foundProfiles,
            relatedArtists = state.relatedArtists,
            isLoading = state.isLoadingFoundProfiles,
            onProfileClick = { profile -> foundProfilesOpen = false; onProfileClick(profile) },
            onRelatedClick = { profile -> foundProfilesOpen = false; onProfileClick(profile) },
            onDismiss = { foundProfilesOpen = false },
        )
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
LazyColumn(
state = listState,
contentPadding = PaddingValues(bottom = 140.dp),
modifier = Modifier.fillMaxSize().blur(if (viewerImageUrl != null) 28.dp else 0.dp),
) {
            item(key = "header") {
                if (state.isYouTubeChannel) {
                    ChannelHeader(
                        state = state,
                        selectedTab = selectedChannelTab,
                        onTabSelected = { onChannelTabSelected(it) },
                        descExpanded = channelDescExpanded,
                        onDescClick = { channelDescExpanded = !channelDescExpanded },
                        onBackClick = onBackClick,
                        onFollowClick = onFollowClick,
                        onToggleYouTubeSubscribe = onToggleYouTubeSubscribe,
                        onMoreClick = { profileMenuOpen = true },
onLoadMoreChannelClick = { onLoadMoreChannelVideos(); onLoadMoreChannelPlaylists() },
onAvatarClick = { viewerImageUrl = state.thumbnailUrl },
onBannerClick = { viewerImageUrl = state.bannerUrl },
                        searchOpen = channelSearchOpen,
                        searchQuery = channelSearchQuery,
                        onSearchQueryChange = { channelSearchQuery = it },
                        onSearchToggle = { channelSearchOpen = !channelSearchOpen; if (!channelSearchOpen) channelSearchQuery = "" },
                    )
                } else {
                    ArtistHeader(
                        state = state,
                        accent = Color.Black,
                        onBackClick = onBackClick,
                        onRandomClick = onRandomClick,
                        onFollowClick = onFollowClick,
                        onMoreClick = { profileMenuOpen = true },
                        subscription = artistSubscription,
                    )
                }
            }

            when {
                state.isLoading -> item(key = "loading") {
                    Box(
                        Modifier.fillMaxWidth().height(280.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        VzLoading(Modifier.size(160.dp))
                    }
                }

                state.errorMessage != null -> item(key = "error") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.errorMessage,
                            color = Color.White.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    // Quem decide e a rota: isYouTubeChannel = CANAL (abas Inicio | Videos | Playlists | Shorts), senao ARTISTA (so Home, sem abas).
                    val isChannel = state.isYouTubeChannel

                    if (isChannel) {
                        // ---------- CANAL FIX22: Inicio | Videos | Playlists, sem Shorts ----------
                        val sortedVideos = when (channelSort) {
                            1 -> displayState.videos.sortedByDescending { it.viewCount ?: 0 }
                            2 -> displayState.videos.reversed()
                            else -> displayState.videos
                        }
                        val topVideos = displayState.videos.sortedByDescending { it.viewCount ?: 0 }
                        val heroVideo = topVideos.firstOrNull()
                        val forYouVideos = displayState.videos.take(50)
                        when (selectedChannelTab) {
                            0 -> {
                                // --- INICIO: Hero mais famoso ---
                                if (heroVideo != null) {
                                    item(key = "home_hero") {
                                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                            val pv = nowPlaying.playbackOf(heroVideo)
                                            VzVideoCard(track = heroVideo, isPlaying = pv.isPlaying, isPaused = pv.isPaused, onClick = { onVideoClick(heroVideo) }, onMoreClick = { onTrackInfoClick(heroVideo) }, horizontalPadding = 0.dp)
                                        }
                                    }
                                } else if (!state.isLoading && !hasChannelVideos && !hasChannelShorts && !hasChannelPlaylists) {
                                    item(key = "home_hero_empty") { Text(text = "Este canal ainda não tem conteúdo", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)) }
                                }
                                if (forYouVideos.isNotEmpty()) {
                                    item(key = "home_foryou_title") {
                                        Text(text = "Para você", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                                    }
                                    item(key = "home_foryou_row") {
                                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            items(forYouVideos, key = { "fy_" + it.id }) { video ->
Box(Modifier.width(300.dp)) {
val pv = nowPlaying.playbackOf(video)
VzVideoCard(track = video, isPlaying = pv.isPlaying, isPaused = pv.isPaused, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, horizontalPadding = 0.dp, showChannelRow = false)
}
                                            }
                                        }
                                    }
                                }
                                if (hasChannelVideos) {
                                item(key = "home_videos_header") {
                                    SectionHeaderArrow(title = "Vídeos", onArrowClick = { onChannelTabSelected(1); channelSort = 0 })
                                }
                                if (displayState.videos.isNotEmpty()) {
                                    itemsIndexed(displayState.videos.take(homeVideosVisible), key = { _, v -> "hv_" + v.id }) { _, video -> ChannelVideoCard(track = video, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, channelAvatarUrl = state.thumbnailUrl) }
                                }
                                if (homeVideosVisible < displayState.videos.size || state.channelVideosHasMore) {
                                    item(key = "home_videos_expand") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)).clickable { if (homeVideosVisible < displayState.videos.size) homeVideosVisible += 4 else onLoadMoreChannelVideos() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Icon(imageVector = VzIcons.ExpandMore, contentDescription = "Mostrar mais vídeos", tint = Color.White, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }
                                item(key = "home_top_header") {
                                    SectionHeaderArrow(title = "Vídeos mais acessados", onArrowClick = { onChannelTabSelected(1); channelSort = 1 })
                                }
                                if (topVideos.isNotEmpty()) {
                                    itemsIndexed(topVideos.take(homeTopVideosVisible), key = { _, v -> "ht_" + v.id }) { _, video -> ChannelVideoCard(track = video, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, channelAvatarUrl = state.thumbnailUrl) }
                                }
                                if (homeTopVideosVisible < topVideos.size || state.channelVideosHasMore) {
                                    item(key = "home_top_expand") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)).clickable { if (homeTopVideosVisible < topVideos.size) homeTopVideosVisible += 4 else onLoadMoreChannelVideos() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Icon(imageVector = VzIcons.ExpandMore, contentDescription = "Mostrar mais", tint = Color.White, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }
                                }
                                if (hasChannelPlaylists) {
                                item(key = "home_playlists_header") {
                                    SectionHeaderArrow(title = channelPlaylistsLabel, onArrowClick = { onChannelTabSelected(2) })
                                }
                                if (displayState.channelPlaylists.isNotEmpty()) {
                                    itemsIndexed(displayState.channelPlaylists.take(homePlaylistsVisible), key = { _, pl -> "hp_" + pl.id }) { _, playlist -> ChannelPlaylistCard(playlist = playlist, onClick = { onPlaylistClick(playlist) }, onMoreClick = { playlistMenu = playlist }) }
                                } else {
                                    item(key = "home_playlists_empty") { Text(text = "Nenhuma playlist ainda", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) }
                                }
                                if (homePlaylistsVisible < displayState.channelPlaylists.size || displayState.channelPlaylistsHasMore) {
                                    item(key = "home_playlists_expand") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)).clickable { if (homePlaylistsVisible < displayState.channelPlaylists.size) homePlaylistsVisible += 4 else onLoadMoreChannelPlaylists() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Icon(imageVector = VzIcons.ExpandMore, contentDescription = "Mostrar mais playlists", tint = Color.White, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }
                                }
                            }
                            1 -> {
                                // --- VIDEOS ---
                                item(key = "channel_chips") {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (channelSort == 0) Color.White else Color.White.copy(alpha = 0.12f)).clickable { channelSort = 0 }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(text = "Mais recentes", style = MaterialTheme.typography.labelLarge, color = if (channelSort == 0) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (channelSort == 1) Color.White else Color.White.copy(alpha = 0.12f)).clickable { channelSort = 1 }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(text = "Em alta", style = MaterialTheme.typography.labelLarge, color = if (channelSort == 1) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (channelSort == 2) Color.White else Color.White.copy(alpha = 0.12f)).clickable { channelSort = 2 }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(text = "Mais antigos", style = MaterialTheme.typography.labelLarge, color = if (channelSort == 2) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                if (sortedVideos.isNotEmpty()) {
                                    itemsIndexed(sortedVideos, key = { _, v -> "cv_" + v.id }) { _, video -> ChannelVideoCard(track = video, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, channelAvatarUrl = state.thumbnailUrl) }
                                } else {
                                    item(key = "channel_videos_empty") { Text(text = "Nenhum vídeo ainda", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)) }
                                }
                                if (state.channelVideosHasMore) {
                                    item(key = "channel_load_more") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).clickable { onLoadMoreChannelVideos() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                            VzLoadMoreContent(isLoading = state.isLoadingMoreChannelVideos)
                                        }
                                    }
                                }
                            }
                            2 -> {
                                // --- PLAYLISTS ---
                                if (displayState.channelPlaylists.isNotEmpty()) {
                                    itemsIndexed(displayState.channelPlaylists, key = { _, pl -> "cp_" + pl.id }) { _, playlist -> ChannelPlaylistCard(playlist = playlist, onClick = { onPlaylistClick(playlist) }, onMoreClick = { playlistMenu = playlist }) }
                                } else {
                                    item(key = "channel_playlists_empty") { Text(text = "Nenhuma playlist ainda", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)) }
                                }
                                if (displayState.channelPlaylistsHasMore) {
                                    item(key = "channel_playlists_load_more") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).clickable { onLoadMoreChannelPlaylists() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                            VzLoadMoreContent(isLoading = state.isLoadingMoreChannelPlaylists)
                                        }
                                    }
                                }
                            }
                            3 -> {
                                // --- SHORTS DO CANAL ---
                                if (displayState.shorts.isNotEmpty()) {
                                    item(key = "channel_shorts_grid") {
ShortsGridRows(
tracks = displayState.shorts,
onClick = { onShortClick(it) },
onMoreClick = { shortMenu = it },
)
                                    }
                                                                if (state.channelShortsHasMore) {
                                    item(key = "channel_shorts_load_more") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).clickable { onLoadMoreChannelShorts() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                            VzLoadMoreContent(isLoading = state.isLoadingMoreChannelShorts)
                                        }
                                    }
                                }
} else {
                                    item(key = "channel_shorts_empty") {
                                        Text(
                                            text = "Nenhum Short encontrado",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                                        )
                                    }
                                }
                            }
                            4 -> {
                                // --- SOBRE ---
                                item(key = "channel_about") { ChannelAboutSection(state = state) }
                            }
                        }
                        item(key = "channel_space") { Spacer(Modifier.height(SectionGap)) }
                    } else {

                        
                        
                        // ---------- ARTISTA: so Home, sem abas ----------
                        // 1) Musicas populares: slide de 4 por pagina + Tocar tudo + >
                        if (state.topSongs.isNotEmpty()) {
                            item(key = "songs_header") {
                                SectionHeaderArrow(title = "Músicas populares", onPlayAllClick = onPlayAllClick, onArrowClick = seeAll(ArtistListKind.SONGS, state.songsMore))
                            }
                            item(key = "songs_slide") {
                                SongsSlide(tracks = state.topSongs, onSongClick = onSongClick, onTrackInfoClick = onTrackInfoClick)
                            }
                            item(key = "songs_space") { Spacer(Modifier.height(SectionGap)) }
                        }
                        // Album and single shelves must never substitute for one another.
                        rowSection("artist_albums", "Álbuns", state.albums.distinctBy { it.id },
                            seeAll(ArtistListKind.ALBUMS, state.albumsMore), { it.id }) { album ->
                            CoverCard(title = album.title, subtitle = "Álbum", imageUrl = album.thumbnailUrl,
                                onClick = { onAlbumClick(album) }, modifier = Modifier.width(CoverWidth))
                        }
                        rowSection("artist_singles", "Singles e EPs", state.singles.distinctBy { it.id },
                            seeAll(ArtistListKind.SINGLES, state.singlesMore), { it.id }) { single ->
                            CoverCard(title = single.title, subtitle = "Single / EP", imageUrl = single.thumbnailUrl,
                                onClick = { onAlbumClick(single) }, modifier = Modifier.width(CoverWidth))
                        }
                        // 4) Videos: fileira 16:9 + > (so videos do artista, do InnerTube)
                        if (displayState.videos.isNotEmpty()) {
                            item(key = "videos_header") {
                                SectionHeaderArrow(title = "Vídeos", onArrowClick = seeAll(ArtistListKind.VIDEOS, displayState.videosMore))
                            }
                            item(key = "videos_row") {
                                LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(displayState.videos, key = { it.id }) { video ->
                                        val playback = nowPlaying.playbackOf(video)
                                        MediaListVideoCard(track = video, isPlaying = playback.isPlaying, isPaused = playback.isPaused, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, modifier = Modifier.width(VideoWidth), horizontalPadding = 0.dp)
                                    }
                                }
                            }
                            item(key = "videos_space") { Spacer(Modifier.height(SectionGap)) }
                        }
                                                // 6) Artistas relacionados: foto, nome, ouvintes mensais
                        // Public artist shelves are separate from the listener's private library.
                        val artistPlaylists = (state.channelPlaylists + state.featured).distinctBy { it.id.removePrefix("VL") }
                        rowSection("artist_playlists", "Playlists", artistPlaylists,
                            seeAll(ArtistListKind.FEATURED, state.featuredMore), { it.id }) { playlist ->
                            CoverCard(title = playlist.title, subtitle = playlist.owner, imageUrl = playlist.thumbnailUrl,
                                onClick = { onPlaylistClick(playlist) }, modifier = Modifier.width(CoverWidth))
                        }
                        rowSection("artist_live", "Apresentações ao vivo", state.livePerformances, null, { it.id }) { video ->
                            val playback = nowPlaying.playbackOf(video)
                            MediaListVideoCard(track = video, isPlaying = playback.isPlaying, isPaused = playback.isPaused,
                                onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) },
                                modifier = Modifier.width(VideoWidth), horizontalPadding = 0.dp)
                        }
                        if (state.libraryUsage.isNotEmpty()) {
                            item(key = "artist_library_header") {
                                SectionHeaderArrow(title = "Usando em sua biblioteca", onArrowClick = { libraryOpen = true })
                            }
                            item(key = "artist_library_pager") {
                                ArtistTracksPager(
                                    tracks = state.libraryUsage.map { it.track },
                                    onSongClick = onSongClick,
                                    onTrackInfoClick = onTrackInfoClick,
                                    compactCounter = true,
                                )
                            }
                            item(key = "artist_library_space") { Spacer(Modifier.height(SectionGap)) }
                        }
                        if (state.relatedArtists.isNotEmpty()) {
                            item(key = "related_header") {
                                SectionHeaderArrow(title = "Você também pode gostar…")
                            }
                            item(key = "related_row") {
                                LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(state.relatedArtists, key = { it.id }) { artist ->
                                        RelatedArtistCard(artist = artist, onClick = { onArtistClick(artist) })
                                    }
                                }
                            }
                            item(key = "related_space") { Spacer(Modifier.height(SectionGap)) }
                        }
                        item(key = "description") { ArtistDescription(description = state.description) }
                    }
                }
            }

            item(key = "credits") { AppCredits() }
        }

if (viewerImageUrl != null) {
    ImageViewerOverlay(url = viewerImageUrl, onDismiss = { viewerImageUrl = null })
}
CollapsedHeaderHost(visible = isCollapsed && viewerImageUrl == null) {
            MediaListCollapsedHeader(
                title = state.name,
                thumbnailUrl = state.thumbnailUrl,
                onBackClick = onBackClick,
                dominantColor = Color.Black,
                onSearchClick = if (state.isYouTubeChannel) ({ channelSearchOpen = !channelSearchOpen; if (!channelSearchOpen) channelSearchQuery = ""; scope.launch { listState.animateScrollToItem(0) } }) else null,
                onMoreClick = { profileMenuOpen = true },
                circularThumbnail = true,
            )
        }
    }
}

/** A titled horizontal row ("Álbuns", "Vídeos"...). Nothing is emitted when [items] is empty. */
private fun <T> LazyListScope.rowSection(
    key: String,
    title: String,
    items: List<T>,
    onMoreClick: (() -> Unit)?,
    itemKey: (T) -> Any,
    spacing: Dp = 12.dp,
    itemContent: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return

    item(key = "${key}_header") { SectionHeader(title = title, onActionClick = onMoreClick) }
    item(key = "${key}_row") {
        LazyRow(
            contentPadding = RowPadding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items(items, key = itemKey) { itemContent(it) }
        }
    }
    item(key = "${key}_space") { Spacer(Modifier.height(SectionGap)) }
}

/** "About" card: soft translucent surface, expands in place when the text is long. */
