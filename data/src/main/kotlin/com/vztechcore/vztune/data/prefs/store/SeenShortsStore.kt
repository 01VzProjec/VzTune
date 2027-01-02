/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import com.vztechcore.vztune.core.domain.music.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeenShortsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val lock = Any()
    private val orderedIds = LinkedHashSet<String>()
    private var loadedAccountId: String? = null

    private fun fileFor(accountId: String) = File(context.filesDir, "vztune_seen_shorts__${accountId}.json")

    private fun ensureLoadedLocked(accountId: String) {
        if (loadedAccountId == accountId) return
        loadedAccountId = accountId
        orderedIds.clear()
        runCatching {
            val f = fileFor(accountId)
            if (!f.exists()) return@runCatching
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotEmpty()) orderedIds.add(id)
            }
            trimLocked()
        }
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        val accId = ActiveAccountScope.currentId
        synchronized(lock) { ensureLoadedLocked(accId) }
    }

    fun hasSeen(videoId: String): Boolean = synchronized(lock) {
        ensureLoadedLocked(ActiveAccountScope.currentId)
        videoId in orderedIds
    }

    fun filterUnseen(tracks: List<Track>): List<Track> = synchronized(lock) {
        ensureLoadedLocked(ActiveAccountScope.currentId)
        tracks.filter { it.id.isNotBlank() && it.id !in orderedIds }
    }

    suspend fun markSeen(videoId: String) {
        if (videoId.isBlank()) return
        val accId = ActiveAccountScope.currentId
        val snapshot = synchronized(lock) {
            ensureLoadedLocked(accId)
            orderedIds.remove(videoId)
            orderedIds.add(videoId)
            trimLocked()
            ArrayList(orderedIds)
        }
        withContext(Dispatchers.IO) { persist(fileFor(accId), snapshot) }
    }

    private fun trimLocked() {
        while (orderedIds.size > MAX_SEEN_IDS) {
            val it = orderedIds.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else break
        }
    }

    private fun persist(target: File, ids: List<String>) {
        synchronized(lock) {
            runCatching {
                val arr = JSONArray()
                ids.forEach { arr.put(it) }
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(arr.toString())
                if (!tmp.renameTo(target)) {
                    target.writeText(arr.toString())
                    tmp.delete()
                }
            }
        }
    }

    private companion object {
        const val FILE_NAME = "vztune_seen_shorts.json"
        const val MAX_SEEN_IDS = 4_000
    }
}
