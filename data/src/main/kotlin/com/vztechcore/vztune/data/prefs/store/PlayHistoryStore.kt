/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.core.domain.music.libraryMediaKind
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Every track that played in the app; feeds "Recentemente tocadas" in the Library. */
@Singleton
class PlayHistoryStore @Inject constructor(
    @ApplicationContext context: Context,
) : TrackListStore(context, storeName = "vztune_play_history", maxItems = 180) {
    override suspend fun add(track: Track) {
        val item = StoredTrack.from(track)
        edit { current ->
            val counts = mutableMapOf<LibraryMediaKind, Int>()
            (listOf(item) + current.filterNot { it.key == item.key }).filter { entry ->
                val kind = entry.toTrack()?.libraryMediaKind() ?: return@filter true
                val n = (counts[kind] ?: 0) + 1
                counts[kind] = n
                n <= 60
            }.take(180)
        }
    }
}
