/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.core.domain.player.PlaybackState
import com.vztechcore.vztune.core.domain.settings.AppSettings
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.store.AppSettingsStore
import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore
import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import com.vztechcore.vztune.ui.components.feedback.VzInfoAction
import com.vztechcore.vztune.ui.components.feedback.VzInfoCenter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    appSettingsStore: AppSettingsStore,
    playerController: PlayerController,
    downloadedTracksStore: DownloadedTracksStore,
    ytMusicRepository: YTMusicRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = appSettingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val playbackState: StateFlow<PlaybackState> = playerController.state
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlaybackState())

    val downloadedKeys: StateFlow<Set<String>> = downloadedTracksStore.downloadedKeys
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    init {
        viewModelScope.launch {
            ytMusicRepository.errorEvents.collect { event ->
                VzInfoCenter.showError(
                    channel = VzInfoCenter.GLOBAL,
                    text = event.userMessage,
                    action = VzInfoAction.YTMUSIC,
                    errorCode = event.httpCode,
                    detailsLog = event.logText,
                )
            }
        }
    }
}
