/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.core.domain.player.PlaybackState
import com.vztechcore.vztune.core.domain.settings.AppSettings
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.store.AppSettingsStore
import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore
import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import com.vztechcore.vztune.ui.components.notifications.InfoAction
import com.vztechcore.vztune.ui.components.notifications.InfoCenter
import com.vztechcore.vztune.ui.components.notifications.NetworkStatus
import com.vztechcore.vztune.ui.components.notifications.checkNetworkStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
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

    private var lastShownFailureId = 0L

    init {
        viewModelScope.launch {
            ytMusicRepository.errorEvents.collect { event ->
                InfoCenter.showError(
                    channel = InfoCenter.GLOBAL,
                    text = event.userMessage,
                    action = InfoAction.YTMUSIC,
                    errorCode = event.httpCode,
                    detailsLog = event.logText,
                )
            }
        }
        viewModelScope.launch {
            playbackState.collect { state ->
                if (state.hasFailed && state.failureId > 0L && state.failureId != lastShownFailureId) {
                    lastShownFailureId = state.failureId
                    val netStatus = checkNetworkStatus(context)
                    val text = when (netStatus) {
                        NetworkStatus.OFFLINE -> "Sem conexão para tocar essa faixa."
                        NetworkStatus.WEAK -> "Conexão fraca. Não foi possível carregar."
                        NetworkStatus.ONLINE -> "Não foi encontrado. Tente novamente."
                    }
                    InfoCenter.showError(
                        channel = InfoCenter.GLOBAL,
                        text = text,
                        action = InfoAction.PLAYBACK,
                    )
                }
            }
        }
    }
}
