#!/usr/bin/env python3
"""Apply VzTune Feed v1: Feed tab, morphing AppBottomBar, anti-repeat seen store, interest profile, and batch prefetching."""

from pathlib import Path
import sys

ROOT_MARKER = Path("app/src/main/kotlin/com/vztechcore/vztune")

SEEN_STORE_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/SeenShortsStore.kt")
INTEREST_STORE_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/ShortInterestStore.kt")
FEED_SCREEN_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/feed/FeedScreen.kt")

APP_TAB_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppTab.kt")
ROUTES_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/Routes.kt")
NAV_EXT_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/NavExtensions.kt")
NAV_TRANS_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/NavTransitions.kt")
BOTTOM_BAR_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/layout/AppBottomBar.kt")
PLAYBACK_CHROME_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt")
APP_NAV_HOST_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt")

SEEN_STORE_CONTENT = '''/*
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
    private val file by lazy { File(context.filesDir, FILE_NAME) }
    private val orderedIds = LinkedHashSet<String>()
    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (loaded) return@synchronized
            loaded = true
            runCatching {
                if (!file.exists()) return@runCatching
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotEmpty()) orderedIds.add(id)
                }
                trimLocked()
            }
        }
    }

    fun hasSeen(videoId: String): Boolean = synchronized(lock) {
        videoId in orderedIds
    }

    fun filterUnseen(tracks: List<Track>): List<Track> = synchronized(lock) {
        tracks.filter { it.id.isNotBlank() && it.id !in orderedIds }
    }

    suspend fun markSeen(videoId: String) {
        if (videoId.isBlank()) return
        val snapshot = synchronized(lock) {
            orderedIds.remove(videoId)
            orderedIds.add(videoId)
            trimLocked()
            ArrayList(orderedIds)
        }
        withContext(Dispatchers.IO) { persist(snapshot) }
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

    private fun persist(ids: List<String>) {
        synchronized(lock) {
            runCatching {
                val arr = JSONArray()
                ids.forEach { arr.put(it) }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(arr.toString())
                if (!tmp.renameTo(file)) {
                    file.writeText(arr.toString())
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
'''

INTEREST_STORE_CONTENT = '''/*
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
    private val file by lazy { File(context.filesDir, FILE_NAME) }
    private val topicWeights = mutableMapOf<String, Double>()
    private val channelWeights = mutableMapOf<String, Double>()
    private var lastDecayMs = 0L
    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (loaded) return@synchronized
            loaded = true
            runCatching {
                if (!file.exists()) {
                    lastDecayMs = System.currentTimeMillis()
                    return@runCatching
                }
                val root = JSONObject(file.readText())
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
    }

    suspend fun recordSignal(track: Track, signal: ShortSignal) {
        val topics = extractTopics(track.title)
        val channel = track.artist.trim().lowercase()
        val payload = synchronized(lock) {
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
        withContext(Dispatchers.IO) { persist(payload) }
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

    private fun persist(payload: String) {
        synchronized(lock) {
            runCatching {
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(payload)
                if (!tmp.renameTo(file)) {
                    file.writeText(payload)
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
        val HASHTAG_REGEX = Regex("#([\\\\p{L}\\\\p{N}_]+)")
        val NON_WORD_REGEX = Regex("[^\\\\p{L}\\\\p{N}]+")
        val STOP_WORDS = setOf(
            "para", "como", "mais", "isso", "esse", "essa", "voce", "você", "muito",
            "sobre", "com", "sem", "that", "this", "with", "from", "your", "when",
            "what", "shorts", "short", "viral", "video", "vídeo", "official", "oficial",
        )
    }
}
'''

FEED_SCREEN_CONTENT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.feed

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.store.FollowedArtistsStore
import com.vztechcore.vztune.data.prefs.store.SearchHistoryStore
import com.vztechcore.vztune.data.prefs.store.SeenShortsStore
import com.vztechcore.vztune.data.prefs.store.ShortInterestStore
import com.vztechcore.vztune.data.prefs.store.ShortSignal
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.player.Play
import com.vztechcore.vztune.ui.icons.player.VolumeMute
import com.vztechcore.vztune.ui.icons.player.VolumeUp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

data class FeedUiState(
    val items: List<Track> = emptyList(),
    val isLoading: Boolean = true,
    val isFetchingMore: Boolean = false,
    val likedIds: Set<String> = emptySet(),
    val isMuted: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val seenShortsStore: SeenShortsStore,
    private val interestStore: ShortInterestStore,
    private val followedArtistsStore: FollowedArtistsStore,
    private val searchHistoryStore: SearchHistoryStore,
    private val playerController: PlayerController,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedUiState())
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    private val sessionIds = LinkedHashSet<String>()
    private val exhaustedQueries = mutableSetOf<String>()
    private val loadedQueryPages = mutableMapOf<String, Int>()
    private var exploreCursor = Random.nextInt(EXPLORE_SEEDS.size)

    init {
        viewModelScope.launch {
            seenShortsStore.ensureLoaded()
            interestStore.ensureLoaded()
            loadNextBatch(initial = true)
        }
    }

    fun pauseBackgroundMusic() {
        playerController.pause()
    }

    fun onPageVisible(index: Int) {
        val items = _state.value.items
        val track = items.getOrNull(index) ?: return
        viewModelScope.launch { seenShortsStore.markSeen(track.id) }
        if (items.size - index <= PREFETCH_THRESHOLD) {
            loadNextBatch(initial = false)
        }
    }

    fun onSignal(track: Track, signal: ShortSignal) {
        viewModelScope.launch {
            interestStore.recordSignal(track, signal)
        }
    }

    fun toggleLike(track: Track) {
        val currentlyLiked = track.id in _state.value.likedIds
        _state.update { state ->
            val updated = if (currentlyLiked) state.likedIds - track.id else state.likedIds + track.id
            state.copy(likedIds = updated)
        }
        if (!currentlyLiked) {
            onSignal(track, ShortSignal.LIKED)
        }
    }

    fun toggleMute() {
        _state.update { it.copy(isMuted = !it.isMuted) }
    }

    fun retry() {
        loadNextBatch(initial = _state.value.items.isEmpty())
    }

    suspend fun resolvePlayableUrl(videoId: String): String? {
        val fast = runCatching { youTubeRepository.getShortStreamsFast(videoId) }.getOrDefault(emptyList())
        val bestStream = fast.firstOrNull { !it.isVideoOnly && it.url.isNotBlank() }
            ?: fast.firstOrNull { it.url.isNotBlank() }
        if (bestStream != null) return bestStream.url
        return runCatching {
            youTubeRepository.getStreamUrl(videoId = videoId)
        }.getOrNull()
    }

    private fun loadNextBatch(initial: Boolean) {
        val current = _state.value
        if (current.isFetchingMore) return
        if (!initial && current.items.isNotEmpty() && !current.isLoading && current.isFetchingMore) return

        _state.update {
            it.copy(
                isLoading = initial && it.items.isEmpty(),
                isFetchingMore = !initial,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            val queries = buildBatchQueries()
            val fetched = coroutineScope {
                queries.map { (bucket, query) ->
                    async { bucket to fetchShortsForQuery(query) }
                }.awaitAll()
            }

            val byBucket = mutableMapOf<FeedBucket, MutableList<Track>>()
            FeedBucket.entries.forEach { byBucket[it] = mutableListOf() }

            for ((bucket, tracks) in fetched) {
                for (t in tracks) {
                    if (t.id.isBlank() || t.id in sessionIds || seenShortsStore.hasSeen(t.id)) continue
                    byBucket[bucket]?.add(t)
                }
            }

            // Mix ratios: 30% Explore/Novelty, 30% Topics, 25% Channels, 15% Related
            val mixed = mixWithDiversity(
                explore = byBucket[FeedBucket.EXPLORE].orEmpty().shuffled(),
                topics = byBucket[FeedBucket.TOPICS].orEmpty().shuffled(),
                channels = byBucket[FeedBucket.CHANNELS].orEmpty().shuffled(),
                related = byBucket[FeedBucket.RELATED].orEmpty().shuffled(),
            )

            mixed.forEach { sessionIds.add(it.id) }

            _state.update { state ->
                val newList = state.items + mixed
                state.copy(
                    items = newList,
                    isLoading = false,
                    isFetchingMore = false,
                    errorMessage = if (newList.isEmpty()) "Não foi possível carregar o Feed agora." else null,
                )
            }
        }
    }

    private suspend fun buildBatchQueries(): List<Pair<FeedBucket, String>> {
        val result = mutableListOf<Pair<FeedBucket, String>>()

        // Strong exploration/novelty presence (~30% of every batch)
        repeat(2) {
            result += FeedBucket.EXPLORE to nextExploreSeed()
        }

        val topTopics = interestStore.topTopics(limit = 6)
            .filter { it !in exhaustedQueries }
        if (topTopics.isNotEmpty()) {
            topTopics.shuffled().take(2).forEach { topic ->
                result += FeedBucket.TOPICS to "#$topic shorts"
            }
        } else {
            result += FeedBucket.EXPLORE to nextExploreSeed()
        }

        val followedNames = runCatching { followedArtistsStore.items.first().map { it.name } }
            .getOrDefault(emptyList())
        val channelSeeds = (interestStore.topChannels(limit = 4) + followedNames)
            .filter { it.isNotBlank() && it !in exhaustedQueries }
            .distinct()
        if (channelSeeds.isNotEmpty()) {
            channelSeeds.shuffled().take(2).forEach { ch ->
                result += FeedBucket.CHANNELS to "$ch shorts"
            }
        } else {
            result += FeedBucket.EXPLORE to nextExploreSeed()
        }

        val recentQueries = runCatching { searchHistoryStore.history.first() }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() && it !in exhaustedQueries }
        if (recentQueries.isNotEmpty()) {
            result += FeedBucket.RELATED to "${recentQueries.random()} shorts"
        } else {
            result += FeedBucket.EXPLORE to nextExploreSeed()
        }

        return result.distinctBy { it.second.lowercase() }
    }

    private suspend fun fetchShortsForQuery(query: String): List<Track> {
        val key = "feed-v1:${query.lowercase()}"
        val pageIndex = loadedQueryPages[key] ?: 0
        val res = runCatching {
            youTubeRepository.searchShorts(
                query = query,
                loadMore = pageIndex > 0,
                pageSize = 30,
                searchId = key,
            )
        }.getOrNull() ?: return emptyList()

        loadedQueryPages[key] = pageIndex + 1
        if (!res.hasMore && res.items.isEmpty()) {
            exhaustedQueries.add(query)
        }
        return res.items.map { it.track }
    }

    private fun mixWithDiversity(
        explore: List<Track>,
        topics: List<Track>,
        channels: List<Track>,
        related: List<Track>,
    ): List<Track> {
        val pattern = listOf(
            FeedBucket.EXPLORE,
            FeedBucket.TOPICS,
            FeedBucket.CHANNELS,
            FeedBucket.EXPLORE,
            FeedBucket.TOPICS,
            FeedBucket.RELATED,
            FeedBucket.EXPLORE,
            FeedBucket.CHANNELS,
            FeedBucket.TOPICS,
            FeedBucket.RELATED,
        )
        val queues = mapOf(
            FeedBucket.EXPLORE to ArrayDeque(explore),
            FeedBucket.TOPICS to ArrayDeque(topics),
            FeedBucket.CHANNELS to ArrayDeque(channels),
            FeedBucket.RELATED to ArrayDeque(related),
        )
        val output = mutableListOf<Track>()
        val seenHere = mutableSetOf<String>()
        val recentChannels = ArrayDeque<String>()

        var idx = 0
        while (queues.values.any { it.isNotEmpty() } && output.size < MAX_BATCH_SIZE) {
            val preferred = pattern[idx % pattern.size]
            idx++
            val candidate = pickNext(queues[preferred]!!, seenHere, recentChannels)
                ?: queues.values.firstNotNullOfOrNull { q -> pickNext(q, seenHere, recentChannels) }
                ?: queues.values.firstOrNull { it.isNotEmpty() }?.removeFirstOrNull()
                ?: break

            if (seenHere.add(candidate.id)) {
                output.add(candidate)
                val ch = candidate.artist.trim().lowercase()
                if (ch.isNotBlank()) {
                    recentChannels.addLast(ch)
                    if (recentChannels.size > 3) recentChannels.removeFirst()
                }
            }
        }
        return output
    }

    private fun pickNext(
        queue: ArrayDeque<Track>,
        seenHere: Set<String>,
        recentChannels: ArrayDeque<String>,
    ): Track? {
        val iterator = queue.iterator()
        while (iterator.hasNext()) {
            val t = iterator.next()
            if (t.id in seenHere) {
                iterator.remove()
                continue
            }
            val ch = t.artist.trim().lowercase()
            if (ch.isBlank() || ch !in recentChannels) {
                iterator.remove()
                return t
            }
        }
        return null
    }

    private fun nextExploreSeed(): String {
        val seed = EXPLORE_SEEDS[exploreCursor % EXPLORE_SEEDS.size]
        exploreCursor++
        return seed
    }

    private enum class FeedBucket { EXPLORE, TOPICS, CHANNELS, RELATED }

    private companion object {
        const val PREFETCH_THRESHOLD = 8
        const val MAX_BATCH_SIZE = 32
        val EXPLORE_SEEDS = listOf(
            "viral shorts brasil",
            "engraçado shorts",
            "curiosidades shorts",
            "tecnologia shorts",
            "musica shorts brasil",
            "gaming shorts brasil",
            "esportes shorts",
            "receitas rapidas shorts",
            "ciência shorts",
            "dicas celular shorts",
            "filmes series shorts",
            "viagem shorts brasil",
            "carros shorts",
            "fitness shorts",
        )
    }
}

@Composable
fun FeedScreen(
    modifier: Modifier = Modifier,
    viewModel: FeedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.pauseBackgroundMusic()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            state.isLoading && state.items.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("Carregando Feed...", color = Color.White.copy(alpha = 0.75f))
                }
            }
            state.items.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.errorMessage ?: "Nenhum Short encontrado agora.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = viewModel::retry) {
                        Text("Tentar novamente", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                val pagerState = rememberPagerState(pageCount = { state.items.size })

                LaunchedEffect(pagerState.currentPage, state.items.size) {
                    viewModel.onPageVisible(pagerState.currentPage)
                }

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(bottom = 56.dp),
                ) { page ->
                    val track = state.items[page]
                    val isActive = pagerState.currentPage == page
                    FeedShortPage(
                        track = track,
                        isActive = isActive,
                        isLiked = track.id in state.likedIds,
                        isMuted = state.isMuted,
                        onResolveUrl = { viewModel.resolvePlayableUrl(track.id) },
                        onToggleLike = { viewModel.toggleLike(track) },
                        onToggleMute = viewModel::toggleMute,
                        onSignal = { viewModel.onSignal(track, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedShortPage(
    track: Track,
    isActive: Boolean,
    isLiked: Boolean,
    isMuted: Boolean,
    onResolveUrl: suspend () -> String?,
    onToggleLike: () -> Unit,
    onToggleMute: () -> Unit,
    onSignal: (ShortSignal) -> Unit,
) {
    val context = LocalContext.current
    var streamUrl by remember(track.id) { mutableStateOf<String?>(null) }
    var isPausedByUser by remember(track.id) { mutableStateOf(false) }
    var isBuffering by remember(track.id) { mutableStateOf(true) }
    var reportedHalf by remember(track.id) { mutableStateOf(false) }
    var reportedCompleted by remember(track.id) { mutableStateOf(false) }
    var reportedRewatch by remember(track.id) { mutableStateOf(false) }

    val exoPlayer = remember(track.id) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }

    DisposableEffect(track.id) {
        val enteredAtMs = System.currentTimeMillis()
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val watchedMs = System.currentTimeMillis() - enteredAtMs
            if (isActive && watchedMs < 2_000L && !reportedHalf) {
                onSignal(ShortSignal.SKIP_FAST)
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(track.id, isActive) {
        if (!isActive) {
            exoPlayer.playWhenReady = false
            return@LaunchedEffect
        }
        if (streamUrl == null) {
            isBuffering = true
            val resolved = onResolveUrl()
            streamUrl = resolved
            if (!resolved.isNullOrBlank()) {
                exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(resolved)))
                exoPlayer.prepare()
            } else {
                isBuffering = false
            }
        }
        exoPlayer.volume = if (isMuted) 0f else 1f
        exoPlayer.playWhenReady = !isPausedByUser
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(isPausedByUser, isActive) {
        exoPlayer.playWhenReady = isActive && !isPausedByUser
    }

    LaunchedEffect(isActive, track.id) {
        if (!isActive) return@LaunchedEffect
        var lastPos = 0L
        while (true) {
            delay(500L)
            val dur = exoPlayer.duration
            val pos = exoPlayer.currentPosition
            if (dur > 0L) {
                if (!reportedHalf && pos >= dur * 0.5) {
                    reportedHalf = true
                    onSignal(ShortSignal.HALF_WATCH)
                }
                if (!reportedCompleted && pos >= dur * 0.92) {
                    reportedCompleted = true
                    onSignal(ShortSignal.COMPLETED)
                }
                if (reportedCompleted && !reportedRewatch && lastPos > dur * 0.7 && pos < dur * 0.2) {
                    reportedRewatch = true
                    onSignal(ShortSignal.REWATCHED)
                }
            }
            lastPos = pos
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            ) { isPausedByUser = !isPausedByUser },
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (!streamUrl.isNullOrBlank()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        player = exoPlayer
                    }
                },
                update = { it.player = exoPlayer },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isBuffering && isActive && !isPausedByUser) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.85f),
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp),
            )
        }

        if (isPausedByUser) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(VzIcons.Play, "Retomar", tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(180.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                    )
                ),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(
                    onClick = onToggleLike,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.4f)),
                ) {
                    Icon(
                        imageVector = if (isLiked) VzIcons.FavoriteFilled else VzIcons.FavoriteOutline,
                        contentDescription = if (isLiked) "Descurtir" else "Curtir",
                        tint = if (isLiked) Color(0xFFFF4D6D) else Color.White,
                    )
                }
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.4f)),
                ) {
                    Icon(
                        imageVector = if (isMuted) VzIcons.VolumeMute else VzIcons.VolumeUp,
                        contentDescription = if (isMuted) "Ativar som" else "Silenciar",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}
'''

PATCHES = [
    # 1. AppTab.kt - replace Analytics with Feed using existing PlayCircleFilled temporary icon
    (
        APP_TAB_PATH,
        "import com.vztechcore.vztune.ui.icons.navigation.Insights\n",
        "import com.vztechcore.vztune.ui.icons.player.PlayCircleFilled\n",
        "import com.vztechcore.vztune.ui.icons.player.PlayCircleFilled",
    ),
    (
        APP_TAB_PATH,
        '    ANALYTICS("Analytics", VzIcons.Insights, VzIcons.Insights),',
        '    FEED("Feed", VzIcons.PlayCircleFilled, VzIcons.PlayCircleFilled),',
        'FEED("Feed", VzIcons.PlayCircleFilled',
    ),
    # 2. Routes.kt - replace Analytics route with Feed
    (
        ROUTES_PATH,
        "    @Serializable data object Analytics",
        "    @Serializable data object Feed",
        "@Serializable data object Feed",
    ),
    # 3. NavExtensions.kt - map AppTab.FEED -> Routes.Feed
    (
        NAV_EXT_PATH,
        "        AppTab.ANALYTICS -> Routes.Analytics",
        "        AppTab.FEED -> Routes.Feed",
        "AppTab.FEED -> Routes.Feed",
    ),
    # 4. NavTransitions.kt - tabIndex for Routes.Feed
    (
        NAV_TRANS_PATH,
        " * - Abas (Home, Analytics, Library, Search): a direção segue a ordem das abas.",
        " * - Abas (Home, Feed, Library, Search): a direção segue a ordem das abas.",
        "Abas (Home, Feed, Library, Search)",
    ),
    (
        NAV_TRANS_PATH,
        "    hasRoute<Routes.Analytics>() -> 1",
        "    hasRoute<Routes.Feed>() -> 1",
        "hasRoute<Routes.Feed>() -> 1",
    ),
    # 5. AppBottomBar.kt - add morphing docked mode animation (floating pill <-> normal docked bar)
    (
        BOTTOM_BAR_PATH,
        "import androidx.compose.animation.core.Spring\nimport androidx.compose.animation.core.animateFloatAsState\nimport androidx.compose.animation.core.spring",
        "import androidx.compose.animation.animateColorAsState\nimport androidx.compose.animation.core.Spring\nimport androidx.compose.animation.core.animateDpAsState\nimport androidx.compose.animation.core.animateFloatAsState\nimport androidx.compose.animation.core.spring",
        "import androidx.compose.animation.core.animateDpAsState",
    ),
    (
        BOTTOM_BAR_PATH,
        """@Composable
fun AppBottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glassShape = RoundedCornerShape(50)
    val tabs = AppTab.entries
    val currentOnSelect by rememberUpdatedState(onSelect)

    var hoveredTab by remember { mutableStateOf<AppTab?>(null) }
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .padding(top = 4.dp, bottom = 16.dp)
            .height(64.dp),
    ) {
        // Glass background — stays fixed, never overflows
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(glassShape)
                .background(BarFill)
                .border(BorderStroke(1.dp, BarBorder), glassShape),
        )""",
        """@Composable
fun AppBottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    docked: Boolean = false,
) {
    val barSpring = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val floatSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val horizontalPad by animateDpAsState(if (docked) 0.dp else 24.dp, barSpring, label = "barPadH")
    val topPad by animateDpAsState(if (docked) 0.dp else 4.dp, barSpring, label = "barPadTop")
    val bottomPad by animateDpAsState(if (docked) 0.dp else 16.dp, barSpring, label = "barPadBottom")
    val barHeight by animateDpAsState(if (docked) 56.dp else 64.dp, barSpring, label = "barHeight")
    val cornerRadius by animateDpAsState(if (docked) 0.dp else 32.dp, barSpring, label = "barCorner")
    val bgColor by animateColorAsState(
        targetValue = if (docked) Color.Black.copy(alpha = 0.96f) else BarFill,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "barBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (docked) Color.White.copy(alpha = 0.0f) else BarBorder,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "barBorder",
    )
    val iconDropY by animateFloatAsState(if (docked) 4f else 0f, floatSpring, label = "iconDropY")
    val barShape = RoundedCornerShape(cornerRadius)
    val pillShape = RoundedCornerShape(50)
    val tabs = AppTab.entries
    val currentOnSelect by rememberUpdatedState(onSelect)

    var hoveredTab by remember { mutableStateOf<AppTab?>(null) }
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .padding(horizontal = horizontalPad)
            .padding(top = topPad, bottom = bottomPad)
            .height(barHeight),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(barShape)
                .background(bgColor)
                .border(BorderStroke(1.dp, borderColor), barShape),
        )
        if (docked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxSize()
                    .padding(bottom = 55.dp)
                    .background(Color.White.copy(alpha = 0.12f)),
            )
        }""",
        "docked: Boolean = false,",
    ),
    (
        BOTTOM_BAR_PATH,
        """                    // Static marker — never grows
                    if (isHighlighted) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(glassShape)
                                .background(SelectedFill),
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (isHighlighted) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )""",
        """                    if (isHighlighted && !docked) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(pillShape)
                                .background(SelectedFill),
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            translationY = iconDropY * density
                        },
                    ) {
                        Icon(
                            imageVector = if (isHighlighted) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier
                                .size(if (docked) 22.dp else 24.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )""",
        "translationY = iconDropY * density",
    ),
    # 6. PlaybackChrome.kt - support docked AppBottomBar on Feed tab without MiniPlayerBar
    (
        PLAYBACK_CHROME_PATH,
        "    isShortsScreen: Boolean = false,\n",
        "    isShortsScreen: Boolean = false,\n    isFeedScreen: Boolean = false,\n",
        "isFeedScreen: Boolean = false,",
    ),
    (
        PLAYBACK_CHROME_PATH,
        """        DownloadStartedBanner(
            track = bannerTrack,
            onDismiss = onDismissBanner,
            onViewClick = onViewDownloadsClick,
        )
        if (!isTrackInfoScreen) {""",
        """        if (isFeedScreen) {
            AppBottomBar(
                selected = currentTab,
                onSelect = { navController.navigateToTab(it) },
                docked = true,
            )
            return@Column
        }
        DownloadStartedBanner(
            track = bannerTrack,
            onDismiss = onDismissBanner,
            onViewClick = onViewDownloadsClick,
        )
        if (!isTrackInfoScreen) {""",
        "return@Column",
    ),
    # 7. AppNavHost.kt - swap Analytics -> Feed and pass isFeedScreen
    (
        APP_NAV_HOST_PATH,
        """        backStackEntry?.destination?.hasRoute<Routes.Search>() == true -> AppTab.SEARCH
        backStackEntry?.destination?.hasRoute<Routes.Analytics>() == true -> AppTab.ANALYTICS""",
        """        backStackEntry?.destination?.hasRoute<Routes.Search>() == true -> AppTab.SEARCH
        backStackEntry?.destination?.hasRoute<Routes.Feed>() == true -> AppTab.FEED""",
        "\n        backStackEntry?.destination?.hasRoute<Routes.Feed>() == true -> AppTab.FEED",
    ),
    (
        APP_NAV_HOST_PATH,
        """            backStackEntry?.destination?.hasRoute<Routes.Search>() == true -> AppTab.SEARCH
            backStackEntry?.destination?.hasRoute<Routes.Analytics>() == true -> AppTab.ANALYTICS""",
        """            backStackEntry?.destination?.hasRoute<Routes.Search>() == true -> AppTab.SEARCH
            backStackEntry?.destination?.hasRoute<Routes.Feed>() == true -> AppTab.FEED""",
        "            backStackEntry?.destination?.hasRoute<Routes.Feed>() == true -> AppTab.FEED",
    ),
    (
        APP_NAV_HOST_PATH,
        "    val isShortsScreen = backStackEntry?.destination?.hasRoute<Routes.Shorts>() == true",
        "    val isShortsScreen = backStackEntry?.destination?.hasRoute<Routes.Shorts>() == true\n    val isFeedScreen = backStackEntry?.destination?.hasRoute<Routes.Feed>() == true",
        "val isFeedScreen = backStackEntry?.destination?.hasRoute<Routes.Feed>() == true",
    ),
    (
        APP_NAV_HOST_PATH,
        """                composable<Routes.Analytics> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.ANALYTICS)) {
                        Placeholder("Analytics — coming soon")
                    }
                }""",
        """                composable<Routes.Feed> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.FEED)) {
                        com.vztechcore.vztune.ui.screens.feed.FeedScreen()
                    }
                }""",
        "composable<Routes.Feed>",
    ),
    (
        APP_NAV_HOST_PATH,
        "isShortsScreen = isShortsScreen,\n",
        "isShortsScreen = isShortsScreen,\n                isFeedScreen = isFeedScreen,\n",
        "isFeedScreen = isFeedScreen,",
    ),
]


def main() -> int:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path.cwd().resolve()
    if not (root / ROOT_MARKER).is_dir():
        print(f"ERROR: Could not find VzTune root at {root} (missing {ROOT_MARKER}).", file=sys.stderr)
        return 1

    staged: dict[Path, str] = {}
    status_lines: list[str] = []

    for rel, content in [
        (SEEN_STORE_PATH, SEEN_STORE_CONTENT),
        (INTEREST_STORE_PATH, INTEREST_STORE_CONTENT),
        (FEED_SCREEN_PATH, FEED_SCREEN_CONTENT),
    ]:
        abs_path = root / rel
        if abs_path.exists() and abs_path.read_text(encoding="utf-8") == content:
            status_lines.append(f"SKIP (already up to date): {rel}")
        else:
            staged[abs_path] = content
            status_lines.append(f"CREATE: {rel}")

    file_cache: dict[Path, str] = {}
    for rel_path, old, new, already_marker in PATCHES:
        abs_path = root / rel_path
        if not abs_path.is_file():
            print(f"ERROR: Missing expected file: {abs_path}", file=sys.stderr)
            return 1
        if abs_path not in file_cache:
            file_cache[abs_path] = abs_path.read_text(encoding="utf-8")

        content = file_cache[abs_path]
        if already_marker in content:
            status_lines.append(f"SKIP (already patched): {rel_path} [{already_marker}]")
            continue

        count = content.count(old)
        if count != 1:
            print(
                f"ERROR: Expected 1 match for anchor in {rel_path} (marker: {already_marker}), found {count}.",
                file=sys.stderr,
            )
            return 1

        file_cache[abs_path] = content.replace(old, new, 1)
        staged[abs_path] = file_cache[abs_path]
        status_lines.append(f"PATCH: {rel_path} [{already_marker}]")

    for path, content in staged.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")

    for line in status_lines:
        print(line)
    print(f"Done. Wrote {len(staged)} file(s).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())