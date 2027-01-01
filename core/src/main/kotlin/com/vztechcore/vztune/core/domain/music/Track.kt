/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.music

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Long = 0L,
    val thumbnailUrl: String? = null,
    val source: Source,
    val streamUrl: String? = null,

    val isExplicit: Boolean = false,

    val viewCount: Long? = null,

    val publishedText: String? = null,

    val channelAvatarUrl: String? = null,
    val libraryKind: LibraryMediaKind? = null,
)

enum class LibraryMediaKind { MUSIC, VIDEO, SHORT }

fun Track.libraryMediaKind(): LibraryMediaKind = libraryKind ?: when (source) {
    Source.YOUTUBE -> LibraryMediaKind.VIDEO
    else -> LibraryMediaKind.MUSIC
}
