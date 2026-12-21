/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.medialist

import com.vztechcore.vztune.ui.screens.medialist.MediaListScreen
import com.vztechcore.vztune.ui.screens.medialist.MediaListTab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.components.cards.VzTrackRow
import com.vztechcore.vztune.ui.components.cards.VzVideoCard
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.player.playbackOf
import com.vztechcore.vztune.ui.components.text.VzChipRow

/**
 * Atalhos finos. Logica mora em VzTrackRow / VzVideoCard (components/cards).
 * Mesma assinatura pra nao quebrar MediaListScreen, ArtistScreen e overlays.
 */
@Composable
internal fun MediaListTrackRow(
    track: Track,
    index: Int?,
    isPlaying: Boolean,
    isPaused: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: (() -> Unit)? = null,
    showDragHandle: Boolean,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selection: Boolean? = null,
) {
    VzTrackRow(track = track, onClick = onClick, onMoreClick = onMoreClick, onAddToQueue = onAddToQueue, onPlayNext = onPlayNext, index = index, isPlaying = isPlaying, isPaused = isPaused, showDragHandle = showDragHandle, dragHandleModifier = dragHandleModifier, modifier = modifier, onLongClick = onLongClick, selection = selection)
}

@Composable
internal fun MediaListVideoCard(
    track: Track,
    isPlaying: Boolean,
    isPaused: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 12.dp,
) {
    // VZTUNE_PATCH_002_VIDEO_AVATAR
    val avatar = rememberMediaListAvatar(track)
    val displayTrack = remember(track, avatar) {
        if (avatar == null) track else track.copy(channelAvatarUrl = avatar)
    }
    VzVideoCard(track = displayTrack, isPlaying = isPlaying, isPaused = isPaused, onClick = onClick, onMoreClick = onMoreClick, modifier = modifier, horizontalPadding = horizontalPadding)
}

@Composable
internal fun MediaListTabs(selected: MediaListTab, onSelect: (MediaListTab) -> Unit) {
    VzChipRow(items = MediaListTab.entries, selected = selected, label = { it.label }, onSelect = onSelect)
}

@Composable
internal fun PlayableTrackRow(
    track: Track,
    index: Int?,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val playback = LocalNowPlaying.current.playbackOf(track)
    MediaListTrackRow(track = track, index = index, isPlaying = playback.isPlaying, isPaused = playback.isPaused, onClick = onClick, onMoreClick = onMoreClick, onPlayNext = onPlayNext, showDragHandle = false, dragHandleModifier = Modifier, modifier = modifier)
}

@Composable
internal fun PlayableVideoCard(
    track: Track,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playback = LocalNowPlaying.current.playbackOf(track)
    MediaListVideoCard(track = track, isPlaying = playback.isPlaying, isPaused = playback.isPaused, onClick = onClick, onMoreClick = onMoreClick, modifier = modifier)
}

@Singleton
class MediaListAvatarAccess @Inject constructor(val repository: YouTubeRepository)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaListAvatarEntryPoint {
    fun mediaListAvatarAccess(): MediaListAvatarAccess
}

@Composable
private fun rememberMediaListAvatar(track: Track): String? {
    if (!track.channelAvatarUrl.isNullOrBlank() || LocalInspectionMode.current) return null
    val app = LocalContext.current.applicationContext
    val repository = remember(app) {
        EntryPointAccessors.fromApplication(app, MediaListAvatarEntryPoint::class.java)
            .mediaListAvatarAccess().repository
    }
    val avatar = remember(track.id, repository) { mutableStateOf<String?>(null) }
    LaunchedEffect(track.id, repository) {
        avatar.value = repository.resolveMediaListVideoAvatar(track.id)
    }
    return avatar.value
}
