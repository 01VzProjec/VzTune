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
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

enum class ShortSignal(val weight: Double) {
    SKIP_FAST(-2.0),
    HALF_WATCH(1.0),
    COMPLETED(3.0),
    REWATCHED(5.0),
    LIKED(8.0),
    FOLLOWED(10.0),
}

@Singleton
class ShortInterestStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val lock = Any()
    private val topicWeights = mutableMapOf<String, Double>()
    private val channelWeights = mutableMapOf<String, Double>()
    private var lastDecayMs = 0L
    private var loadedAccountId: String? = null

    private fun fileFor(accountId: String) = File(context.filesDir, "vztune_short_interest__${accountId}.json")

    private fun ensureLoadedLocked(accountId: String) {
        if (loadedAccountId == accountId) return
        loadedAccountId = accountId
        topicWeights.clear()
        channelWeights.clear()
        lastDecayMs = System.currentTimeMillis()
        runCatching {
            val f = fileFor(accountId)
            if (!f.exists()) return@runCatching
            val root = JSONObject(f.readText())
            lastDecayMs = root.optLong("lastDecayMs", System.currentTimeMillis())
            root.optJSONObject("topics")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    topicWeights[k] = obj.optDouble(k, 0.0)
                }
            }
            root.optJSONObject("channels")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    channelWeights[k] = obj.optDouble(k, 0.0)
                }
            }
            applyDecayLocked(System.currentTimeMillis())
        }
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        val accId = ActiveAccountScope.currentId
        synchronized(lock) { ensureLoadedLocked(accId) }
    }

    suspend fun recordSignal(track: Track, signal: ShortSignal) {
        val accId = ActiveAccountScope.currentId
        val topics = extractTopics(track.title)
        val channel = track.artist.trim().lowercase()
        val payload = synchronized(lock) {
            ensureLoadedLocked(accId)
            applyDecayLocked(System.currentTimeMillis())
            topics.forEach { tag ->
                val updated = (topicWeights[tag] ?: 0.0) + signal.weight
                topicWeights[tag] = updated.coerceIn(-20.0, 120.0)
            }
            if (channel.isNotBlank() && channel != "desconhecido") {
                val updated = (channelWeights[channel] ?: 0.0) + signal.weight
                channelWeights[channel] = updated.coerceIn(-20.0, 120.0)
            }
            pruneLocked(topicWeights, MAX_TOPICS)
            pruneLocked(channelWeights, MAX_CHANNELS)
            serializeLocked()
        }
        withContext(Dispatchers.IO) { persist(fileFor(accId), payload) }
    }

    fun topTopics(limit: Int = 8): List<String> = synchronized(lock) {
        topicWeights.entries
            .filter { it.value > 0.5 }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    fun topChannels(limit: Int = 8): List<String> = synchronized(lock) {
        channelWeights.entries
            .filter { it.value > 0.5 }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    fun score(track: Track): Double = synchronized(lock) {
        val channelKey = track.artist.trim().lowercase()
        val channelScore = channelWeights[channelKey] ?: 0.0
        val topicScore = extractTopics(track.title).sumOf { topicWeights[it] ?: 0.0 }
        channelScore * 1.2 + topicScore
    }

    fun extractTopics(title: String): List<String> {
        val hashtags = HASHTAG_REGEX.findAll(title)
            .map { it.groupValues[1].lowercase() }
            .filter { it.length >= 2 }
            .toList()
        if (hashtags.isNotEmpty()) return hashtags.distinct().take(4)

        return title.lowercase()
            .split(NON_WORD_REGEX)
            .filter { it.length >= 4 && it !in STOP_WORDS }
            .distinct()
            .take(3)
    }

    private fun applyDecayLocked(nowMs: Long) {
        if (lastDecayMs <= 0L) {
            lastDecayMs = nowMs
            return
        }
        val elapsedDays = (nowMs - lastDecayMs).toDouble() / DAY_MS
        if (elapsedDays < 1.0) return
        val factor = DAILY_DECAY.pow(elapsedDays)
        topicWeights.replaceAll { _, v -> v * factor }
        channelWeights.replaceAll { _, v -> v * factor }
        lastDecayMs = nowMs
    }

    private fun pruneLocked(map: MutableMap<String, Double>, maxEntries: Int) {
        if (map.size <= maxEntries) return
        val keep = map.entries
            .sortedByDescending { kotlin.math.abs(it.value) }
            .take(maxEntries)
            .associate { it.key to it.value }
        map.clear()
        map.putAll(keep)
    }

    private fun serializeLocked(): String {
        val root = JSONObject()
        root.put("lastDecayMs", lastDecayMs)
        val tObj = JSONObject()
        topicWeights.forEach { (k, v) -> tObj.put(k, v) }
        val cObj = JSONObject()
        channelWeights.forEach { (k, v) -> cObj.put(k, v) }
        root.put("topics", tObj)
        root.put("channels", cObj)
        return root.toString()
    }

    private fun persist(target: File, payload: String) {
        synchronized(lock) {
            runCatching {
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(payload)
                if (!tmp.renameTo(target)) {
                    target.writeText(payload)
                    tmp.delete()
                }
            }
        }
    }

    private companion object {
        const val FILE_NAME = "vztune_short_interests.json"
        const val DAY_MS = 24.0 * 60 * 60 * 1000.0
        const val DAILY_DECAY = 0.95
        const val MAX_TOPICS = 200
        const val MAX_CHANNELS = 150
        val HASHTAG_REGEX = Regex("#([\\p{L}\\p{N}_]+)")
        val NON_WORD_REGEX = Regex("[^\\p{L}\\p{N}]+")
        val STOP_WORDS = setOf(
            "para", "como", "mais", "isso", "esse", "essa", "voce", "você", "muito",
            "sobre", "com", "sem", "that", "this", "with", "from", "your", "when",
            "what", "shorts", "short", "viral", "video", "vídeo", "official", "oficial",
        )
    }
}
