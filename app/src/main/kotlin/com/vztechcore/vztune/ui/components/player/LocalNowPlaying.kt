/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.player

import androidx.compose.runtime.compositionLocalOf
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.player.PlaybackState

val LocalNowPlaying = compositionLocalOf { PlaybackState() }

data class TrackPlayback(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
)

fun PlaybackState.playbackOf(track: Track): TrackPlayback {
    val isCurrent = isCurrent(track.id, track.source)
    return TrackPlayback(
        isPlaying = isCurrent && this.isPlaying,
        isPaused = isCurrent && !this.isPlaying,
    )
}
