/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.shorts

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.auth.VzAuthGateSheet
import com.vztechcore.vztune.ui.components.auth.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.components.cards.formatViewsCompact
import com.vztechcore.vztune.ui.components.comments.ShortAuthorProfile
import com.vztechcore.vztune.ui.components.comments.ShortCommentSession
import com.vztechcore.vztune.ui.components.comments.ShortReplyBatch
import com.vztechcore.vztune.ui.components.comments.ShortsCommentsPanel
import com.vztechcore.vztune.ui.components.comments.VzComment
import com.vztechcore.vztune.ui.components.comments.sampleCommentsFor
import com.vztechcore.vztune.ui.components.comments.vzShortCount
import com.vztechcore.vztune.ui.components.feedback.VzInfoBarHost
import com.vztechcore.vztune.ui.components.feedback.VzInfoCenter
import com.vztechcore.vztune.ui.components.feedback.VzLoading
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.components.subscribe.VzSubscribeButton
import com.vztechcore.vztune.ui.components.text.VzDescriptionText
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Add
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import com.vztechcore.vztune.ui.icons.actions.Bookmark
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.Comment
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.actions.Info
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.actions.Remove
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.actions.Visibility
import com.vztechcore.vztune.ui.icons.player.Pause
import com.vztechcore.vztune.ui.icons.player.Play
import com.vztechcore.vztune.ui.icons.player.Speed
import com.vztechcore.vztune.ui.icons.player.VolumeMute
import com.vztechcore.vztune.ui.icons.player.VolumeUp
import com.vztechcore.vztune.ui.icons.settings.Tune
import kotlinx.coroutines.delay

import com.vztechcore.vztune.core.domain.music.Track

/**
 * Handoff em memoria da lista de Shorts pra tela cheia (a rota leva so a chave).
 * Guarda no maximo 5 feeds; o mais antigo sai quando entra um novo.
 */
object ShortsFeed {
    private val feeds = LinkedHashMap<String, List<Track>>()

    @Synchronized
    fun put(items: List<Track>): String {
        val key = "shorts_" + System.nanoTime()
        feeds[key] = items
        while (feeds.size > 5) feeds.remove(feeds.keys.first())
        return key
    }

    @Synchronized
    fun get(key: String): List<Track> = feeds[key].orEmpty()
}

@Composable
internal fun ShortsProgressBar(player: ExoPlayer, videoId: String, modifier: Modifier = Modifier) {
    var progress by remember(videoId) { mutableFloatStateOf(0f) }
    var preview by remember(videoId) { mutableStateOf<Float?>(null) }
    var duration by remember(videoId) { mutableLongStateOf(0L) }
    var canSeek by remember(videoId) { mutableStateOf(false) }
    LaunchedEffect(player, videoId) {
        while (true) {
            duration = player.duration.coerceAtLeast(0L)
            canSeek = duration > 0L && player.isCurrentMediaItemSeekable &&
                player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            if (preview == null) progress = if (duration > 0L)
                (player.currentPosition.toDouble() / duration).toFloat().coerceIn(0f, 1f) else 0f
            delay(100)
        }
    }
    val height by animateDpAsState(if (preview != null) 7.dp else 3.dp, tween(120), label = "shortSeekHeight")
    val shown = preview ?: progress
    Box(modifier.fillMaxWidth().height(42.dp)
        .pointerInput(player, videoId, canSeek) {
            if (!canSeek) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                if (size.width <= 0) return@awaitEachGesture
                val media = player.currentMediaItem
                fun fraction(x: Float) = (x / size.width.toFloat()).coerceIn(0f, 1f)
                down.consume()
                preview = fraction(down.position.x)
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                        val target = fraction(change.position.x)
                        change.consume()
                        preview = target
                        if (!change.pressed) {
                            val d = player.duration
                            if (d > 0L && player.currentMediaItem == media && player.isCurrentMediaItemSeekable &&
                                player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
                                player.seekTo((target.toDouble() * d).toLong().coerceIn(0L, (d - 1).coerceAtLeast(0L)))
                                progress = target
                            }
                            break
                        }
                    }
                } finally { preview = null }
            }
        }, contentAlignment = Alignment.BottomStart) {
        Box(Modifier.fillMaxWidth().height(height).background(Color.White.copy(alpha = if (canSeek) .30f else .15f)))
        if (shown > 0f) Box(Modifier.fillMaxWidth(shown).height(height).background(Color.White))
        if (preview != null) {
            val seconds = (shown.toDouble() * duration / 1000).toLong()
            Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = .72f)).padding(horizontal = 10.dp, vertical = 3.dp),
                color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}
