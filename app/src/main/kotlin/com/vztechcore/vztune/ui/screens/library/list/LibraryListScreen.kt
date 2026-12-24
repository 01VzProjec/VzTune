/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library.list

import com.vztechcore.vztune.ui.components.badges.VerifiedBadge
import com.vztechcore.vztune.core.domain.music.VerifiedKind
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.R
import com.vztechcore.vztune.core.domain.music.*
import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import com.vztechcore.vztune.data.prefs.store.SavedShortSound
import com.vztechcore.vztune.data.prefs.store.VzCachePolicy
import com.vztechcore.vztune.ui.components.cards.*
import com.vztechcore.vztune.ui.components.layout.DetailTopBar
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.player.playbackOf
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.media.Download
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.icons.player.Shuffle
import com.vztechcore.vztune.ui.screens.library.*

private enum class MediaFilter(val title: String, val kind: LibraryMediaKind?) {
    ALL("Tudo", null), MUSIC("Músicas", LibraryMediaKind.MUSIC), VIDEO("Vídeos", LibraryMediaKind.VIDEO), SHORT("Shorts", LibraryMediaKind.SHORT)
}
private enum class FollowFilter(val title: String) { ALL("Tudo"), LOCAL("VzTube"), YOUTUBE("YouTube") }

@Composable
fun LibraryListScreen(
    state: LibraryListUiState,
    onBackClick: () -> Unit,
    onPlaySelection: (Track, List<Track>) -> Unit,
    onTrackInfoClick: (Track) -> Unit,
    onArtistClick: (FollowedArtist) -> Unit,
    onShortClick: (Track, List<Track>) -> Unit,
    onCachePolicy: (VzCachePolicy) -> Unit,
    onRemoveSound: (String) -> Unit,
    onOpenSoundSource: (SavedShortSound) -> Unit,
    settings: Boolean = false,
    onOpenSettings: () -> Unit = {},
    onDownloadsHistoryClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (settings) {
        CacheSettings(state.policy, onCachePolicy, onBackClick)
        return
    }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(MediaFilter.ALL) }
    var followFilter by rememberSaveable { mutableStateOf(FollowFilter.ALL) }
    var soundToRemove by remember { mutableStateOf<SavedShortSound?>(null) }
    val isSounds = state.shortcut == LibraryShortcut.SOUNDS
    val isCache = state.shortcut == LibraryShortcut.CACHE
    val canShuffle = state.shortcut == LibraryShortcut.FAVORITES || state.shortcut == LibraryShortcut.MOST_PLAYED
    val text = query.trim()
    val tracks = remember(state.tracks, filter, text) { state.tracks.distinctBy(::libraryTrackKey).filter {
        (filter.kind == null || it.libraryMediaKind() == filter.kind) && (it.title.contains(text, true) || it.artist.contains(text, true))
    } }
    val subscriptions = remember(state.subscriptions, followFilter, text) { state.subscriptions.filter {
        (when (followFilter) {
            FollowFilter.ALL -> true
            FollowFilter.LOCAL -> it.local
            FollowFilter.YOUTUBE -> it.origins.isNotEmpty()
        }) && (it.artist.name.contains(text, true) || it.artist.handle.orEmpty().contains(text, true))
    } }
    val sounds = state.sounds.filter { it.title.contains(text, true) || it.creator.orEmpty().contains(text, true) }
    fun closeSearch() { searching = false; query = "" }
    fun play(track: Track, visible: List<Track> = tracks) {
        val shorts = visible.filter { it.libraryMediaKind() == LibraryMediaKind.SHORT }
        if (track.libraryMediaKind() == LibraryMediaKind.SHORT && state.shortcut != LibraryShortcut.DOWNLOADS) onShortClick(track, shorts)
        else onPlaySelection(track, visible)
    }
    BackHandler(searching) { closeSearch() }
    Column(modifier.fillMaxSize().background(Color.Black)) {
        DetailTopBar(title = state.shortcut.label, onBackClick = onBackClick, actions = {
            if (canShuffle) FilledTonalButton(enabled = tracks.isNotEmpty(), onClick = {
                val shuffled = tracks.shuffled()
                shuffled.firstOrNull()?.let { play(it, shuffled) }
            }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                Icon(VzIcons.Shuffle, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Aleatório")
            }
            if (isCache) LibraryAction(painter = R.drawable.vz_library_settings, description = "Configurações do cache", onClick = onOpenSettings)
            if (state.shortcut == LibraryShortcut.DOWNLOADS) LibraryAction(VzIcons.Download, "Histórico de downloads", onDownloadsHistoryClick)
            LibraryAction(VzIcons.Search, "Pesquisar") { if (searching) closeSearch() else searching = true }
        })
        if (searching) OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text(if (state.isArtistList) "Pesquisar nome ou @" else "Pesquisar nesta lista") },
            trailingIcon = { LibraryAction(VzIcons.Close, "Fechar pesquisa") { closeSearch() } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        if (state.isArtistList) LibraryChips(FollowFilter.entries, followFilter, { it.title }, { followFilter = it })
        else if (!isSounds) LibraryChips(MediaFilter.entries, filter, { it.title }, { filter = it })
        if (isCache) Text("${libraryBytes(state.cachedBytes.values.sum())} em segmentos temporários · não são downloads.",
            Modifier.padding(horizontal = 18.dp, vertical = 6.dp), color = Color.White.copy(alpha = .68f), style = MaterialTheme.typography.bodySmall)
        key(filter, followFilter) {
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 145.dp)) {
                when {
                    state.isArtistList -> {
                        if (subscriptions.isEmpty()) item("empty") {
                            EmptyMessage(if (followFilter == FollowFilter.YOUTUBE && !state.youtubeConnected)
                                "Conecte uma conta do YouTube quando a integração estiver disponível." else if (text.isNotEmpty()) "Nenhum resultado." else state.emptyMessage)
                        }
                        items(subscriptions, key = { "channel:${it.artist.id}" }, contentType = { "channel" }) { entry ->
                            SubscriptionRow(entry) { onArtistClick(entry.artist) }
                        }
                    }
                    isSounds -> {
                        if (sounds.isEmpty()) item("empty") { EmptyMessage(if (text.isNotEmpty()) "Nenhum resultado." else state.emptyMessage) }
                        items(sounds, key = { "sound:${it.id}" }, contentType = { "sound" }) { sound ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(sound.thumbnailUrl, null, Modifier.size(50.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(sound.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    sound.creator?.let { Text(it, color = Color.White.copy(alpha = .65f)) }
                                }
                                if (sound.sourceShortId != null) TextButton(onClick = { onOpenSoundSource(sound) }) { Text("Origem") }
                                LibraryAction(VzIcons.Close, "Remover som salvo") { soundToRemove = sound }
                            }
                        }
                    }
                    else -> {
                        if (tracks.isEmpty()) item("empty") { EmptyMessage(if (text.isNotEmpty()) "Nenhum resultado." else state.emptyMessage) }
                        items(tracks, key = { "track:${libraryTrackKey(it)}" }, contentType = { it.libraryMediaKind() }) { track ->
                            val click = { play(track) }
                            val more = { onTrackInfoClick(track) }
                            when (track.libraryMediaKind()) {
                                LibraryMediaKind.MUSIC -> VzTrackRow(track, click, more)
                                LibraryMediaKind.VIDEO -> if (filter == MediaFilter.VIDEO) {
                                    val playback = LocalNowPlaying.current.playbackOf(track)
                                    VzVideoCard(track, playback.isPlaying, playback.isPaused, click, more)
                                } else ChannelVideoCard(track, click, more, channelAvatarUrl = track.channelAvatarUrl)
                                LibraryMediaKind.SHORT -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.width(92.dp)) { ShortCard(track, click, more) }
                                    Column(Modifier.weight(1f).clickable(onClick = click).padding(start = 12.dp)) {
                                        Text(track.title, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = Color.White.copy(alpha = .65f), maxLines = 2)
                                    }
                                }
                            }
                            val key = libraryTrackKey(track)
                            val detail = state.counts[key]?.let { if (it == 1) "1 reprodução" else "$it reproduções" }
                                ?: state.cachedBytes[key]?.let { libraryBytes(it) }
                            if (detail != null) Text(detail, Modifier.padding(start = 16.dp, bottom = 8.dp), color = Color.White.copy(alpha = .62f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
    soundToRemove?.let { sound ->
        AlertDialog(onDismissRequest = { soundToRemove = null }, title = { Text("Remover som salvo?") },
            text = { Text(sound.title) }, dismissButton = { TextButton(onClick = { soundToRemove = null }) { Text("Cancelar") } },
            confirmButton = { TextButton(onClick = { onRemoveSound(sound.id); soundToRemove = null }) { Text("Remover") } })
    }
}

@Composable
private fun SubscriptionRow(entry: LibrarySubscription, onClick: () -> Unit) {
    val artist = entry.artist
    val meta = listOfNotNull(artist.handle?.trim()?.trimStart('@')?.takeIf { it.isNotBlank() }?.let { "@$it" }, artist.subscriberLabel?.takeIf { it.isNotBlank() }).joinToString(" • ")
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF253151)), contentAlignment = Alignment.Center) {
            Text(artist.name.take(1).uppercase(), color = Color.White)
            if (!artist.thumbnailUrl.isNullOrBlank()) AsyncImage(artist.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (artist.verifiedKind == VerifiedKind.NONE) {
                Text(artist.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Text(artist.name, modifier = Modifier.weight(1f, fill = false), color = Color.White,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                VerifiedBadge(artist.verifiedKind, 16.dp, Modifier.padding(start = 4.dp))
            }
            if (meta.isNotEmpty()) Text(meta, color = Color.White.copy(alpha = .66f), style = MaterialTheme.typography.bodySmall)
            if (entry.local) Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.app_icon), null, Modifier.size(17.dp).clip(CircleShape))
                Text("Inscrito no VzTube", Modifier.padding(start = 5.dp), color = Color(0xFF9DD2FF), style = MaterialTheme.typography.labelSmall)
            }
            if (entry.origins.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (SubscriptionOrigin.YOUTUBE in entry.origins) Image(painterResource(R.drawable.vz_library_youtube), "YouTube", Modifier.size(17.dp))
                if (SubscriptionOrigin.YOUTUBE_MUSIC in entry.origins) Image(painterResource(R.drawable.vz_library_youtube_music), "YouTube Music", Modifier.size(17.dp))
                Text("Inscrito no YouTube", color = Color(0xFFFFB9B9), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun CacheSettings(policy: VzCachePolicy, update: (VzCachePolicy) -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        DetailTopBar(title = "Configurações do cache", onBackClick = back)
        LazyColumn(contentPadding = PaddingValues(bottom = 145.dp)) {
            item("time") {
                Text("Tempo de armazenamento", Modifier.padding(16.dp), color = Color.White, fontWeight = FontWeight.Bold)
                LibraryChips(listOf(24, 72, 168), policy.hours, { when (it) { 24 -> "24 h"; 72 -> "3 dias"; else -> "7 dias" } }, { update(policy.copy(hours = it)) })
            }
            item("count") {
                Text("Quantidade máxima", Modifier.padding(16.dp), color = Color.White, fontWeight = FontWeight.Bold)
                LibraryChips(listOf(100, 200, 300, 500, 700, 1000), policy.items, { it.toString() }, { update(policy.copy(items = it)) })
            }
            item("size") {
                Text("Espaço máximo para itens indexados", Modifier.padding(16.dp), color = Color.White, fontWeight = FontWeight.Bold)
                LibraryChips(listOf(128, 256, 384), policy.mib, { "$it MB" }, { update(policy.copy(mib = it)) })
                Text("O cache pode guardar apenas partes do conteúdo. A limpeza não afeta downloads.",
                    Modifier.padding(16.dp), color = Color.White.copy(alpha = .65f))
            }
        }
    }
}

@Composable
private fun LibraryAction(image: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) { Icon(image, description, tint = Color.White) }
}
@Composable
private fun LibraryAction(painter: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) { Icon(painterResource(painter), description, tint = Color.White) }
}
