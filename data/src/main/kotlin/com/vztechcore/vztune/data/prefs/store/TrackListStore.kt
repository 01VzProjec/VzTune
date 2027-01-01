/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

abstract class TrackListStore(
    context: Context,
    storeName: String,
    maxItems: Int,
) : JsonListStore<StoredTrack>(
    context = context,
    storeName = storeName,
    keyName = "tracks",
    serializer = StoredTrack.serializer(),
    idOf = { it.key },
    maxItems = maxItems,
) {
    val tracks: Flow<List<Track>> = items.map { list -> list.mapNotNull { it.toTrack() } }

    open suspend fun add(track: Track) = addFirst(StoredTrack.from(track))

    suspend fun toggle(track: Track) = toggle(StoredTrack.from(track))

    fun containsTrack(track: Track): Flow<Boolean> = contains(StoredTrack.from(track).key)
}
