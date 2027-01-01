/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.DownloadedTrack
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadedTracksStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : JsonListStore<DownloadedTrack>(
    context = context,
    storeName = "vztune_downloaded_tracks",
    keyName = "downloads",
    serializer = DownloadedTrack.serializer(),
    idOf = { it.key },
) {

    val downloadsDir: File
        get() = File(context.filesDir, "downloads").apply {
            if (!exists()) mkdirs()
        }

    val downloadedKeys: Flow<Set<String>> = items.map { list ->
        list.filter { File(it.filePath).let { file -> file.isFile && file.length() > 0L } }
            .map { it.key }
            .toSet()
    }

    fun containsTrack(track: Track): Flow<Boolean> {
        val key = StoredTrack.from(track).key
        return downloadedKeys.map { key in it }
    }

    val recentCompleted7Days: Flow<List<DownloadedTrack>> = items.map { list ->
        val now = System.currentTimeMillis()
        list.filter { File(it.filePath).exists() && it.isWithinSevenDays(now) }
            .sortedByDescending { it.downloadedAtMs }
    }

    suspend fun getLocalFile(track: Track): File? {
        val key = StoredTrack.from(track).key
        val entry = items.first().firstOrNull { it.key == key } ?: return null
        val file = File(entry.filePath)
        return if (file.exists() && file.length() > 0L) file else null
    }

    suspend fun saveDownload(downloadedTrack: DownloadedTrack) {
        addFirst(downloadedTrack)
    }

    suspend fun deleteDownload(track: Track) {
        val key = StoredTrack.from(track).key
        deleteByKey(key)
    }

    suspend fun deleteByKey(key: String) {
        val existing = items.first().firstOrNull { it.key == key }
        if (existing != null) {
            runCatching { File(existing.filePath).delete() }
        }
        remove(key)
    }
}
