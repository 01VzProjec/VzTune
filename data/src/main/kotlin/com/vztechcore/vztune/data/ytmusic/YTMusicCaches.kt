/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.ytmusic

import com.vztechcore.vztune.core.domain.music.Source
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

internal object YTMusicCaches {

    val sourceCache = ConcurrentHashMap<String, Source>()

    val authorCache = ConcurrentHashMap<String, String>()

    val thumbnailCache = ConcurrentHashMap<String, String?>()

    val uncertainIds = ConcurrentHashMap.newKeySet<String>()

    val searchCache = TtlCache<String, JSONObject>(maxEntries = 60, ttlMs = 3 * 60 * 1000L)
    val artistCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 5 * 60 * 1000L)
    val albumCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 5 * 60 * 1000L)
    val playlistCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 3 * 60 * 1000L)
    val suggestionsCache = TtlCache<String, List<String>>(maxEntries = 250, ttlMs = 24L * 60 * 60 * 1000L)

    class TtlCache<K, V>(
        private val maxEntries: Int,
        private val ttlMs: Long,
    ) {
        private data class Entry<V>(val value: V, val expiresAtMs: Long)

        private val map = object : LinkedHashMap<K, Entry<V>>(maxEntries, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean =
                size > maxEntries
        }

        fun get(key: K): V? = synchronized(this) {
            val entry = map[key] ?: return null
            if (System.currentTimeMillis() >= entry.expiresAtMs) {
                map.remove(key)
                return null
            }
            entry.value
        }

        fun put(key: K, value: V) = synchronized(this) {
            map[key] = Entry(value, System.currentTimeMillis() + ttlMs)
        }
    }
}
