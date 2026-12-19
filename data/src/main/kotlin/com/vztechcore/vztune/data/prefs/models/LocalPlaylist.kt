/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.models

import kotlinx.serialization.Serializable

@Serializable
data class LocalPlaylist(
    val id: String,
    val name: String,
    val coverPath: String? = null,
    val tracks: List<StoredTrack> = emptyList(),
    val description: String? = null,
) {
    val mosaic: List<String>
        get() = tracks.mapNotNull { it.thumbnailUrl }.distinct().take(4)
}
