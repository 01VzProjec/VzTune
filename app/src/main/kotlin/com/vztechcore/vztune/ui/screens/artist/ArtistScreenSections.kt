/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Renders artist shelves, the popular-tracks pager, and the saved-tracks destination.
package com.vztechcore.vztune.ui.screens.artist

import com.vztechcore.vztune.ui.components.badges.VerifiedBadge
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

@Composable
internal fun ArtistDescription(description: String?) {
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
internal fun SectionHeaderArrow(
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
internal fun ChannelHeader(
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
            SearchBar(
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = state.name, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    VerifiedBadge(state.verifiedKind, 20.dp, Modifier.padding(start = 4.dp))
                }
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
internal fun SongsSlide(tracks: List<Track>, onSongClick: (Track) -> Unit, onTrackInfoClick: (Track) -> Unit) {
    ArtistTracksPager(tracks.take(16), onSongClick, onTrackInfoClick)
}

// Both shelves snap to groups of four; only the popular shelf imposes a limit.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ArtistTracksPager(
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
internal fun RelatedArtistCard(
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
            VerifiedBadge(artist.verifiedKind, 14.dp, Modifier.padding(start = 4.dp))
        }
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
