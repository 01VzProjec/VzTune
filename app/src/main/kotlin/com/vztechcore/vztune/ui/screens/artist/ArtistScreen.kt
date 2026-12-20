/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Renders artist shelves, the popular-tracks pager, and the saved-tracks destination.
package com.vztechcore.vztune.ui.screens.artist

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
import com.vztechcore.vztune.ui.components.layout.VzSearchInputBar
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.player.playbackOf
import com.vztechcore.vztune.ui.screens.medialist.CollapsedHeaderHost
import com.vztechcore.vztune.ui.screens.medialist.MediaListCollapsedHeader
import com.vztechcore.vztune.ui.screens.medialist.MediaListVideoCard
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
import com.vztechcore.vztune.ui.components.text.VzAuth
import com.vztechcore.vztune.ui.components.text.VzAuthGateSheet
import com.vztechcore.vztune.ui.components.text.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.components.text.VzSubscribeButton
import com.vztechcore.vztune.ui.components.text.VzLoadMoreContent

private val RowPadding = PaddingValues(horizontal = 16.dp)
private val CoverWidth = 160.dp
private val VideoWidth = 280.dp
private val RelatedArtistSize = 124.dp
private val SectionGap = 24.dp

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
@Composable
private fun ArtistDescription(description: String?) {
    var expanded by remember { mutableStateOf(false) }
    val text = description?.takeIf { it.isNotBlank() }
    val canExpand = text != null && text.length > 220

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .animateContentSize()
            .clickable(enabled = canExpand) { expanded = !expanded }
            .padding(16.dp)
    ) {
        Text(
            text = "Sobre",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = text ?: "Sem descrição",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = if (text != null) 0.75f else 0.5f),
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
        )
        if (canExpand) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (expanded) "Ver menos" else "Ver mais",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}


/** Header de secao com balao "Tocar tudo" (so em Musicas) + icone > pra ver tudo. Substitui o "Mais". */
@Composable
private fun SectionHeaderArrow(
    title: String,
    onPlayAllClick: (() -> Unit)? = null,
    onArrowClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (onPlayAllClick != null) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { onPlayAllClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(VzIcons.Play, contentDescription = "Tocar tudo", tint = Color.Black, modifier = Modifier.size(16.dp))
                    Text(text = "Tocar tudo", style = MaterialTheme.typography.labelLarge, color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        if (onArrowClick != null) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable { onArrowClick() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(VzIcons.ChevronRight, contentDescription = "Ver tudo", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Cabecalho do canal igual a foto do YouTube, mas no tema VzTune (preto AMOLED).
 * Banner 16:9 arredondado, avatar redondo, nome + selo, @handle, inscritos • videos,
 * descricao com ...mais, botao Seguir (mesmo sistema do artista),
 * abas Videos | Shorts | Playlists.
 */
@Composable
private fun ChannelHeader(
    state: ArtistUiState,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    descExpanded: Boolean,
    onDescClick: () -> Unit,
    onBackClick: () -> Unit,
    onFollowClick: () -> Unit,
    onMoreClick: () -> Unit,
onLoadMoreChannelClick: () -> Unit = {},
onAvatarClick: () -> Unit = {},
onBannerClick: () -> Unit = {},
searchOpen: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onSearchToggle: () -> Unit = {},

    onToggleYouTubeSubscribe: () -> Unit = {},
) {
    var channelMenuOpen by remember { mutableStateOf(false) }
    var showTempLog by remember { mutableStateOf(false) }
    var showLoginGate by remember { mutableStateOf(false) }
    var showLoginExplainer by remember { mutableStateOf(false) }
    var loginGateTitle by remember { mutableStateOf("Nao da pra interagir sem conta") }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(searchOpen) { if (searchOpen) searchFocus.requestFocus() }
    val handle = state.channelHandle?.takeIf { it.isNotBlank() }
    // Inscritos • total de videos do canal (vem do InnerTube), nunca a contagem dos videos carregados.
    val subscribersLabel = listOfNotNull(
        state.subscribers?.takeIf { it.isNotBlank() },
        state.videoCountText?.takeIf { it.isNotBlank() },
    ).joinToString(" • ").takeIf { it.isNotBlank() }
    // Abas dinamicas (o numero e o id fixo da aba): Inicio e Sobre sempre; Videos / Playlists (Albuns) / Shorts so com conteudo.
    val tabs = buildList<Pair<Int, String>> {
        add(0 to "Início")
        if (state.videos.isNotEmpty()) add(1 to "Vídeos")
        if (state.channelPlaylists.isNotEmpty()) add(2 to (state.playlistsLabel ?: "Playlists"))
        if (state.shorts.isNotEmpty()) add(3 to "Shorts")
        add(4 to "Sobre")
    }
    Column(
        Modifier.fillMaxWidth().background(Color.Black)
    ) {
        // Barra de cima: voltar | compartilhar. Desce pra nao ficar em cima da barra de infos do celular.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaListCircleButton(VzIcons.ArrowBackIos, "Voltar", onBackClick)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MediaListCircleButton(VzIcons.Search, "Buscar no canal", onSearchToggle)
                MediaListCircleButton(VzIcons.MoreVert, "Mais opções", onMoreClick)
            }
        }
        // Lupa: campo de busca dentro do canal, filtra os videos/playlists ja carregados.
        if (searchOpen) {
            VzSearchInputBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onClose = onSearchToggle,
                placeholder = "Buscar neste canal",
                focusRequester = searchFocus,
                onSearch = {},
                closeOnStart = true,
            )
        }
        // FIX18 - Banner: so aparece se o criador tem banner. Sem banner = sem card vazio. Tamanho exato do criador: sem aspectRatio fixo, a imagem manda na altura (FillWidth).
        if (!state.bannerUrl.isNullOrBlank()) {
            Box(
Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(1707f / 283f).clip(RoundedCornerShape(12.dp)).clickable { onBannerClick() }
            ) {
                AsyncImage(model = state.bannerUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        // Avatar + nome + @ + inscritos
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
Modifier.size(80.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { onAvatarClick() }
            ) {
                if (!state.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(model = state.thumbnailUrl, contentDescription = state.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(text = state.name, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                if (!handle.isNullOrBlank()) {
                    Text(text = handle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!subscribersLabel.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(text = subscribersLabel, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Descricao com ...mais (clica pra expandir)
        if (!state.description.isNullOrBlank()) {
            val description = state.description
            if (descExpanded) {
                // Aberta: descricao COMPLETA, sem limite de linhas, com e-mail / telefone / @usuario / site clicaveis.
                LinkifiedText(
                    text = description,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    onPlainClick = onDescClick,
                )
            } else {
                Text(
                    text = description.take(110) + if (description.length > 110) "...mais" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { onDescClick() },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        // So Seguir, mesmo sistema do artista: Seguir / Seguindo, troca com onFollowClick (isFollowing).
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val followShape = RoundedCornerShape(50)
            VzSubscribeButton(
                vzSubscribed = state.isFollowing,
                ytSubscribed = VzAuth.isSubscribed(state.artistId),
                hasAccount = VzAuth.isLoggedIn,
                onVzToggle = { onFollowClick() },
                onYtClick = { VzAuth.openSubscribe(state.artistId) },
                onNeedLogin = { loginGateTitle = "Nao da pra se inscrever no YouTube sem conta"; showLoginGate = true },
            )
        }
        if (!state.debugLog.isNullOrBlank()) {
            TextButton(onClick = { showTempLog = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(text = "Ver log temporário", color = Color.White.copy(alpha = 0.65f))
            }
        }
        if (showTempLog) {
            AlertDialog(
                onDismissRequest = { showTempLog = false },
                title = { Text(text = "Log temporário") },
                text = { Text(text = state.debugLog ?: "Sem log ainda. Reabre o canal.", modifier = Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { TextButton(onClick = { showTempLog = false }) { Text(text = "Fechar") } },
            )
        }
        Spacer(Modifier.height(16.dp))
        // Abas igual a foto, com sublinhado na selecionada
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            items(tabs, key = { it.first }) { (index, tab) ->
                Column(Modifier.clickable { onTabSelected(index) }.padding(bottom = 8.dp)) {
                    Text(text = tab, style = MaterialTheme.typography.titleSmall, color = if (selectedTab == index) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (selectedTab == index) Color.White else Color.Transparent))
                }
            }
        }
    }
    if (showLoginGate) { VzAuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }
    if (showLoginExplainer) { VzLoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }
}

/** Slide de Musicas populares: 4 faixas por pagina, arrasta da direita pra esquerda pra proxima fileira de 4. */
// Retain four tracks per column and the existing sixteen-track shelf limit.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongsSlide(tracks: List<Track>, onSongClick: (Track) -> Unit, onTrackInfoClick: (Track) -> Unit) {
    ArtistTracksPager(tracks.take(16), onSongClick, onTrackInfoClick)
}

// Both shelves snap to groups of four; only the popular shelf imposes a limit.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistTracksPager(
    tracks: List<Track>, onSongClick: (Track) -> Unit, onTrackInfoClick: (Track) -> Unit,
    compactCounter: Boolean = false,
) {
    if (tracks.isEmpty()) return
    val pages = remember(tracks) { tracks.chunked(4) }
    val pager = rememberPagerState(pageCount = { pages.size })
    HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth(), contentPadding = RowPadding,
        pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
        Column(Modifier.fillMaxWidth()) {
            pages.getOrNull(page).orEmpty().forEach { track ->
                TrackListRow(track = track, onClick = { onSongClick(track) }, onMoreClick = { onTrackInfoClick(track) })
            }
        }
    }
    if (pages.size > 1) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            if (compactCounter) {
                Text("${pager.currentPage.coerceIn(0, pages.lastIndex) + 1} / ${pages.size}",
                    color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            } else repeat(pages.size) { index ->
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (pager.currentPage == index) 1f else 0.3f)))
            }
        }
    }
}

/** FIX15: Relacionados - foto circular, nome, ouvintes mensais. Ex: Vtzin x / 1,55 mi ouvintes mensais. */
@Composable
private fun RelatedArtistCard(
    artist: Artist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .width(124.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MediaThumbnail(
            imageUrl = artist.thumbnailUrl,
            shape = ThumbnailShape.CIRCLE,
            size = 124.dp,
            placeholderRes = R.drawable.holder,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        val listeners = artist.subscribers?.takeIf { it.isNotBlank() }
        if (!listeners.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = listeners,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}


/** Botao "Buscar mais" do canal: busca a proxima leva de videos/playlists no YouTube. */
@Composable
private fun ChannelLoadMoreButton(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)).clickable { onClick() }.padding(horizontal = 20.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

/** Botao redondo com a seta para baixo (ExpandMore): mostra +4 itens da secao. */
@Composable
private fun ChannelShowMoreButton(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable { onClick() }, contentAlignment = Alignment.Center) {
            Icon(VzIcons.ExpandMore, contentDescription = "Mostrar mais", tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

/** INICIO do canal: video mais famoso em destaque + Para voce + Videos + Mais acessados + Playlists. */
@Composable
private fun ChannelHome(
    state: ArtistUiState,
    onVideoClick: (Track) -> Unit,
    onTrackInfoClick: (Track) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onPlaylistMoreClick: (Playlist) -> Unit,
    onGoVideos: () -> Unit,
    onGoVideosTop: () -> Unit,
    onGoPlaylists: () -> Unit,
) {
    var videosShown by remember { mutableStateOf(4) }
    var topShown by remember { mutableStateOf(4) }
    var playlistsShown by remember { mutableStateOf(4) }
    val nowPlaying = LocalNowPlaying.current
    Column(Modifier.fillMaxWidth()) {
        // 1) Video mais famoso: card 16:9 grande preenchido, igual ao da aba Videos do Search.
        val top = state.mostViewedVideo
        if (top != null) {
            val playback = nowPlaying.playbackOf(top)
            MediaListVideoCard(track = top, isPlaying = playback.isPlaying, isPaused = playback.isPaused, onClick = { onVideoClick(top) }, onMoreClick = { onTrackInfoClick(top) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalPadding = 0.dp)
            Spacer(Modifier.height(SectionGap))
        }
        // 2) Para voce: fileira 16:9 que arrasta pro lado, ate 50 videos do canal.
        if (state.videos.isNotEmpty()) {
            Text(text = "Para você", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.videos.take(50), key = { it.id }) { video ->
                    val playback = nowPlaying.playbackOf(video)
                    MediaListVideoCard(track = video, isPlaying = playback.isPlaying, isPaused = playback.isPaused, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, modifier = Modifier.width(300.dp), horizontalPadding = 0.dp)
                }
            }
            Spacer(Modifier.height(SectionGap))
        }
        // 3) Videos: 4 em lista + seta pra mostrar +4, infinitamente.
        if (state.videos.isNotEmpty()) {
            SectionHeaderArrow(title = "Vídeos", onArrowClick = onGoVideos)
            state.videos.take(videosShown).forEach { video ->
                ChannelVideoCard(track = video, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, channelAvatarUrl = state.thumbnailUrl)
            }
            if (videosShown < state.videos.size || state.hasMoreVideos) {
                ChannelShowMoreButton(onClick = {
                    videosShown += 4
                    if (videosShown > state.videos.size && state.hasMoreVideos) { /* proxima leva vem pelo Buscar mais da aba Videos */ }
                })
            }
            Spacer(Modifier.height(SectionGap))
        }
        // 4) Videos mais acessados: os mais vistos em ordem, mesmo sistema 4 + 4.
        val byViews = state.videosByViews
        if (byViews.isNotEmpty()) {
            SectionHeaderArrow(title = "Vídeos mais acessados", onArrowClick = onGoVideosTop)
            byViews.take(topShown).forEach { video ->
                ChannelVideoCard(track = video, onClick = { onVideoClick(video) }, onMoreClick = { onTrackInfoClick(video) }, channelAvatarUrl = state.thumbnailUrl)
            }
            if (topShown < byViews.size) ChannelShowMoreButton(onClick = { topShown += 4 })
            Spacer(Modifier.height(SectionGap))
        }
        // 5) Playlists: 4 em lista + seta pra mostrar +4.
        if (state.channelPlaylists.isNotEmpty()) {
            SectionHeaderArrow(title = "Playlists", onArrowClick = onGoPlaylists)
            state.channelPlaylists.take(playlistsShown).forEach { playlist ->
                ChannelPlaylistCard(playlist = playlist, onClick = { onPlaylistClick(playlist) }, onMoreClick = { onPlaylistMoreClick(playlist) })
            }
            if (playlistsShown < state.channelPlaylists.size) ChannelShowMoreButton(onClick = { playlistsShown += 4 })
            Spacer(Modifier.height(SectionGap))
        }
        if (state.videos.isEmpty() && state.channelPlaylists.isEmpty()) {
            Text(text = "Nenhum vídeo ainda", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp))
        }
    }
}
