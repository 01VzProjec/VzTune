#!/usr/bin/env python3
"""Apply centralized 3-attempt same-ID playback recovery (no auto-skip) to VzTune."""

from pathlib import Path
import sys

ROOT_MARKER = Path("app/src/main/kotlin/com/vztechcore/vztune")

PLAYBACK_STATE_PATH = Path("core/src/main/kotlin/com/vztechcore/vztune/core/domain/player/PlaybackState.kt")
INNERTUBE_YT_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/innertube/InnerTubeYouTube.kt")
YOUTUBE_REPO_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt")
MUSIC_REPO_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/music/MusicRepository.kt")
PLAYER_CONTROLLER_PATH = Path("data/src/main/kotlin/com/vztechcore/vztune/data/player/PlayerController.kt")
MINI_PLAYER_VM_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/main/MiniPlayerViewModel.kt")
ERROR_DRAWER_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/player/PlaybackErrorDrawer.kt")
MINI_PLAYER_BAR_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/player/MiniPlayerBar.kt")
PLAYBACK_CHROME_PATH = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt")

ERROR_DRAWER_CONTENT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val PlaybackWarningOrange: Color = Color(0xFFFF8C1A)

@Composable
fun PlaybackErrorDrawer(
    hasFailed: Boolean,
    failureId: Long,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(hasFailed, failureId) {
        if (hasFailed && failureId > 0L) {
            visible = true
            delay(4_500L)
            visible = false
        } else {
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible && hasFailed,
        enter = slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = tween(durationMillis = 240),
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = tween(durationMillis = 200),
        ) + fadeOut(animationSpec = tween(durationMillis = 180)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 6.dp),
    ) {
        val shape = RoundedCornerShape(14.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xFF1E1914).copy(alpha = 0.96f))
                .border(1.dp, PlaybackWarningOrange.copy(alpha = 0.55f), shape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(48.dp)
                    .background(PlaybackWarningOrange),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    StarAlertIcon(size = 20.dp, color = PlaybackWarningOrange)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Não foi encontrado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                TextButton(
                    onClick = {
                        visible = false
                        onRetryClick()
                    },
                ) {
                    Text(
                        text = "Tentar novamente",
                        style = MaterialTheme.typography.labelLarge,
                        color = PlaybackWarningOrange,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun StarAlertIcon(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = PlaybackWarningOrange,
) {
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension * 0.48f
        val innerR = this.size.minDimension * 0.30f
        val points = 8
        val path = Path()
        for (i in 0 until points * 2) {
            val angle = (i * PI / points) - (PI / 2.0)
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path = path, color = color)

        val strokeWidth = (this.size.minDimension * 0.11f).coerceAtLeast(2f)
        drawLine(
            color = Color(0xFF1A1410),
            start = Offset(cx, cy - outerR * 0.34f),
            end = Offset(cx, cy + outerR * 0.10f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color(0xFF1A1410),
            radius = strokeWidth * 0.58f,
            center = Offset(cx, cy + outerR * 0.34f),
        )
    }
}
'''

PATCHES = [
    # 1. PlaybackState.kt - add non-breaking failure/retry state fields
    (
        PLAYBACK_STATE_PATH,
        "    val shuffleEnabled: Boolean = false,\n)",
        "    val shuffleEnabled: Boolean = false,\n    val hasFailed: Boolean = false,\n    val canRetry: Boolean = false,\n    val retryAttempt: Int = 0,\n    val failureId: Long = 0L,\n)",
        "val failureId: Long = 0L",
    ),
    # 2. InnerTubeYouTube.kt - expose WEB-only and fallback-only player lookups
    (
        INNERTUBE_YT_PATH,
        "        // Return best we have, or throw if nothing playable\n        webResult ?: embeddedResult ?: visionResult ?: throw Exception(\"Not playable\")\n    }\n",
        """        // Return best we have, or throw if nothing playable
        webResult ?: embeddedResult ?: visionResult ?: throw Exception("Not playable")
    }

    /** Attempt 1 helper: query only the WEB InnerTube client for the exact video ID. */
    fun playerWeb(videoId: String): JSONObject = playerWithClient(videoId, WEB)

    /** Attempt 3 helper: query fallback clients (WEB_EMBEDDED then VISIONOS) for the exact video ID. */
    suspend fun playerFallback(videoId: String): JSONObject = coroutineScope {
        val embeddedResult = runCatching {
            playerWithClient(videoId, WEB_EMBEDDED)
        }.getOrNull()
        if (embeddedResult != null && isPlayable(embeddedResult) && hasPlayableUrls(embeddedResult)) {
            return@coroutineScope embeddedResult
        }
        val visionResult = runCatching {
            playerWithClient(videoId, VISIONOS)
        }.getOrNull()
        if (visionResult != null && isPlayable(visionResult)) {
            return@coroutineScope visionResult
        }
        embeddedResult ?: visionResult ?: throw Exception("Not playable")
    }
""",
        "fun playerWeb(videoId: String)",
    ),
    # 3. YouTubeRepository.kt - replace getStreamUrl to enforce same-ID attempts and remove findBestMatchVideoId
    (
        YOUTUBE_REPO_PATH,
        """    suspend fun getStreamUrl(
        videoId: String,
        titleHint: String? = null,
        artistHint: String? = null,
    ): String? = withContext(Dispatchers.IO) {

        // PART 5 - InnerTube first for getStreamUrl (player streamingData)
        runCatching {
            val playerJson = InnerTubeYouTube.player(videoId)
            val streaming = playerJson.optJSONObject("streamingData")
            val adaptive = streaming?.optJSONArray("adaptiveFormats")
            var bestUrl: String? = null
            var bestScore = -1000
            var bestBitrate = -1L
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.contains("audio")) continue
                    val bitrate = f.optLong("bitrate", 0)
                    val url = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val score = scoreInnerTubeAudioFormat(f.optJSONObject("audioTrack"))
                    if (score > bestScore || (score == bestScore && bitrate > bestBitrate)) {
                        bestScore = score
                        bestBitrate = bitrate
                        bestUrl = url
                    }
                }
            }
            if (bestUrl == null) {
                val formats = streaming?.optJSONArray("formats")
                if (formats != null) {
                    for (i in 0 until formats.length()) {
                        val f = formats.optJSONObject(i) ?: continue
                        val url = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                        bestUrl = url
                        break
                    }
                }
            }
            if (!bestUrl.isNullOrBlank()) return@withContext bestUrl
        }.onFailure { Log.w(TAG, "InnerTube getStreamUrl failed, fallback NewPipe: ${it.message}") }

        if (!NewPipeInitializer.ensureInitialized(downloader)) {
            Log.e(TAG, "getStreamUrl: NewPipe not initialized")
            return@withContext null
        }

        Log.d(TAG, "getStreamUrl: videoId=$videoId")

        val fromWww = runCatching {
            extractFromUrl("https://www.youtube.com/watch?v=$videoId")
        }.getOrElse { e ->
            Log.w(TAG, "www attempt failed for $videoId: ${e.message}")
            null
        }
        if (!fromWww.isNullOrBlank()) {
            Log.d(TAG, "resolved via www: ${fromWww.take(80)}...")
            return@withContext fromWww
        }

        val fromMusic = runCatching {
            extractFromUrl("https://music.youtube.com/watch?v=$videoId")
        }.getOrElse { e ->
            Log.w(TAG, "music attempt failed for $videoId: ${e.message}")
            null
        }
        if (!fromMusic.isNullOrBlank()) {
            Log.d(TAG, "resolved via music: ${fromMusic.take(80)}...")
            return@withContext fromMusic
        }

        if (!titleHint.isNullOrBlank()) {
            val altId = runCatching { findBestMatchVideoId(titleHint, artistHint) }.getOrNull()
            if (altId != null && altId != videoId) {
                val fromAlt = runCatching {
                    extractFromUrl("https://www.youtube.com/watch?v=$altId")
                }.getOrNull()
                if (!fromAlt.isNullOrBlank()) {
                    Log.d(TAG, "resolved via fallback $altId: ${fromAlt.take(80)}...")
                    return@withContext fromAlt
                }
            }
        }

        Log.e(TAG, "NO STREAMS for $videoId")
        null
    }""",
        """    suspend fun getStreamUrl(
        videoId: String,
        titleHint: String? = null,
        artistHint: String? = null,
    ): String? {
        for (attempt in 1..3) {
            val url = getStreamUrlForAttempt(videoId = videoId, attempt = attempt, isVideo = false)
            if (!url.isNullOrBlank()) return url
        }
        Log.e(TAG, "NO STREAMS for $videoId")
        return null
    }

    /**
     * Resolves a stream URL strictly for [videoId] without ever swapping track identity.
     * Attempt 1: InnerTube WEB (audio-preferred).
     * Attempt 2: NewPipe www then music (audio-preferred, same ID).
     * Attempt 3: InnerTube WEB_EMBEDDED / VISIONOS, HLS, or progressive video (same ID).
     */
    suspend fun getStreamUrlForAttempt(
        videoId: String,
        attempt: Int,
        isVideo: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        when (attempt) {
            1 -> runCatching {
                val playerJson = InnerTubeYouTube.playerWeb(videoId)
                pickInnerTubeStreamUrl(playerJson, isVideo = isVideo, allowFallbackStreams = false)
            }.onFailure {
                Log.w(TAG, "Attempt 1 (InnerTube WEB) failed for $videoId: ${it.message}")
            }.getOrNull()

            2 -> {
                if (!NewPipeInitializer.ensureInitialized(downloader)) {
                    Log.e(TAG, "Attempt 2: NewPipe not initialized for $videoId")
                    return@withContext null
                }
                val www = runCatching {
                    extractFromUrl("https://www.youtube.com/watch?v=$videoId", allowFallbackStreams = isVideo, videoOnly = isVideo)
                }.onFailure {
                    Log.w(TAG, "Attempt 2 (NewPipe www) failed for $videoId: ${it.message}")
                }.getOrNull()
                if (!www.isNullOrBlank()) return@withContext www

                runCatching {
                    extractFromUrl("https://music.youtube.com/watch?v=$videoId", allowFallbackStreams = isVideo, videoOnly = isVideo)
                }.onFailure {
                    Log.w(TAG, "Attempt 2 (NewPipe music) failed for $videoId: ${it.message}")
                }.getOrNull()
            }

            3 -> {
                val fromFallbackClient = runCatching {
                    val playerJson = InnerTubeYouTube.playerFallback(videoId)
                    pickInnerTubeStreamUrl(playerJson, isVideo = isVideo, allowFallbackStreams = true)
                }.onFailure {
                    Log.w(TAG, "Attempt 3 (InnerTube fallback) failed for $videoId: ${it.message}")
                }.getOrNull()
                if (!fromFallbackClient.isNullOrBlank()) return@withContext fromFallbackClient

                if (!NewPipeInitializer.ensureInitialized(downloader)) return@withContext null
                runCatching {
                    extractFromUrl("https://www.youtube.com/watch?v=$videoId", allowFallbackStreams = true, videoOnly = isVideo)
                }.onFailure {
                    Log.w(TAG, "Attempt 3 (NewPipe HLS/progressive) failed for $videoId: ${it.message}")
                }.getOrNull()
            }

            else -> null
        }
    }

    private fun pickInnerTubeStreamUrl(
        playerJson: org.json.JSONObject,
        isVideo: Boolean,
        allowFallbackStreams: Boolean,
    ): String? {
        val streaming = playerJson.optJSONObject("streamingData") ?: return null
        if (!isVideo) {
            val adaptive = streaming.optJSONArray("adaptiveFormats")
            var bestUrl: String? = null
            var bestScore = -1000
            var bestBitrate = -1L
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.contains("audio")) continue
                    val bitrate = f.optLong("bitrate", 0)
                    val url = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val score = scoreInnerTubeAudioFormat(f.optJSONObject("audioTrack"))
                    if (score > bestScore || (score == bestScore && bitrate > bestBitrate)) {
                        bestScore = score
                        bestBitrate = bitrate
                        bestUrl = url
                    }
                }
            }
            if (!bestUrl.isNullOrBlank()) return bestUrl
            if (!allowFallbackStreams) return null
            val hls = streaming.optString("hlsManifestUrl").takeIf { it.isNotBlank() && it != "null" }
            if (hls != null) return hls
        } else if (allowFallbackStreams) {
            val hls = streaming.optString("hlsManifestUrl").takeIf { it.isNotBlank() && it != "null" }
            if (hls != null) return hls
        }

        val formats = streaming.optJSONArray("formats")
        if (formats != null && (isVideo || allowFallbackStreams)) {
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val url = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                return url
            }
        }
        return null
    }""",
        "suspend fun getStreamUrlForAttempt(",
    ),
    # 4. YouTubeRepository.kt - update extractFromUrl to respect audio scoring and videoOnly/allowFallbackStreams
    (
        YOUTUBE_REPO_PATH,
        """    private fun extractFromUrl(url: String): String {
        val extractor = ServiceList.YouTube.getStreamExtractor(url)
        extractor.fetchPage()

        val audioStreams = extractor.audioStreams
        val bestAudio: AudioStream? = audioStreams
            .filter { !it.content.isNullOrBlank() }
            .sortedWith(compareByDescending<AudioStream> { scoreNewPipeAudio(it) }.thenByDescending { it.averageBitrate })
            .firstOrNull()
            ?: audioStreams.firstOrNull()
        if (bestAudio?.content?.isNotBlank() == true) return bestAudio.content

        extractor.hlsUrl?.takeIf { it.isNotBlank() }?.let { return it }

        val progressive = extractor.videoStreams
            .filter { !it.isVideoOnly }
            .minByOrNull {
                it.resolution.removeSuffix("p").toIntOrNull() ?: Int.MAX_VALUE
            }
        if (progressive?.content?.isNotBlank() == true) return progressive.content

        throw Exception("No streams available for $url")
    }""",
        """    private fun extractFromUrl(
        url: String,
        allowFallbackStreams: Boolean = true,
        videoOnly: Boolean = false,
    ): String {
        val extractor = ServiceList.YouTube.getStreamExtractor(url)
        extractor.fetchPage()

        if (!videoOnly) {
            val audioStreams = extractor.audioStreams
            val bestAudio: AudioStream? = audioStreams
                .filter { !it.content.isNullOrBlank() }
                .sortedWith(compareByDescending<AudioStream> { scoreNewPipeAudio(it) }.thenByDescending { it.averageBitrate })
                .firstOrNull()
            if (bestAudio?.content?.isNotBlank() == true) return bestAudio.content
        }

        if (allowFallbackStreams) {
            extractor.hlsUrl?.takeIf { it.isNotBlank() }?.let { return it }

            val progressive = extractor.videoStreams
                .filter { !it.isVideoOnly && !it.content.isNullOrBlank() }
                .minByOrNull {
                    it.resolution.removeSuffix("p").toIntOrNull() ?: Int.MAX_VALUE
                }
            if (progressive?.content?.isNotBlank() == true) return progressive.content
        }

        throw Exception("No streams available for $url")
    }""",
        "private fun extractFromUrl(\n        url: String,",
    ),
    # 5. YouTubeRepository.kt - remove unused findBestMatchVideoId so track identity is never swapped
    (
        YOUTUBE_REPO_PATH,
        """
    private fun findBestMatchVideoId(title: String, artist: String?): String? {
        val query = buildString {
            append(title)
            if (!artist.isNullOrBlank()) {
                append(" ")
                append(artist)
            }
        }
        val extractor = ServiceList.YouTube.getSearchExtractor(query)
        extractor.fetchPage()

        val titleWords = title.lowercase()
            .split(Regex("\\\\s+"))
            .map { it.trim { c -> !c.isLetterOrDigit() } }
            .filter { it.length > 2 }
            .toSet()
        val artistLower = artist?.lowercase()?.trim().orEmpty()

        return extractor.initialPage.items
            .asSequence()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { stream ->
                val videoId = extractVideoId(stream.url) ?: return@mapNotNull null
                val name = stream.name?.lowercase() ?: return@mapNotNull null
                val uploader = stream.uploaderName?.lowercase().orEmpty()
                var score = titleWords.count { name.contains(it) } * 10
                if (artistLower.isNotBlank() && uploader.contains(artistLower)) score += 40
                videoId to score
            }
            .filter { it.second >= 20 }
            .maxByOrNull { it.second }
            ?.first
    }
""",
        "\n",
        "suspend fun getStreamUrlForAttempt(",  # guarded carefully below
    ),
    # 6. MusicRepository.kt - expose same-ID per-attempt stream lookup
    (
        MUSIC_REPO_PATH,
        """    /** Extração de áudio via NewPipe (delegado pro YouTubeRepository). */
    suspend fun getStreamUrl(track: Track): String? {""",
        """    /** Resolves a stream URL for one sequential attempt without changing track ID. */
    suspend fun getStreamUrlForAttempt(track: Track, attempt: Int): String? = runCatching {
        youTubeRepository.getStreamUrlForAttempt(
            videoId = track.id,
            attempt = attempt,
            isVideo = track.source == Source.YOUTUBE,
        )
    }.getOrElse { e ->
        Log.w(TAG, "getStreamUrlForAttempt($attempt) failed for ${track.id}: ${e.message}")
        null
    }

    /** Extração de áudio via NewPipe (delegado pro YouTubeRepository). */
    suspend fun getStreamUrl(track: Track): String? {""",
        "suspend fun getStreamUrlForAttempt(track: Track, attempt: Int)",
    ),
    # 7. PlayerController.kt - imports
    (
        PLAYER_CONTROLLER_PATH,
        "import android.content.Intent\n",
        "import android.content.Intent\nimport android.net.ConnectivityManager\nimport android.net.NetworkCapabilities\n",
        "import android.net.ConnectivityManager",
    ),
    # 8. PlayerController.kt - listener handling for STATE_READY and onPlayerError
    (
        PLAYER_CONTROLLER_PATH,
        """                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            val d = duration.coerceAtLeast(0L)
                            _state.update { it.copy(isLoading = false, durationMs = d) }
                        }
                        if (playbackState == Player.STATE_ENDED) {
                            playNext(auto = true)
                        }
                        Log.d(TAG, "state=$playbackState")
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "error=${error.errorCodeName}: ${error.message}", error)
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isLoading = false,
                                error = "${error.errorCodeName}: ${error.message}",
                            )
                        }
                    }""",
        """                    override fun onPlaybackStateChanged(playbackState: Int) {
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
                    }""",
        "advanceOrFail(activeGeneration",
    ),
    # 9. PlayerController.kt - fields (replace consecutiveFailures with retry tracking)
    (
        PLAYER_CONTROLLER_PATH,
        """    private var loadJob: Job? = null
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

    private var consecutiveFailures = 0""",
        """    private var loadJob: Job? = null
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
    private var isPlayingLocalFile = false""",
        "private var activeGeneration = 0L",
    ),
    # 10. PlayerController.kt - playQueue remove consecutiveFailures reset
    (
        PLAYER_CONTROLLER_PATH,
        "        isExtendingRadio = false\n        consecutiveFailures = 0\n        val safeIndex",
        "        isExtendingRadio = false\n        val safeIndex",
        "private var activeGeneration = 0L",  # handled cleanly via separate check below
    ),
    # 11. PlayerController.kt - pause cancels watchdog so pausing never triggers false failure
    (
        PLAYER_CONTROLLER_PATH,
        "    fun pause() = player.pause()\n    fun togglePlayPause() {\n        if (player.isPlaying) player.pause() else player.play()\n    }",
        """    fun pause() {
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
    }""",
        "fun retryCurrent()",
    ),
    # 12. PlayerController.kt - replace playAtIndex with centralized sequential 3-attempt engine (no auto-skip)
    (
        PLAYER_CONTROLLER_PATH,
        """    private fun playAtIndex(idx: Int) {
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

        _state.update {
            it.copy(
                currentTrack = track,
                isPlaying = false,
                isLoading = true,
                error = null,
                positionMs = 0L,
                durationMs = 0L,
            )
        }

        loadJob?.cancel()
        loadJob = scope.launch {
            // Prioritize local downloaded file for instant offline playback
            val localFile = downloadedTracksStore.getLocalFile(track)
            val mediaUri: Uri? = if (localFile != null) {
                Uri.fromFile(localFile)
            } else {
                val url = cachedUrl ?: musicRepository.getStreamUrl(track)
                url?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            }

            if (mediaUri == null) {
                consecutiveFailures++
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    Log.e(TAG, "Too many consecutive failures (${consecutiveFailures}), stopping")
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isPlaying = false,
                            error = "Falha ao carregar áudio (${consecutiveFailures} tentativas).",
                        )
                    }
                    return@launch
                }
                Log.w(TAG, "Stream URL null for ${track.id} '${track.title}', auto-skipping")
                scope.launch { playAtIndex(idx + 1) }
                return@launch
            }

            consecutiveFailures = 0
            ensureForegroundService()
            try {
                player.stop()
                player.clearMediaItems()
                if (mediaUri.scheme == "https" || mediaUri.scheme == "http") {
                    libraryCache.observe("main", track, listOf(mediaUri.toString()))
                } else libraryCache.unpin("main")
                player.setMediaItem(MediaItem.fromUri(mediaUri))
                player.prepare()
                player.playWhenReady = true
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }""",
        """    private fun playAtIndex(idx: Int) {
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
    }.getOrDefault(true)""",
        "private fun startAttempt(",
    ),
    # 13. PlayerController.kt - companion constants
    (
        PLAYER_CONTROLLER_PATH,
        "        const val MAX_CONSECUTIVE_FAILURES = 3",
        """        const val MAX_PLAYBACK_ATTEMPTS = 3
        const val ATTEMPT_1_TIMEOUT_MS = 6_000L
        const val ATTEMPT_2_TIMEOUT_MS = 7_500L
        const val ATTEMPT_3_TIMEOUT_MS = 10_000L
        const val PLAYBACK_NOT_FOUND_MESSAGE = "Não foi encontrado\"""",
        "const val MAX_PLAYBACK_ATTEMPTS = 3",
    ),
    # 14. MiniPlayerViewModel.kt - expose retry()
    (
        MINI_PLAYER_VM_PATH,
        "    fun previous() { playerController.playPrevious() }",
        "    fun previous() { playerController.playPrevious() }\n\n    fun retry() { playerController.retryCurrent() }",
        "fun retry()",
    ),
    # 15. MiniPlayerBar.kt - signature
    (
        MINI_PLAYER_BAR_PATH,
        "    compact: Boolean = false,\n) {\n    if (compact) {\n        CompactMiniPlayerContent(track, isPlaying, isLoading, progress, dominantColor,\n            onPlayPauseClick, onNextClick, onClick, modifier)",
        "    compact: Boolean = false,\n    hasFailed: Boolean = false,\n    onRetryClick: () -> Unit = {},\n) {\n    if (compact) {\n        CompactMiniPlayerContent(track, isPlaying, isLoading, progress, dominantColor,\n            onPlayPauseClick, onNextClick, onClick, modifier, hasFailed, onRetryClick)",
        "hasFailed: Boolean = false",
    ),
    # 16. MiniPlayerBar.kt - normal mode star alert icon
    (
        MINI_PLAYER_BAR_PATH,
        """        IconButton(onClick = onPlayPauseClick, modifier = Modifier.size(38.dp)) {
            if (isLoading) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                Icon(if (isPlaying) VzIcons.Pause else VzIcons.Play, if (isPlaying) "Pausar" else "Tocar", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }""",
        """        IconButton(
            onClick = { if (hasFailed) onRetryClick() else onPlayPauseClick() },
            modifier = Modifier.size(38.dp),
        ) {
            when {
                isLoading -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                hasFailed -> StarAlertIcon(size = 24.dp)
                else -> Icon(if (isPlaying) VzIcons.Pause else VzIcons.Play, if (isPlaying) "Pausar" else "Tocar", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }""",
        "hasFailed -> StarAlertIcon(size = 24.dp)",
    ),
    # 17. MiniPlayerBar.kt - compact mode signature
    (
        MINI_PLAYER_BAR_PATH,
        "    onClick: () -> Unit,\n    modifier: Modifier = Modifier,\n) {\n    val shape = RoundedCornerShape(50)",
        "    onClick: () -> Unit,\n    modifier: Modifier = Modifier,\n    hasFailed: Boolean = false,\n    onRetryClick: () -> Unit = {},\n) {\n    val shape = RoundedCornerShape(50)",
        "hasFailed: Boolean = false,\n    onRetryClick: () -> Unit = {},\n) {\n    val shape = RoundedCornerShape(50)",
    ),
    # 18. MiniPlayerBar.kt - compact mode star alert icon
    (
        MINI_PLAYER_BAR_PATH,
        """            IconButton(onClick = onPlayPauseClick, modifier = Modifier.size(36.dp)) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) VzIcons.Pause else VzIcons.Play,
                        contentDescription = if (isPlaying) "Pausar" else "Tocar",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }""",
        """            IconButton(
                onClick = { if (hasFailed) onRetryClick() else onPlayPauseClick() },
                modifier = Modifier.size(36.dp),
            ) {
                when {
                    isLoading -> CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    hasFailed -> StarAlertIcon(size = 22.dp)
                    else -> Icon(
                        imageVector = if (isPlaying) VzIcons.Pause else VzIcons.Play,
                        contentDescription = if (isPlaying) "Pausar" else "Tocar",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }""",
        "hasFailed -> StarAlertIcon(size = 22.dp)",
    ),
    # 19. PlaybackChrome.kt - import PlaybackErrorDrawer
    (
        PLAYBACK_CHROME_PATH,
        "import com.vztechcore.vztune.ui.components.player.MiniPlayerBar\n",
        "import com.vztechcore.vztune.ui.components.player.MiniPlayerBar\nimport com.vztechcore.vztune.ui.components.player.PlaybackErrorDrawer\n",
        "import com.vztechcore.vztune.ui.components.player.PlaybackErrorDrawer",
    ),
    # 20. PlaybackChrome.kt - show PlaybackErrorDrawer globally above MiniPlayerBar
    (
        PLAYBACK_CHROME_PATH,
        "        if (!isTrackInfoScreen) {\n            when {",
        """        if (!isTrackInfoScreen) {
            if (track != null) {
                PlaybackErrorDrawer(
                    hasFailed = playback.hasFailed,
                    failureId = playback.failureId,
                    onRetryClick = miniPlayerVm::retry,
                )
            }
            when {""",
        "PlaybackErrorDrawer(",
    ),
    # 21. PlaybackChrome.kt - detail screen MiniPlayerBar
    (
        PLAYBACK_CHROME_PATH,
        """                        onPrevClick = miniPlayerVm::previous,
                        onClick = { },
                        modifier = Modifier.padding(bottom = 8.dp),""",
        """                        onPrevClick = miniPlayerVm::previous,
                        hasFailed = playback.hasFailed,
                        onRetryClick = miniPlayerVm::retry,
                        onClick = { },
                        modifier = Modifier.padding(bottom = 8.dp),""",
        "                        hasFailed = playback.hasFailed,\n                        onRetryClick = miniPlayerVm::retry,\n                        onClick = { },\n                        modifier = Modifier.padding(bottom = 8.dp),",
    ),
    # 22. PlaybackChrome.kt - compact MiniPlayerBar
    (
        PLAYBACK_CHROME_PATH,
        """                                onNextClick = miniPlayerVm::next,
                                onClick = { },
                                modifier = Modifier.weight(1f),""",
        """                                onNextClick = miniPlayerVm::next,
                                hasFailed = playback.hasFailed,
                                onRetryClick = miniPlayerVm::retry,
                                onClick = { },
                                modifier = Modifier.weight(1f),""",
        "                                hasFailed = playback.hasFailed,\n                                onRetryClick = miniPlayerVm::retry,\n                                onClick = { },\n                                modifier = Modifier.weight(1f),",
    ),
    # 23. PlaybackChrome.kt - expanded MiniPlayerBar
    (
        PLAYBACK_CHROME_PATH,
        """                                onPrevClick = miniPlayerVm::previous,
                                onClick = { },""",
        """                                onPrevClick = miniPlayerVm::previous,
                                hasFailed = playback.hasFailed,
                                onRetryClick = miniPlayerVm::retry,
                                onClick = { },""",
        "                                onPrevClick = miniPlayerVm::previous,\n                                hasFailed = playback.hasFailed,\n                                onRetryClick = miniPlayerVm::retry,\n                                onClick = { },",
    ),
]


def main() -> int:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path.cwd().resolve()
    if not (root / ROOT_MARKER).is_dir():
        print(f"ERROR: Could not find VzTune root at {root} (missing {ROOT_MARKER}).", file=sys.stderr)
        return 1

    staged: dict[Path, str] = {}
    status_lines: list[str] = []

    drawer_path = root / ERROR_DRAWER_PATH
    if drawer_path.exists() and drawer_path.read_text(encoding="utf-8") == ERROR_DRAWER_CONTENT:
        status_lines.append(f"SKIP (already up to date): {ERROR_DRAWER_PATH}")
    else:
        staged[drawer_path] = ERROR_DRAWER_CONTENT
        status_lines.append(f"CREATE: {ERROR_DRAWER_PATH}")

    file_cache: dict[Path, str] = {}
    for rel_path, old, new, already_marker in PATCHES:
        abs_path = root / rel_path
        if not abs_path.is_file():
            print(f"ERROR: Missing expected file: {abs_path}", file=sys.stderr)
            return 1
        if abs_path not in file_cache:
            file_cache[abs_path] = abs_path.read_text(encoding="utf-8")

        content = file_cache[abs_path]

        # Special cleanups that share a file marker with another patch
        if rel_path == YOUTUBE_REPO_PATH and "private fun findBestMatchVideoId(" in old:
            if "private fun findBestMatchVideoId(" not in content:
                status_lines.append(f"SKIP (already removed): {rel_path} [findBestMatchVideoId]")
                continue
        elif rel_path == PLAYER_CONTROLLER_PATH and old.strip().startswith("isExtendingRadio = false"):
            if "consecutiveFailures = 0" not in content:
                status_lines.append(f"SKIP (already removed): {rel_path} [consecutiveFailures = 0]")
                continue
        elif already_marker in content:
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