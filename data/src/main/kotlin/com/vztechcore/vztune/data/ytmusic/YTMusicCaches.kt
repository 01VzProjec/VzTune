/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.ytmusic

import com.vztechcore.vztune.core.domain.music.Source
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared in-memory caches across the whole YT Music pipeline.
 * Same lifetime as the app process — keyed by videoId or browse/query key.
 */
internal object YTMusicCaches {

    /** Which source each video belongs to (YT_MUSIC vs YOUTUBE). */
    val sourceCache = ConcurrentHashMap<String, Source>()

    /** Resolved artist name per video (avoids repeated player calls). */
    val authorCache = ConcurrentHashMap<String, String>()

    /** Resolved thumbnail URL per video. */
    val thumbnailCache = ConcurrentHashMap<String, String?>()

    /** Video IDs whose source is still uncertain. */
    val uncertainIds = ConcurrentHashMap.newKeySet<String>()

    /** Raw JSON TTL caches to reduce burst traffic against music.youtube.com. */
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
