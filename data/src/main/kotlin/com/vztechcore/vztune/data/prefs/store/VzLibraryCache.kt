/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.SimpleCache
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

@Serializable
data class VzCacheRecord(val track: StoredTrack, val bucket: String, val hashes: List<String>, val touched: Long) {
    val key: String get() = "$bucket:${track.key}"
}

data class VzCachePolicy(val hours: Int = 24, val items: Int = 200, val mib: Int = 384)
data class VzCachedMedia(val track: Track, val bytes: Long)

@androidx.annotation.OptIn(UnstableApi::class)
@Singleton
class VzLibraryCache @Inject constructor(@ApplicationContext context: Context) {
    private val store = object : JsonListStore<VzCacheRecord>(context, "vztune_library_cache_index", "entries",
        VzCacheRecord.serializer(), { it.key }) {
        suspend fun touch(record: VzCacheRecord) = edit { current ->
            val previous = current.firstOrNull { it.key == record.key }
            val merged = (record.hashes + previous?.hashes.orEmpty()).distinct().take(32)
            (listOf(record.copy(hashes = merged)) + current.filterNot { it.key == record.key }).take(2400)
        }
    }
    private val prefs = context.getSharedPreferences("vztune_library_cache_policy", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val caches = ConcurrentHashMap<String, SimpleCache>()
    private val active = ConcurrentHashMap<String, String>()
    private val _policy = MutableStateFlow(VzCachePolicy(
        prefs.getInt("hours", 24).takeIf { it in listOf(24, 72, 168) } ?: 24,
        prefs.getInt("items", 200).takeIf { it in listOf(100, 200, 300, 500, 700, 1000) } ?: 200,
        prefs.getInt("mib", 384).takeIf { it in listOf(128, 256, 384) } ?: 384,
    ))
    val policy = _policy.asStateFlow()
    private val _entries = MutableStateFlow<List<VzCachedMedia>>(emptyList())
    val entries = _entries.asStateFlow()

    init {
        scope.launch {
            while (isActive) {
                try { refresh() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                delay(15_000)
            }
        }
    }
    fun bind(bucket: String, cache: SimpleCache) { caches[bucket] = cache }
    fun unpin(bucket: String) { active.remove(bucket) }

    fun observe(bucket: String, track: Track, urls: List<String>) {
        if (urls.isEmpty()) return
        val stored = StoredTrack.from(track)
        val key = "$bucket:${stored.key}"
        active[bucket] = key
        scope.launch {
            mutex.withLock {
                store.touch(VzCacheRecord(stored, bucket, urls.map(::hash), System.currentTimeMillis()))
            }
        }
    }

    fun setPolicy(value: VzCachePolicy) {
        if (value.hours !in listOf(24, 72, 168) || value.items !in listOf(100, 200, 300, 500, 700, 1000) || value.mib !in listOf(128, 256, 384)) return
        _policy.value = value
        prefs.edit().putInt("hours", value.hours).putInt("items", value.items).putInt("mib", value.mib).apply()
        scope.launch { refresh() }
    }

    private suspend fun refresh() = mutex.withLock {
        val limits = policy.value
        val records = store.items.first()
        val now = System.currentTimeMillis()
        val snapshots = caches.entries.associate { (bucket, cache) -> bucket to cache.keys.associateBy(::hash) }
        var used = 0L
        var count = 0
        val visible = mutableListOf<VzCachedMedia>()
        for (record in records) {
            val cache = caches[record.bucket] ?: continue
            val keys = record.hashes.mapNotNull { snapshots[record.bucket]?.get(it) }
            val size = keys.sumOf { key -> cache.getCachedSpans(key).sumOf { it.length } }
            val pinned = active[record.bucket] == record.key
            val stale = now - record.touched >= limits.hours * 3_600_000L
            val over = count >= limits.items || used + size > limits.mib * 1_048_576L
            if (!pinned && (stale || (size > 0 && over))) {
                keys.forEach { key -> cache.removeResource(key) }
                store.remove(record.key)
            } else if (size > 0) {
                count++
                used += size
                record.track.toTrack()?.let { visible.add(VzCachedMedia(it, size)) }
            }
        }
        _entries.value = visible
    }

    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}
