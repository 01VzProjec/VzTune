/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vztechcore.vztune.ui.components.sheets

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Album
import com.vztechcore.vztune.core.domain.music.Artist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.download.DownloadStatus
import com.vztechcore.vztune.data.download.TrackDownloadItem
import com.vztechcore.vztune.data.prefs.models.LocalPlaylist
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.ui.components.player.DefaultPlaylistCover
import com.vztechcore.vztune.ui.components.player.PlaylistCoverPalette
import com.vztechcore.vztune.ui.components.player.PlaylistMosaic
import com.vztechcore.vztune.ui.icons.actions.Add
import com.vztechcore.vztune.ui.icons.actions.Check
import com.vztechcore.vztune.ui.components.rows.SheetDownloadProgressRow
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.theme.DownloadGreen
import com.vztechcore.vztune.ui.icons.actions.Delete
import com.vztechcore.vztune.ui.icons.actions.DeleteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.actions.Info
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.media.AlbumIcon
import com.vztechcore.vztune.ui.icons.media.ArtistIcon
import com.vztechcore.vztune.ui.icons.media.Download
import com.vztechcore.vztune.ui.icons.media.DownloadDone
import com.vztechcore.vztune.ui.icons.actions.Credits
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.PlayNext
import com.vztechcore.vztune.ui.icons.actions.AddToQueue
import com.vztechcore.vztune.ui.icons.actions.RemoveFromPlaylist
import com.vztechcore.vztune.ui.icons.media.Groups
import com.vztechcore.vztune.ui.icons.media.PlaylistAdd

import com.vztechcore.vztune.ui.icons.media.Radio
import com.vztechcore.vztune.ui.components.sheets.PlaylistDetailsSheet


internal val SheetContainerColor = Color(0xFF121829)
internal val DangerRed = Color(0xFFF87171)

enum class TrackMenuContext {
    DEFAULT,
    RECENT_HISTORY,
    EXTERNAL_PLAYLIST,
    LOCAL_PLAYLIST,
}

/**
 * Context menu opened from the three-dots button on any track card across the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsSheet(
    track: Track,
    menuContext: TrackMenuContext = TrackMenuContext.DEFAULT,
    resolvedAlbum: Album? = null,
    isFavorite: Boolean,
    isDownloaded: Boolean = false,
    downloadItem: TrackDownloadItem? = null,
    localPlaylists: List<LocalPlaylist>,
    onDismiss: () -> Unit,
    onRemoveFromRecentHistory: (Track) -> Unit = {},
    onRemoveFromLocalPlaylist: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (playlistId: String, track: Track) -> Unit,
    onRemoveFromPlaylist: (playlistId: String, track: Track) -> Unit = { _, _ -> },
    onCreatePlaylist: (name: String, coverUri: Uri?, track: Track) -> Unit = { _, _, _ -> },
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownload: (Track) -> Unit = {},
    onRemoveDownload: (Track) -> Unit = {},
    onOpenDownloadsScreen: () -> Unit = {},
    onOpenAlbum: (Album) -> Unit = {},
    onOpenAlbumForTrack: (Track) -> Unit = {},
    onOpenArtistByName: (String) -> Unit,
    onOpenArtistForTrack: (Track, String) -> Unit = { _, name -> onOpenArtistByName(name) },
    onOpenChannelForTrack: (Track) -> Unit = {},
    onStartRadio: (Track) -> Unit = {},
    onTrackInfo: (Track) -> Unit,
    onCreatePlaylistWithDescription: ((String, Uri?, Track, String?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCredits by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showArtistPicker by remember { mutableStateOf(false) }
    var showRemoveDownloadSheet by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val artists = remember(track.artist) { parseTrackArtists(track.artist) }
    val isDownloading = downloadItem?.status == DownloadStatus.DOWNLOADING ||
        downloadItem?.status == DownloadStatus.QUEUED ||
        downloadItem?.status == DownloadStatus.PAUSED

    val addToPlaylistLabel = when (menuContext) {
        TrackMenuContext.EXTERNAL_PLAYLIST, TrackMenuContext.LOCAL_PLAYLIST -> "Adicionar à outra playlist"
        else -> "Adicionar à playlist"
    }

    if (showRemoveDownloadSheet) {
        RemoveDownloadSheet(
            track = track,
            onConfirmRemove = {
                showRemoveDownloadSheet = false
                onRemoveDownload(track)
                onDismiss()
            },
            onDismiss = { showRemoveDownloadSheet = false },
        )
        return
    }

    // Criar playlist abre POR CIMA do seletor (o seletor continua la atras).
    // Ao confirmar, a playlist nova ja nasce COM a faixa dentro e aparece com check.
    if (showCreatePlaylist) {
        PlaylistDetailsSheet(
            onDismiss = { showCreatePlaylist = false },
            onSave = { name, cover, description, _ ->
                if (onCreatePlaylistWithDescription != null) onCreatePlaylistWithDescription(name, cover, track, description)
                else onCreatePlaylist(name, cover, track)
                showCreatePlaylist = false
            },
        )
        return
    }

    if (showPlaylistPicker) {
        PlaylistPickerSheet(
            title = addToPlaylistLabel,
            playlists = localPlaylists,
            track = track,
            onPick = { playlist ->
                // Fica ABERTO: da pra adicionar em varias e ver o check aparecer.
                onAddToPlaylist(playlist.id, track)
            },
            onRemove = { playlist ->
                onRemoveFromPlaylist(playlist.id, track)
            },
            onCreateClick = { showCreatePlaylist = true },
            onDismiss = { showPlaylistPicker = false },
        )
        return
    }

    if (showArtistPicker) {
        ArtistPickerSheet(
            artists = artists,
            onPick = { artistName ->
                showArtistPicker = false
                onDismiss()
                // Passa a faixa: o resolver só aceita quem tem ESSA faixa no catálogo
                onOpenArtistForTrack(track, artistName)
            },
            onDismiss = { showArtistPicker = false },
        )
        return
    }

    if (showCredits) {
        TrackCreditsSheet(track = track, onDismiss = { showCredits = false })
        return
    }
    StandardTrackOptionsLayout(onDismiss = onDismiss, sheetState = sheetState) {
            TrackSheetHeader(track = track)

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = Color.White.copy(alpha = 0.08f),
            )

            // FIX10: 3 cards no topo (retangulos medios lado a lado, nome abaixo, icone dentro)
    val isYouTubeVideoTop = track.source == Source.YOUTUBE
    val downloadProgressTop = downloadItem?.progress ?: 0f
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val isLocal = menuContext == TrackMenuContext.LOCAL_PLAYLIST
        val isRecent = menuContext == TrackMenuContext.RECENT_HISTORY
        if (isLocal) {
            TopActionCard(icon = AppIcons.RemoveFromPlaylist, label = "Excluir da playlist", iconTint = Color(0xFFFF6B6B), onClick = { onRemoveFromLocalPlaylist(track); onDismiss() })
        } else if (isRecent) {
            TopActionCard(icon = AppIcons.DeleteFilled, label = "Apagar", iconTint = Color(0xFFFF6B6B), onClick = { onRemoveFromRecentHistory(track); onDismiss() })
        } else if (isDownloading) {
            TopActionCard(icon = AppIcons.Download, label = "Baixando...", iconTint = DownloadGreen, onClick = { onOpenDownloadsScreen(); onDismiss() })
        } else if (isDownloaded) {
            TopActionCard(icon = AppIcons.DownloadDone, label = "Baixada", iconTint = DownloadGreen, onClick = { showRemoveDownloadSheet = true })
        } else {
            TopActionCard(icon = AppIcons.Download, label = "Baixar faixa", iconTint = Color.White, onClick = { onDownload(track); onDismiss() })
        }
        TopActionCard(icon = AppIcons.PlaylistAdd, label = "Adicionar a uma playlist", iconTint = Color.White, onClick = { showPlaylistPicker = true })
        TopActionCard(icon = AppIcons.Share, label = "Compartilhar", iconTint = Color.White, onClick = { shareTrack(context, track); onDismiss() })
    }
    // 1. Baixar (somente playlist local / recentemente tocadas: vira primeiro da lista)
    if (menuContext == TrackMenuContext.LOCAL_PLAYLIST || menuContext == TrackMenuContext.RECENT_HISTORY) {
        if (isDownloading) {
            SheetDownloadProgressRow(progress = downloadProgressTop, label = "Baixando...", onClick = { onOpenDownloadsScreen(); onDismiss() })
        } else if (isDownloaded) {
            SheetOptionRow(icon = AppIcons.DownloadDone, label = "Baixada", subtitle = "Ver em Downloads", iconTint = DownloadGreen, onClick = { onOpenDownloadsScreen(); onDismiss() })
        } else {
            SheetOptionRow(icon = AppIcons.Download, label = "Baixar faixa", subtitle = "Ouvir offline", onClick = { onDownload(track); onDismiss() })
        }
    }
    // 2. Salvar aos favoritos
    SheetOptionRow(
        icon = if (isFavorite) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,
        label = if (isFavorite) "Remover dos favoritos" else "Salvar aos favoritos",
        iconTint = if (isFavorite) Color(0xFFEC4899) else Color.White,
        // Fecha PRIMEIRO e depois alterna: se a troca de estado recompor a tela,
        // o menu ja foi embora e nao fica aberto igual antes.
        onClick = { onDismiss(); onToggleFavorite(track) },
    )
    // 3. Reproduzir como proxima faixa
    SheetOptionRow(icon = AppIcons.PlayNext, label = "Reproduzir como proxima faixa", subtitle = "Toca logo depois da atual", onClick = { onPlayNext(track); onDismiss() })
    // 4. Adicionar a fila
    SheetOptionRow(icon = AppIcons.AddToQueue, label = "Adicionar a fila", subtitle = "Toca no final da fila", onClick = { onAddToQueue(track); onDismiss() })
    // 5. Iniciar radio
    SheetOptionRow(icon = AppIcons.Radio, label = "Iniciar radio", subtitle = "Baseada nesta faixa", onClick = { onStartRadio(track); onDismiss() })
    // 6. Ir para o album
    if (resolvedAlbum != null || !track.album.isNullOrBlank()) {
        SheetOptionRow(
            icon = AppIcons.AlbumIcon,
            label = "Ir para o album",
            subtitle = resolvedAlbum?.title ?: track.album,
            onClick = {
                if (resolvedAlbum != null) onOpenAlbum(resolvedAlbum) else onOpenAlbumForTrack(track)
                onDismiss()
            },
        )
    }
    // 7. Ir para a pagina do artista/canal (1 artista / varios artistas / video = canal)
    // FIX8: SEM foto atras do icone — icone limpo igual as outras linhas.
    // FIX8: video abre o CANAL REAL que postou (NewPipe uploaderUrl), nunca o 1o
    // artista da musica. Antes chamava onOpenArtistForTrack(track, artists.first())
    // e caia num artista/canal aleatorio com nome parecido (ex.: video do album
    // abrindo o canal do 1o artista em vez de quem postou).
    if (artists.isNotEmpty()) {
        val hasMultipleArtists = artists.size > 1 && !isYouTubeVideoTop
        if (hasMultipleArtists) {
            SheetOptionRow(
                icon = AppIcons.Groups,
                label = "Ir para a página do artista...",
                subtitle = artists.joinToString(", "),
                onClick = { showArtistPicker = true },
            )
        } else if (isYouTubeVideoTop) {
            SheetOptionRow(
                icon = AppIcons.Person,
                label = "Ir para a página do canal",
                subtitle = "Canal que postou este vídeo",
                onClick = { onDismiss(); onOpenChannelForTrack(track) },
            )
        } else {
            SheetOptionRow(
                icon = AppIcons.ArtistIcon,
                label = "Ir para a página do artista",
                subtitle = artists.first(),
                onClick = { onDismiss(); onOpenArtistForTrack(track, artists.first()) },
            )
        }
    }
    // 8. Mostrar creditos (somente musica ou video clipe da musica)
    val showCreditsOption = track.source == Source.YOUTUBE_MUSIC || (track.source == Source.YOUTUBE && !track.album.isNullOrBlank())
    if (showCreditsOption) {
        SheetOptionRow(icon = AppIcons.Credits, label = "Mostrar creditos da musica", subtitle = "Compositores, produtores e mais", onClick = { showCredits = true })
    }
    // 9. Track details
            SheetOptionRow(
                icon = AppIcons.Info,
                label = "Ver informações da faixa",
                onClick = {
                    onDismiss()
                    onTrackInfo(track)
                },
            )
    }
}
