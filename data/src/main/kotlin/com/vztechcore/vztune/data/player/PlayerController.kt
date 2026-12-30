/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.player

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.player.PlaybackState
import com.vztechcore.vztune.data.music.MusicRepository
import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@UnstableApi
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val downloadedTracksStore: DownloadedTracksStore,
    private val libraryCache: com.vztechcore.vztune.data.prefs.store.VzLibraryCache,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val mediaCache: SimpleCache by lazy {
        SimpleCache(
            File(context.cacheDir, "vztune_media"),
            LeastRecentlyUsedCacheEvictor(CACHE_SIZE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    val player: ExoPlayer = run {
        libraryCache.bind("main", mediaCache)
        val dataSourceFactory = CacheDataSource.Factory()
            .setCache(mediaCache)
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(context).setDataSourceFactory(dataSourceFactory)
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            watchdogJob?.cancel()
                            val d = duration.coerceAtLeast(0L)
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    durationMs = d,
                                    hasFailed = false,
                                    canRetry = false,
                                    retryAttempt = 0,
                                    error = null,
                                )
                            }
                        }
                        if (playbackState == Player.STATE_ENDED) {
                            playNext(auto = true)
                        }
                        Log.d(TAG, "state=$playbackState")
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "error=${error.errorCodeName}: ${error.message}", error)
                        if (isResolvingAttempt && activeTrack != null && !isPlayingLocalFile) {
                            advanceOrFail(activeGeneration, activeTrack!!, activeAttempt, activeIndex)
                        } else {
                            watchdogJob?.cancel()
                            _state.update {
                                it.copy(
                                    isPlaying = false,
                                    isLoading = false,
                                    error = "${error.errorCodeName}: ${error.message}",
                                )
                            }
                        }
                    }
                })
            }
    }

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var watchdogJob: Job? = null
    private var preloadJob: Job? = null

    private var queue: List<Track> = emptyList()
    private var currentIndex: Int = -1
    // FIX 3 - Rádio infinito: seed original + ids já tocados. Quando a fila está
    // acabando, busca o próximo lote e anexa (nunca termina).
    private var radioSeed: Track? = null
    private var radioPlayedIds: MutableSet<String> = mutableSetOf()
    private var isExtendingRadio = false
    private var preloadedUrl: String? = null
    private var preloadedIndex: Int = -1

    private var activeGeneration = 0L
    private var failureSequence = 0L
    private var activeTrack: Track? = null
    private var activeAttempt = 0
    private var activeIndex = -1
    private var isResolvingAttempt = false
    private var isPlayingLocalFile = false

    init {
        scope.launch {
            while (true) {
                delay(1000)
                if (player.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition,
                            durationMs = player.duration.coerceAtLeast(0L)
                        )
                    }
                    maybePreloadNext()
                }
            }
        }
    }

    /**
     * FIX 3: inicia o rádio a partir de [seed] com o 1º lote já buscado.
     * A fila cresce sozinha via maybeExtendRadio() / playNext(auto=true).
     */
    fun startRadio(seed: Track, firstBatch: List<Track>) {
        val batch = if (firstBatch.isEmpty()) listOf(seed) else firstBatch
        playQueue(batch, batch.indexOfFirst { it.id == seed.id && it.source == seed.source }.takeIf { it >= 0 } ?: 0)
        radioSeed = seed
        radioPlayedIds = batch.map { "${it.source}_${it.id}" }.toMutableSet()
        isExtendingRadio = false
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        // Fila normal (playlist/álbum/busca) cancela o rádio.
        radioSeed = null
        radioPlayedIds.clear()
        isExtendingRadio = false
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        queue = tracks
        currentIndex = safeIndex
        preloadedUrl = null
        preloadedIndex = -1
        playAtIndex(safeIndex)
    }

    fun play(track: Track) {
        playQueue(listOf(track), 0)
    }

    fun addToQueueNext(track: Track) {
        if (queue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val mutableQueue = queue.toMutableList()
        val existingIndex = mutableQueue.indexOfFirst { it.id == track.id && it.source == track.source }
        if (existingIndex != -1) {
            mutableQueue.removeAt(existingIndex)
            if (existingIndex <= currentIndex && currentIndex > 0) {
                currentIndex--
            }
        }
        val insertIndex = (currentIndex + 1).coerceIn(0, mutableQueue.size)
        mutableQueue.add(insertIndex, track)
        queue = mutableQueue
        if (preloadedIndex == insertIndex) {
            preloadedIndex = -1
            preloadedUrl = null
        }
        if (currentIndex == -1 && queue.isNotEmpty()) {
            currentIndex = 0
            playAtIndex(0)
        }
    }

    fun addToQueueEnd(track: Track) {
        if (queue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val mutableQueue = queue.toMutableList()
        if (mutableQueue.none { it.id == track.id && it.source == track.source }) {
            mutableQueue.add(track)
            queue = mutableQueue
        }
    }

    fun playNext(auto: Boolean = false) {
        val nextIdx = currentIndex + 1
        if (nextIdx >= queue.size) {
            // Rádio infinito: fila acabou -> busca mais um lote e continua, nunca pausa.
            if (auto && radioSeed != null) {
                maybeExtendRadio { extended ->
                    if (extended) playAtIndex(currentIndex + 1)
                    else {
                        player.pause()
                        _state.update { it.copy(isPlaying = false) }
                    }
                }
                return
            }
            if (auto) {
                player.pause()
                _state.update { it.copy(isPlaying = false) }
            }
            return
        }
        // Rádio: quando faltam 5 pra acabar, já busca o próximo lote em background.
        if (radioSeed != null && queue.size - nextIdx <= 5) {
            maybeExtendRadio {}
        }
        playAtIndex(nextIdx)
    }

    /** Busca o próximo lote do rádio e anexa na fila. Chama [onDone] com true se anexou algo. */
    private fun maybeExtendRadio(onDone: (Boolean) -> Unit) {
        val seed = radioSeed ?: run { onDone(false); return }
        if (isExtendingRadio) { onDone(false); return }
        isExtendingRadio = true
        scope.launch {
            val last = queue.lastOrNull()
            val exclude = radioPlayedIds.toSet()
            val next = runCatching {
                musicRepository.buildRadioContinuation(seed, exclude, last)
            }.getOrDefault(emptyList())
            if (next.isNotEmpty()) {
                val fresh = next.filter { "${it.source}_${it.id}" !in radioPlayedIds }
                if (fresh.isNotEmpty()) {
                    queue = queue + fresh
                    radioPlayedIds += fresh.map { "${it.source}_${it.id}" }
                    isExtendingRadio = false
                    onDone(true)
                    return@launch
                }
            }
            val retry = runCatching {
                musicRepository.buildRadioContinuation(seed, exclude, seed)
            }.getOrDefault(emptyList())
            val freshRetry = retry.filter { "${it.source}_${it.id}" !in radioPlayedIds }
            if (freshRetry.isNotEmpty()) {
                queue = queue + freshRetry
                radioPlayedIds += freshRetry.map { "${it.source}_${it.id}" }
            }
            isExtendingRadio = false
            onDone(freshRetry.isNotEmpty())
        }
    }

    fun playPrevious() {
        if (player.currentPosition > 3000L) {
            player.seekTo(0)
            return
        }
        val prevIdx = currentIndex - 1
        if (prevIdx < 0) {
            player.seekTo(0)
            return
        }
        playAtIndex(prevIdx)
    }

    fun pause() {
        watchdogJob?.cancel()
        isResolvingAttempt = false
        player.pause()
    }

    fun togglePlayPause() {
        if (player.isPlaying) pause() else player.play()
    }

    fun retryCurrent() {
        val idx = currentIndex
        if (idx !in queue.indices) return
        playAtIndex(idx)
    }
    fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    fun release() {
        libraryCache.unpin("main")
        player.release()
        mediaCache.release()
    }

    private fun playAtIndex(idx: Int) {
        if (idx !in queue.indices) {
            _state.update {
                it.copy(isLoading = false, isPlaying = false, error = "Fim da fila.")
            }
            return
        }

        val track = queue[idx]
        val cachedUrl = if (preloadedIndex == idx) preloadedUrl else null
        preloadedUrl = null
        preloadedIndex = -1
        currentIndex = idx

        loadJob?.cancel()
        watchdogJob?.cancel()
        val generation = ++activeGeneration
        activeTrack = track
        activeIndex = idx
        activeAttempt = 0
        isResolvingAttempt = true
        isPlayingLocalFile = false

        _state.update {
            it.copy(
                currentTrack = track,
                isPlaying = false,
                isLoading = true,
                error = null,
                hasFailed = false,
                canRetry = false,
                retryAttempt = 0,
                positionMs = 0L,
                durationMs = 0L,
            )
        }

        loadJob = scope.launch {
            val localFile = downloadedTracksStore.getLocalFile(track)
            if (generation != activeGeneration) return@launch
            if (localFile != null) {
                isPlayingLocalFile = true
                isResolvingAttempt = false
                startPlayback(Uri.fromFile(localFile), track)
                return@launch
            }

            if (!isNetworkAvailable()) {
                failTrack(generation, track)
                return@launch
            }

            startAttempt(generation = generation, track = track, attempt = 1, idx = idx, preloadedFirstUrl = cachedUrl)
        }
    }

    private fun startAttempt(
        generation: Long,
        track: Track,
        attempt: Int,
        idx: Int,
        preloadedFirstUrl: String? = null,
    ) {
        if (generation != activeGeneration) return
        if (attempt > MAX_PLAYBACK_ATTEMPTS) {
            failTrack(generation, track)
            return
        }

        activeAttempt = attempt
        isResolvingAttempt = true
        _state.update { it.copy(isLoading = true, hasFailed = false, canRetry = false, retryAttempt = attempt, error = null) }

        loadJob?.cancel()
        loadJob = scope.launch {
            val url = if (attempt == 1 && !preloadedFirstUrl.isNullOrBlank()) {
                preloadedFirstUrl
            } else {
                musicRepository.getStreamUrlForAttempt(track, attempt)
            }
            if (generation != activeGeneration) return@launch

            val mediaUri = url?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            if (mediaUri == null) {
                advanceOrFail(generation, track, attempt, idx)
                return@launch
            }

            startPlayback(mediaUri, track)
            startWatchdog(generation, track, attempt, idx)
        }
    }

    private fun startPlayback(mediaUri: Uri, track: Track) {
        ensureForegroundService()
        try {
            player.stop()
            player.clearMediaItems()
            if (mediaUri.scheme == "https" || mediaUri.scheme == "http") {
                libraryCache.observe("main", track, listOf(mediaUri.toString()))
            } else {
                libraryCache.unpin("main")
            }
            player.setMediaItem(MediaItem.fromUri(mediaUri))
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            Log.w(TAG, "ExoPlayer prepare failed for ${track.id}: ${e.message}")
            if (isResolvingAttempt && !isPlayingLocalFile) {
                advanceOrFail(activeGeneration, track, activeAttempt, activeIndex)
            } else {
                _state.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    private fun startWatchdog(generation: Long, track: Track, attempt: Int, idx: Int) {
        watchdogJob?.cancel()
        val timeoutMs = when (attempt) {
            1 -> ATTEMPT_1_TIMEOUT_MS
            2 -> ATTEMPT_2_TIMEOUT_MS
            else -> ATTEMPT_3_TIMEOUT_MS
        }
        watchdogJob = scope.launch {
            delay(timeoutMs)
            if (generation != activeGeneration || !isResolvingAttempt) return@launch
            if (player.playbackState == Player.STATE_READY) return@launch
            Log.w(TAG, "Watchdog timeout (${timeoutMs}ms) on attempt $attempt for ${track.id}")
            advanceOrFail(generation, track, attempt, idx)
        }
    }

    private fun advanceOrFail(generation: Long, track: Track, attempt: Int, idx: Int) {
        if (generation != activeGeneration) return
        watchdogJob?.cancel()
        if (attempt < MAX_PLAYBACK_ATTEMPTS) {
            startAttempt(generation = generation, track = track, attempt = attempt + 1, idx = idx)
        } else {
            failTrack(generation, track)
        }
    }

    private fun failTrack(generation: Long, track: Track) {
        if (generation != activeGeneration) return
        watchdogJob?.cancel()
        isResolvingAttempt = false
        runCatching { player.stop() }
        Log.e(TAG, "All $MAX_PLAYBACK_ATTEMPTS attempts failed for ${track.id} '${track.title}' — keeping current track")
        _state.update {
            it.copy(
                currentTrack = track,
                isPlaying = false,
                isLoading = false,
                positionMs = 0L,
                durationMs = 0L,
                hasFailed = true,
                canRetry = true,
                retryAttempt = 0,
                failureId = ++failureSequence,
                error = PLAYBACK_NOT_FOUND_MESSAGE,
            )
        }
    }

    private fun isNetworkAvailable(): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching true
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private fun ensureForegroundService() {
        runCatching {
            val intent = Intent(context, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to start PlaybackService: ${e.message}")
        }
    }

    private fun maybePreloadNext() {
        val duration = player.duration
        if (duration <= 0) return
        val remaining = duration - player.currentPosition
        if (remaining <= 0 || remaining > PRELOAD_WINDOW_MS) return
        val nextIdx = currentIndex + 1
        if (nextIdx >= queue.size) return
        if (preloadedIndex == nextIdx) return

        preloadedIndex = nextIdx
        preloadedUrl = null
        preloadJob?.cancel()
        preloadJob = scope.launch {
            val nextTrack = queue[nextIdx]
            if (downloadedTracksStore.getLocalFile(nextTrack) == null) {
                preloadedUrl = musicRepository.getStreamUrl(nextTrack)
            }
        }
    }

    private companion object {
        const val TAG = "VzTunePlayer"
        const val CACHE_SIZE_BYTES = 200L * 1024 * 1024
        const val PRELOAD_WINDOW_MS = 10_000L
        const val MAX_PLAYBACK_ATTEMPTS = 3
        const val ATTEMPT_1_TIMEOUT_MS = 6_000L
        const val ATTEMPT_2_TIMEOUT_MS = 7_500L
        const val ATTEMPT_3_TIMEOUT_MS = 10_000L
        const val PLAYBACK_NOT_FOUND_MESSAGE = "Não foi encontrado"
    }
}
