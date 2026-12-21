/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library

import com.vztechcore.vztune.ui.components.sheets.PlaylistDetailsSheet

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.*
import com.vztechcore.vztune.ui.components.AppCredits
import com.vztechcore.vztune.ui.components.cards.*
import com.vztechcore.vztune.ui.components.feedback.VzEmptyState
import com.vztechcore.vztune.ui.components.layout.SectionHeader
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.player.playbackOf
import com.vztechcore.vztune.ui.components.text.VzChipRow
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Add

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onTabSelected: (LibraryTab) -> Unit,
    onShortcutClick: (LibraryShortcut) -> Unit,
    onTrackClick: (Track) -> Unit,
    onTrackInfoClick: (Track) -> Unit,
    onPlaylistClick: (LibraryPlaylistItem) -> Unit,
    onCreatePlaylist: (String, Uri?) -> Unit,
    modifier: Modifier = Modifier,
    onShortClick: (Track, List<Track>) -> Unit = { _, _ -> },
    onCreatePlaylistWithDescription: ((String, Uri?, String?) -> Unit)? = null,
) {
    var creating by remember { mutableStateOf(false) }
    val tabs = LibraryTab.entries.filter { it != LibraryTab.YOUTUBE || state.youtubeConnected }
    Column(modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        Text("Sua Biblioteca", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White,
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        VzChipRow(
            items = tabs,
            selected = state.selectedTab,
            label = { it.label },
            icon = { it.icon },
            onSelect = onTabSelected,
        )
        key(state.selectedTab) {
            LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 190.dp), modifier = Modifier.fillMaxSize()) {
                when (state.selectedTab) {
                    LibraryTab.OVERVIEW -> libraryOverview(state, onShortcutClick, onTrackClick, onShortClick, onTrackInfoClick)
                    LibraryTab.VZTUNE -> playlistGrid(state.vzTubePlaylists, "As playlists do VzTube vão aparecer aqui quando a conta estiver conectada.", onPlaylistClick)
                    LibraryTab.YOUTUBE -> playlistGrid(state.youtubePlaylists, "Nenhuma playlist do YouTube encontrada.", onPlaylistClick)
                    LibraryTab.MY_PLAYLISTS -> playlistGrid(state.myPlaylists, "Toque em Nova playlist para começar.", onPlaylistClick, true, { creating = true })
                    LibraryTab.FAVORITES -> playlistGrid(state.favoritePlaylists, "Nenhuma playlist favoritada.", onPlaylistClick)
                    LibraryTab.DOWNLOADS -> playlistGrid(state.downloadedPlaylists, "Nenhuma playlist com todas as faixas baixadas.", onPlaylistClick)
                }
                item("credits") { AppCredits() }
            }
        }
    }
    if (creating) PlaylistDetailsSheet(onDismiss = { creating = false }, onSave = { name, uri, description, _ ->
        if (onCreatePlaylistWithDescription != null) onCreatePlaylistWithDescription(name, uri, description)
        else onCreatePlaylist(name, uri)
        creating = false
    })
}

@Composable
internal fun <T> LibraryChips(values: List<T>, selected: T, text: (T) -> String, choose: (T) -> Unit) {
    VzChipRow(items = values, selected = selected, label = text, onSelect = choose)
}

private fun LazyListScope.libraryOverview(state: LibraryUiState, shortcut: (LibraryShortcut) -> Unit,
    play: (Track) -> Unit, short: (Track, List<Track>) -> Unit, more: (Track) -> Unit) {
    item("main-favorites") {
        LibraryShortcutTile(LibraryShortcut.FAVORITES, state.previews[LibraryShortcut.FAVORITES],
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), featured = true) { shortcut(LibraryShortcut.FAVORITES) }
    }
    listOf(listOf(LibraryShortcut.FOLLOWED, LibraryShortcut.MOST_PLAYED),
        listOf(LibraryShortcut.DOWNLOADS, LibraryShortcut.CACHE)).forEach { pair ->
        item("tiles-${pair.first().name}") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { value -> LibraryShortcutTile(value, state.previews[value], Modifier.weight(1f)) { shortcut(value) } }
            }
        }
    }
    item("saved-sounds") {
        TextButton(onClick = { shortcut(LibraryShortcut.SOUNDS) }, modifier = Modifier.padding(start = 12.dp)) { Text("Sons salvos dos Shorts") }
    }
    item("history") { SectionHeader(title = "Histórico") }
    val videos = state.recentTracks.filter { it.libraryMediaKind() == LibraryMediaKind.VIDEO }.distinctBy(::libraryTrackKey).take(20)
    val shorts = state.recentTracks.filter { it.libraryMediaKind() == LibraryMediaKind.SHORT }.distinctBy(::libraryTrackKey).take(20)
    val music = state.recentTracks.filter { it.libraryMediaKind() == LibraryMediaKind.MUSIC }.distinctBy(::libraryTrackKey).take(20)
    item("history-videos") {
        Column {
            SectionHeader(title = "Vídeos")
            if (videos.isEmpty()) HistoryEmpty("Nenhum vídeo assistido.")
            else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(videos, key = ::libraryTrackKey) { track ->
                    val playback = LocalNowPlaying.current.playbackOf(track)
                    VzVideoCard(track, playback.isPlaying, playback.isPaused, { play(track) }, { more(track) },
                        modifier = Modifier.width(248.dp), horizontalPadding = 0.dp)
                }
            }
        }
    }
    item("history-shorts") {
        Column {
            SectionHeader(title = "Shorts")
            if (shorts.isEmpty()) HistoryEmpty("Nenhum Short assistido.")
            else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shorts, key = ::libraryTrackKey) { track ->
                    Box(Modifier.width(116.dp)) { ShortCard(track, { short(track, shorts) }, { more(track) }) }
                }
            }
        }
    }
    item("history-music") { SectionHeader(title = "Músicas") }
    if (music.isEmpty()) item("no-music") { HistoryEmpty("Nenhuma música tocada.") }
    items(music, key = { "music:${libraryTrackKey(it)}" }, contentType = { "music" }) { track ->
        VzTrackRow(track, { play(track) }, { more(track) })
    }
}

@Composable
private fun HistoryEmpty(text: String) {
    Text(text, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), color = Color.White.copy(alpha = .62f),
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun LibraryShortcutTile(shortcut: LibraryShortcut, preview: LibraryPreview?, modifier: Modifier,
    featured: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val thumbs = preview?.thumbs.orEmpty()
    Box(modifier.height(if (featured) 126.dp else 118.dp).clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xFF19233D), shortcut.accent.copy(alpha = .18f))))
        .clickable(onClick = onClick).padding(14.dp)) {
        val avatar = shortcut == LibraryShortcut.FOLLOWED
        Box(Modifier.align(if (featured) Alignment.CenterEnd else Alignment.TopEnd).width(if (featured) 108.dp else 64.dp)
            .height(if (featured) 82.dp else 44.dp)) {
            if (thumbs.isEmpty()) Icon(shortcut.icon, null, Modifier.align(Alignment.CenterEnd), tint = shortcut.accent)
            thumbs.reversed().forEachIndexed { index, url ->
                val thumbShape = if (avatar) CircleShape else RoundedCornerShape(8.dp)
                val alignment = if (index == 0 && thumbs.size > 1) Alignment.CenterStart else Alignment.CenterEnd
                AsyncImage(url, null, Modifier.align(alignment).size(if (featured) 70.dp else 36.dp)
                    .rotate(if (avatar || thumbs.size == 1) 0f else if (index == 0) -12f else 7f)
                    .clip(thumbShape).background(Color(0xFF293654)), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.align(if (featured) Alignment.CenterStart else Alignment.BottomStart)) {
            Text(shortcut.label, color = Color.White, style = if (featured) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, maxLines = 2)
            val count = preview?.count ?: 0
            Text(if (shortcut == LibraryShortcut.CACHE) "$count · ${preview?.detail ?: "0 B"}" else if (count == 1) "1 item" else "$count itens",
                color = Color.White.copy(alpha = .64f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal fun libraryTrackKey(track: Track): String = "${track.source.name}:${track.id}"
internal fun libraryBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(java.util.Locale("pt", "BR"), "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(java.util.Locale("pt", "BR"), "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

private sealed interface GridCell {
    val key: String
    data object Create : GridCell {
        override val key: String = "create"
    }
    data class Playlist(val item: LibraryPlaylistItem) : GridCell {
        override val key: String get() = "${item.sourceName}:${item.id}:${item.isAlbum}"
    }
}

private fun LazyListScope.playlistGrid(
    items: List<LibraryPlaylistItem>,
    emptyText: String,
    onPlaylistClick: (LibraryPlaylistItem) -> Unit,
    showCreateCard: Boolean = false,
    onCreateClick: () -> Unit = {},
) {
    val cells = buildList<GridCell> {
        if (showCreateCard) add(GridCell.Create)
        items.distinctBy { "${it.sourceName}:${it.id}:${it.isAlbum}" }.forEach { add(GridCell.Playlist(it)) }
    }
    val columns = 3

    items(cells.chunked(columns), key = { row -> row.joinToString("|") { it.key } }) { row ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            row.forEach { cell ->
                Box(Modifier.weight(1f)) {
                    when (cell) {
                        GridCell.Create -> CreatePlaylistCard(onCreateClick)
                        is GridCell.Playlist -> CoverCard(
                            title = cell.item.title,
                            subtitle = cell.item.subtitle,
                            imageUrl = cell.item.imageUrl,
                            mosaic = cell.item.mosaic,
                            onClick = { onPlaylistClick(cell.item) },
                        )
                    }
                }
            }
            repeat(columns - row.size) {
                Spacer(Modifier.weight(1f))
            }
        }
    }

    if (items.isEmpty()) item(key = "grid_empty") { EmptyMessage(emptyText) }
}

@Composable
private fun CreatePlaylistCard(onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                VzIcons.Add,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Nova playlist",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
        )
    }
}

@Composable
internal fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    // Atalho fino: logica mora em components/feedback/VzEmptyState.kt
    VzEmptyState(text = text, modifier = modifier)
}
