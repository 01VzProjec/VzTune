/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library

import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SubscriptionOrigin { YOUTUBE, YOUTUBE_MUSIC }

data class LibraryRemoteSubscription(
    val artist: FollowedArtist,
    val origins: Set<SubscriptionOrigin>,
)

data class LibraryAccountSnapshot(
    val subscriptions: List<LibraryRemoteSubscription> = emptyList(),
    val youtubePlaylists: List<LibraryPlaylistItem> = emptyList(),
    val vzTubePlaylists: List<LibraryPlaylistItem> = emptyList(),
)

/** The future authenticated repository supplies a snapshot; null means signed out. */
@Singleton
class LibraryAccountBridge @Inject constructor() {
    private val snapshot = MutableStateFlow<LibraryAccountSnapshot?>(null)
    val account = snapshot.asStateFlow()
    fun publish(value: LibraryAccountSnapshot?) { snapshot.value = value }
}
