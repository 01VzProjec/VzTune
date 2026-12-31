/*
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
import com.vztechcore.vztune.ui.icons.AppIcons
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
        val bestStream = fast.firstOrNull { it.audioUrl.isNullOrBlank() && it.url.isNotBlank() }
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
                Icon(AppIcons.Play, "Retomar", tint = Color.White, modifier = Modifier.size(34.dp))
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
                        imageVector = if (isLiked) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,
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
                        imageVector = if (isMuted) AppIcons.VolumeMute else AppIcons.VolumeUp,
                        contentDescription = if (isMuted) "Ativar som" else "Silenciar",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}
