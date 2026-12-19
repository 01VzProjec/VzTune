/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.models

import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import kotlinx.serialization.Serializable

@Serializable
data class StoredTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Long = 0L,
    val thumbnailUrl: String? = null,
    val source: String,
    val isExplicit: Boolean = false,
    val libraryKindName: String? = null,
    val viewCount: Long? = null,
    val publishedText: String? = null,
    val channelAvatarUrl: String? = null,
) {
    val key: String get() = "$source:$id"

    fun toTrack(): Track? {
        val parsedSource = runCatching { Source.valueOf(source) }.getOrNull() ?: return null
        return Track(
            id = id, title = title, artist = artist, album = album,
            durationSeconds = durationSeconds, thumbnailUrl = thumbnailUrl,
            source = parsedSource, isExplicit = isExplicit,
            libraryKind = libraryKindName?.let { runCatching { LibraryMediaKind.valueOf(it) }.getOrNull() },
            viewCount = viewCount, publishedText = publishedText, channelAvatarUrl = channelAvatarUrl,
        )
    }

    companion object {
        fun from(track: Track) = StoredTrack(
            id = track.id, title = track.title, artist = track.artist, album = track.album,
            durationSeconds = track.durationSeconds, thumbnailUrl = track.thumbnailUrl,
            source = track.source.name, isExplicit = track.isExplicit,
            libraryKindName = track.libraryKind?.name,
            viewCount = track.viewCount, publishedText = track.publishedText, channelAvatarUrl = track.channelAvatarUrl,
        )
    }
}
