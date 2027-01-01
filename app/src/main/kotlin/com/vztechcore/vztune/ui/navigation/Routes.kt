/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import com.vztechcore.vztune.core.domain.music.VerifiedKind
import kotlinx.serialization.Serializable

object Routes {
    @Serializable data object Home
    @Serializable data object Feed
    @Serializable data object Library
    @Serializable data object Account
    @Serializable data object AccountChannel
    @Serializable data object Search
    @Serializable data object Downloads

    @Serializable data class MediaList(
        val id: String,
        val isAlbum: Boolean,
        val title: String,
        val subtitle: String? = null,
        val thumbnailUrl: String? = null,
        val sourceName: String? = null,
    )

    @Serializable data class Artist(
        val id: String,
        val name: String,
        val thumbnailUrl: String? = null,

        val isYouTubeChannel: Boolean = false,

        val initialTab: Int = 0,
        val verifiedKind: VerifiedKind = VerifiedKind.NONE,
    )

    @Serializable data class ArtistList(
        val artistId: String,
        val artistName: String,
        val kind: String,
        val browseId: String,
        val params: String? = null,
    )

    @Serializable data class LibraryList(val kind: String, val settings: Boolean = false)

    @Serializable data class TrackInfo(
        val id: String,
        val title: String,
        val artist: String,
        val album: String?,
        val thumbnailUrl: String?,
        val sourceName: String,
        val durationSeconds: Long,
    )

    @Serializable data class Shorts(
        val feedKey: String,
        val startIndex: Int = 0,
        val channelId: String,
        val channelName: String,
        val channelAvatarUrl: String? = null,
        val channelHandle: String? = null,
    )
    @Serializable data class HashtagShorts(val tag: String)
    @Serializable data object Login
}
