/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.player

import com.vztechcore.vztune.core.domain.player.PlaybackState
import com.vztechcore.vztune.data.di.ApplicationScope
import com.vztechcore.vztune.data.prefs.store.MostPlayedStore
import com.vztechcore.vztune.data.prefs.store.PlayHistoryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackRecorder @Inject constructor(
    private val playerController: PlayerController,
    private val historyStore: PlayHistoryStore,
    private val mostPlayedStore: MostPlayedStore,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    private var lastTrackKey: String? = null

    private var counted = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            playerController.state.collect { state ->
                val track = state.currentTrack
                val key = track?.let { "${it.source.name}:${it.id}" }

                if (key != lastTrackKey) {
                    lastTrackKey = key
                    counted = false

                    if (track != null) {
                        historyStore.add(track)
                    }
                }

                if (track != null && !counted && hasCrossedPlayThreshold(state)) {
                    counted = true
                    mostPlayedStore.record(track)
                }
            }
        }
    }

    private fun hasCrossedPlayThreshold(state: PlaybackState): Boolean {
        val duration = state.durationMs
        val position = state.positionMs
        if (duration <= 0L) return position >= MIN_PLAY_MS
        val half = duration / 2
        val threshold = minOf(MIN_PLAY_MS, half)
        return position >= threshold
    }

    private companion object {
        const val MIN_PLAY_MS = 30_000L
    }
}
