/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vztechcore.vztune.ui.screens.shorts

import com.vztechcore.vztune.ui.components.badges.VerifiedBadge
import com.vztechcore.vztune.ui.icons.actions.BookmarkFilled
import com.vztechcore.vztune.ui.icons.actions.PictureInPicture
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.content.Intent
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.platform.LocalConfiguration
import com.vztechcore.vztune.ui.components.feedback.Loading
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
import com.vztechcore.vztune.MainActivity
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.components.cards.formatViewsCompact
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.notifications.InfoBarHost
import com.vztechcore.vztune.ui.components.notifications.InfoCenter
import com.vztechcore.vztune.ui.components.auth.AuthGateSheet
import com.vztechcore.vztune.ui.components.comments.ShortsCommentsPanel
import com.vztechcore.vztune.ui.components.comments.ShortReplyBatch
import com.vztechcore.vztune.ui.components.comments.ShortCommentSession
import com.vztechcore.vztune.ui.components.comments.ShortAuthorProfile
import com.vztechcore.vztune.ui.components.comments.Comment
import com.vztechcore.vztune.ui.components.comments.vzShortCount
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.vztechcore.vztune.ui.components.auth.LoginExplainerSheet
import com.vztechcore.vztune.ui.components.subscribe.SubscribeButton
import com.vztechcore.vztune.ui.components.comments.sampleCommentsFor
import com.vztechcore.vztune.ui.components.text.DescriptionText
import com.vztechcore.vztune.ui.icons.AppIcons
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

private val SheetColor = Color(0xFF121829)
internal val HashtagBlue = Color(0xFF5AB0FF)
private val ShortLineBreak = Char(10)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ShortsScreen(
    state: ShortsUiState,
    player: ExoPlayer,
    onBackClick: () -> Unit,
    onPageSettled: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onQualityModeSelect: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenChannel: () -> Unit,
    activityLifecycle: Lifecycle,
    isCurrentDestination: () -> Boolean,
    isInPiP: Boolean,
    isPiPActive: () -> Boolean,
    onPauseAndRemember: () -> Unit,
    onResumeRemembered: () -> Unit,
    onEnterPiP: () -> Unit,
    onRetry: () -> Unit = {},
    onLoadComments: (String) -> Unit = {},
    onLoadMoreComments: () -> Unit = {},
    onRetryComments: () -> Unit = {},
    onReplies: (suspend (String, String, Int) -> ShortReplyBatch)? = null,
    onSortComments: (Boolean) -> Unit = {},
    commentSession: ShortCommentSession? = null,
    onPostComment: (String, String?) -> Unit = { _, _ -> },
    onLikeComment: (Comment) -> Unit = {},
    commentPosting: Boolean = false,
    onLoadCommentAuthor: (suspend (String) -> ShortAuthorProfile?)? = null,
    isFollowingCommentAuthor: ((String) -> kotlinx.coroutines.flow.Flow<Boolean>)? = null,
    onFollowCommentAuthor: (String, String, String?) -> Unit = { _, _, _ -> },
    onOpenCommentAuthor: (String, String, String?) -> Unit = { _, _, _ -> },
    isFeedMode: Boolean = false,
    onOpenHashtag: (String) -> Unit = {},
) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (isHolding2x) {
                isHolding2x = false
                player.setPlaybackSpeed(state.speed)
            }
        }
    }
    val shouldHandleLifecycle by androidx.compose.runtime.rememberUpdatedState(isCurrentDestination)
    val pipActive by androidx.compose.runtime.rememberUpdatedState(isPiPActive)
    DisposableEffect(activityLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (shouldHandleLifecycle()) when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> if (!pipActive()) onPauseAndRemember()
                Lifecycle.Event.ON_RESUME -> if (!pipActive()) onResumeRemembered()
                else -> Unit
            }
            Unit
        }
        activityLifecycle.addObserver(observer)
        onDispose { activityLifecycle.removeObserver(observer) }
    }
    if (state.items.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            if (isFeedMode && state.isLoading) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Carregando Feed...", color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.height(12.dp))
                    Loading(modifier = Modifier.size(120.dp))
                }
            } else if (isFeedMode) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                    Text(state.feedError ?: "Nenhum Short encontrado agora.", color = Color.White.copy(alpha = 0.85f))
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onRetry) { Text("Tentar de novo", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nenhum Short para mostrar", color = Color.White.copy(alpha = 0.7f))
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onBackClick) { Text("Voltar", color = Color.White) }
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(initialPage = state.index) { state.items.size }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var interfaceHidden by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var showLoginGate by remember { mutableStateOf(false) }
    var showLoginExplainer by remember { mutableStateOf(false) }
    val activeVideoId = state.items.getOrNull(pagerState.settledPage)?.id
    var loginGateTitle by remember { mutableStateOf("Nao da pra interagir sem conta") }
    var showDescription by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var cueVisible by remember { mutableStateOf(false) }
    var isHolding2x by remember { mutableStateOf(false) }

    LaunchedEffect(state.index) {
        if (pagerState.currentPage != state.index && state.index in state.items.indices) { pagerState.scrollToPage(state.index) }
    }
    LaunchedEffect(pagerState.settledPage) {
        scale = 1f
        offset = Offset.Zero
        onPageSettled(pagerState.settledPage)
    }
    LaunchedEffect(state.cueToken) {
        if (state.cueToken != 0L) {
            cueVisible = true
            delay(500)
            cueVisible = false
        }
    }

    val zoomed = scale > 1.01f
    val interfaceVisible = !interfaceHidden && !zoomed && !showComments
    val currentTrack = state.items.getOrElse(pagerState.settledPage) { state.items.first() }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val feedBottomInset = if (isFeedMode) 56.dp else 0.dp
    val commentsHeight = (screenHeightDp * 0.62f).coerceAtMost(screenHeightDp - feedBottomInset - 140.dp)
    val descriptionMaxHeight = (screenHeightDp * 0.56f).coerceIn(300.dp, 500.dp)
    val panelTotal = ((state.commentsTotalCount.takeIf { state.commentsVideoId == currentTrack.id })
        ?: state.info?.commentCount)?.takeIf { it >= 0 }
    val bottomPad by animateDpAsState(
        targetValue = when {
            showComments -> commentsHeight + feedBottomInset
            showDescription -> descriptionMaxHeight
            else -> 0.dp
        },
        animationSpec = tween(250),
        label = "shortsDescPad",
    )

    // Abriu comentarios -> carrega reais via NewPipe, nao sample.
    LaunchedEffect(showComments, currentTrack.id) {
        if (showComments) onLoadComments(currentTrack.id)
    }
    val gestureModifier = Modifier
        .pointerInput(state.speed) {
            detectTapGestures(
                onTap = { onTogglePlayPause() },
                onDoubleTap = { scale = 1f; offset = Offset.Zero },
                onLongPress = { pos ->
                    if (pos.x <= size.width * 0.30f || pos.x >= size.width * 0.70f) {
                        isHolding2x = true
                        player.setPlaybackSpeed(2f)
                    }
                },
                onPress = {
                    tryAwaitRelease()
                    if (isHolding2x) {
                        isHolding2x = false
                        player.setPlaybackSpeed(state.speed)
                    }
                },
            )
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var prevDist = -1f
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        val dist = (pressed[0].position - pressed[1].position).getDistance()
                        if (prevDist > 0f && dist > 0f) {
                            scale = (scale * (dist / prevDist)).coerceIn(1f, 5f)
                            if (scale <= 1.01f) offset = Offset.Zero
                            event.changes.forEach { it.consume() }
                        }
                        prevDist = dist
                    } else {
                        prevDist = -1f
                    }
                }
            }
        }
        .pointerInput(zoomed) {
            if (zoomed) {
                detectDragGestures { change, drag ->
                    change.consume()
                    offset += drag
                }
            }
        }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize().padding(bottom = if (isInPiP) 0.dp else bottomPad)) {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !isInPiP && !showComments && !showDescription && !zoomed && state.items.size > 1,
                beyondViewportPageCount = 1,
            ) { page ->
                val track = state.items[page]
                val isSettled = page == pagerState.settledPage && page == state.index
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = if (isSettled && !isInPiP) scale else 1f
                            scaleY = if (isSettled && !isInPiP) scale else 1f
                            translationX = if (isSettled && !isInPiP) offset.x else 0f
                            translationY = if (isSettled && !isInPiP) offset.y else 0f
                        }
                    ) {
                        AsyncImage(
                            model = track.thumbnailUrl ?: ("https://i.ytimg.com/vi/" + track.id + "/hqdefault.jpg"),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                }
                            },
                            update = { pv -> pv.player = if (isSettled) player else null },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (!isInPiP && (!isSettled || !state.firstFrame) && state.playerError == null &&
                        (!isSettled || state.isLoading || state.info != null)) {
                        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                            Loading()
                        }
                    }
                    if (isSettled && !isInPiP) {
                        Box(Modifier.fillMaxSize().then(gestureModifier))
                    }
                }
            }
        }

        if (!isInPiP) {
            AnimatedVisibility(
                visible = cueVisible,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    Modifier.size(84.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.cueIsPause) AppIcons.Pause else AppIcons.Play,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            // Erro real do player OU sem info: mostra motivo + Tentar de novo que limpa cache e recarrega (retryCurrent).
            if ((!state.isLoading && state.info == null && state.items.isNotEmpty()) || state.playerError != null) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.playerError ?: "Video nao carregou", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { onRetry() }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text("Tentar de novo", color = Color.Black, fontWeight = FontWeight.Bold) }
                }
            }


            if (interfaceVisible && state.firstFrame) {
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isFeedMode) {
                        ShortsCircleButton(AppIcons.ArrowBackIos, "Voltar", onBackClick)
                    }
                    Spacer(Modifier.weight(1f))
                    ShortsCircleButton(
                        icon = if (state.isMuted) AppIcons.VolumeMute else AppIcons.VolumeUp,
                        contentDescription = if (state.isMuted) "Ativar áudio" else "Silenciar",
                        onClick = onToggleMute,
                    )
                    Spacer(Modifier.width(8.dp))
                    ShortsCircleButton(AppIcons.MoreVert, "Mais opções") { showMenu = true }
                }

                Column(
                    Modifier.align(Alignment.BottomEnd).let { if (isFeedMode) it.navigationBarsPadding() else it }.padding(end = 10.dp, bottom = 46.dp + feedBottomInset),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ShortActionLabeled(
                        icon = if (activeVideoId != null && Auth.isLiked(activeVideoId)) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,
                        label = state.info?.likeCount?.takeIf { it >= 0L }?.let(::vzShortCount) ?: "",
                        onClick = {
                            if (!Auth.isLoggedIn) {
                                loginGateTitle = "Não dá pra curtir sem conta"
                                showLoginGate = true
                            } else {
                                Auth.openLike(activeVideoId)
                            }
                        },
                    )
                    ShortActionLabeled(
                        icon = AppIcons.Comment,
                        label = if (Auth.isLoggedIn && com.vztechcore.vztune.data.auth.AccountRepo.account.collectAsState().value.myComments.any { it.videoId == activeVideoId && it.text.isNotBlank() }) "Comentado" else panelTotal?.let(::vzShortCount) ?: "",
                    ) {
                        showComments = true
                    }
                    ShortActionLabeled(if (state.isFavorite) AppIcons.BookmarkFilled else AppIcons.Bookmark, "Salvar") {
                        onToggleFavorite()
                    }
                    ShortActionLabeled(AppIcons.Share, "Compartilhar") {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Olha esse Short no VzTune" + ShortLineBreak + currentTrack.title + ShortLineBreak + "https://www.youtube.com/shorts/" + currentTrack.id)
                        }
                        context.startActivity(Intent.createChooser(send, "Compartilhar Short"))
                    }
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .clickable { Toast.makeText(context, "Som do Short em breve ;)", Toast.LENGTH_SHORT).show() }
                    ) {
                        AsyncImage(model = currentTrack.thumbnailUrl, contentDescription = "Som do Short", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }

                Column(
                    Modifier.align(Alignment.BottomStart).navigationBarsPadding()
                        .padding(start = 14.dp, end = 84.dp, bottom = 45.dp + feedBottomInset)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))
                                .clickable { onOpenChannel() }
                        ) {
                            val avatar = state.channelAvatarUrl ?: state.info?.channelAvatarUrl
                            if (!avatar.isNullOrBlank()) {
                                AsyncImage(model = avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = state.channelHandle?.takeIf { it.isNotBlank() } ?: state.channelName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false).clickable { onOpenChannel() },
                            )
                            VerifiedBadge(state.verifiedKind, 16.dp, Modifier.padding(start = 4.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        SubscribeButton(
                            vzSubscribed = state.isFollowing,
                            ytSubscribed = Auth.isSubscribed(activeVideoId?.let { Auth.shortChannels[it] } ?: activeVideoId),
                            hasAccount = Auth.isLoggedIn,
                            onVzToggle = { onToggleFollow() },
                            onYtClick = { activeVideoId?.let { id -> Auth.shortChannels[id]?.let { Auth.openSubscribe(it) } ?: Auth.openSubscribeFromVideo(id) } },
                            onNeedLogin = { loginGateTitle = "Nao da pra se inscrever no YouTube sem conta"; showLoginGate = true },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = currentTrack.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { showDescription = true },
                    )
                }
            }

            if (!interfaceVisible && !showComments) {
                Row(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 46.dp + feedBottomInset)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                        .clickable { interfaceHidden = false; scale = 1f; offset = Offset.Zero }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Visibility, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mostrar interface", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            AnimatedVisibility(
                visible = isHolding2x,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 66.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "2x",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            ReelsVolumeBar(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp, start = 20.dp, end = 20.dp),
            )

            if (!showComments) ShortsProgressBar(player = player, videoId = currentTrack.id,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = feedBottomInset))
            AnimatedVisibility(
                visible = showComments,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .let { if (isFeedMode) it.navigationBarsPadding().padding(bottom = feedBottomInset) else it },
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(220)) { it },
            ) {
                val belongsToVideo = state.commentsVideoId == currentTrack.id
                val comments = remember(state.comments, belongsToVideo) {
                    if (belongsToVideo) state.comments.map { it.toVzShortComment(state.commentLikedIds) } else emptyList()
                }
                ShortsCommentsPanel(
                    modifier = Modifier.height(commentsHeight), videoId = currentTrack.id,
                    total = panelTotal?.let(::vzShortCount).orEmpty(), comments = comments,
                    loading = state.isCommentsLoading || !belongsToVideo,
                    hasMore = belongsToVideo && state.hasMoreComments,
                    error = state.commentsError.takeIf { belongsToVideo }, onMore = onLoadMoreComments,
                    onRetry = onRetryComments, onClose = { showComments = false },
                    // ANTES abria o Short no navegador quando logado. Agora o composer
                    // fica dentro do app; onAccount so abre a tela de login quando deslogado.
                    onAccount = {
                        loginGateTitle = "Entre para interagir com os comentários"
                        showLoginGate = true
                    },
                    onPostComment = onPostComment,
                    onLikeComment = onLikeComment,
                    commentPosting = commentPosting,
                    commentPostedSerial = if (state.commentPostedVideoId == currentTrack.id) state.commentPostedSerial else 0,
                    loadReplies = onReplies, loadProfile = onLoadCommentAuthor,
                    newest = state.commentsNewest, onSort = onSortComments,
                    session = commentSession ?: if (Auth.isLoggedIn) ShortCommentSession(null) else null,
                    onYouTubeSubscribe = { id -> Auth.openSubscribe(id) },
                    isFollowing = isFollowingCommentAuthor, onFollow = onFollowCommentAuthor,
                    onOpenChannel = onOpenCommentAuthor,
                )
            }
        }
    }

    // Barra de informacoes dos comentarios (curtir / comentar / responder):
    // fica no TOPO DA TELA, por cima do painel, e nao dentro do painel.
    // Dentro do painel ela sumia atras do conteudo / passava despercebida.
    InfoBarHost(InfoCenter.COMMENTS)

    if (!isInPiP && (showLoginGate && !Auth.isLoggedIn)) { AuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }
    if (!isInPiP && (showLoginExplainer)) { LoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }

    if (!isInPiP && showMenu) {
        ModalBottomSheet(
            onDismissRequest = { showMenu = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
            contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                SheetOptionRow(icon = AppIcons.Info, label = "Descrição", onClick = { showMenu = false; showDescription = true })
                SheetOptionRow(icon = AppIcons.Visibility, label = "Ocultar interface", onClick = { showMenu = false; interfaceHidden = true })
                SheetOptionRow(icon = AppIcons.Tune, label = "Qualidade", subtitle = state.selectedQuality ?: "Automática", onClick = { showMenu = false; showQuality = true })
                SheetOptionRow(icon = AppIcons.PictureInPicture, label = "Janela", onClick = {
                    showMenu = false
                    showDescription = false
                    showComments = false
                    showQuality = false
                    showSpeed = false
                    showLoginGate = false
                    showLoginExplainer = false
                    onEnterPiP()
                })
                SheetOptionRow(icon = AppIcons.Speed, label = "Velocidade de reprodução", subtitle = String.format("%.2fx", state.speed), onClick = { showMenu = false; showSpeed = true })
            }
        }
    }

    if (!isInPiP && showQuality) {
        ModalBottomSheet(
            onDismissRequest = { showQuality = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
            contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                Text("Qualidade", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                Text("Agora: " + (state.selectedQuality ?: "Automática"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
                QualityModeRow("auto", "Automática (Recomendado)", "Melhor qualidade no Wi-Fi; menor nos dados móveis.", state.qualityMode, onQualityModeSelect) { showQuality = false }
                QualityModeRow("high", "Qualidade de imagem mais alta", "Sempre a melhor disponível (1080p60 / 720p / HLS).", state.qualityMode, onQualityModeSelect) { showQuality = false }
                QualityModeRow("save", "Economia de dados", "Prefere 480p / 360p; evita 240p e 144p.", state.qualityMode, onQualityModeSelect) { showQuality = false }
            }
        }
    }

    if (!isInPiP && showSpeed) {
        ModalBottomSheet(
            onDismissRequest = { showSpeed = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
            contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text("Velocidade de reprodução", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(
                    String.format("%.2fx", state.speed),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShortsCircleButton(AppIcons.Remove, "Diminuir 0.5") { onSpeedChange(state.speed - 0.5f) }
                    Slider(
                        value = state.speed,
                        onValueChange = onSpeedChange,
                        valueRange = 0.35f..4f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF60A5FA)),
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                    ShortsCircleButton(AppIcons.Add, "Aumentar 0.5") { onSpeedChange(state.speed + 0.5f) }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("1.0" to 1f, "1.25" to 1.25f, "1.5" to 1.5f, "2.0" to 2f, "3.0" to 3f, "4.0" to 4f)) { (label, value) ->
                        val selected = kotlin.math.abs(state.speed - value) < 0.01f
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(if (selected) Color.White else Color.White.copy(alpha = 0.1f))
                                .clickable { onSpeedChange(value) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                label + "x",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    if (!isInPiP && (showDescription)) {
        ModalBottomSheet(
            onDismissRequest = { showDescription = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetColor,
            contentColor = Color.White,
            scrimColor = Color.Transparent,
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = descriptionMaxHeight).verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        currentTrack.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showDescription = false }) {
                        Icon(AppIcons.Close, "Fechar descrição", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { showDescription = false; onOpenChannel() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                        val avatar = state.channelAvatarUrl ?: state.info?.channelAvatarUrl
                        if (!avatar.isNullOrBlank()) {
                            AsyncImage(model = avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(state.channelName, style = MaterialTheme.typography.bodyLarge, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            VerifiedBadge(state.verifiedKind, 16.dp, Modifier.padding(start = 4.dp))
                        }
                        val handle = state.channelHandle?.takeIf { it.isNotBlank() }
                        if (handle != null) {
                            Text(handle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    DescStatColumn(formatPlainCount(state.info?.likeCount), "Marcações Gostei")
                    DescStatColumn(state.info?.viewCount?.let { formatViewsCompact(it) } ?: "—", "Visualizações")
                    DescStatColumn(shortAgo(state.info?.publishedText), "Atrás")
                }
                val descText = state.info?.description?.takeIf { it.isNotBlank() } ?: currentTrack.title
                val hashtags = remember(descText) {
                    Regex("#[A-Za-z0-9_À-ÿ]+").findAll(descText).map { it.value }.distinct().toList()
                }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(12.dp)
                ) {
                    ShortDescriptionText(descText)
                }
                if (hashtags.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        hashtags.forEach { tag ->
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelLarge,
                                color = HashtagBlue,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.1f))
                                    .clickable {
                                        showDescription = false
                                        onOpenHashtag(tag)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelsVolumeBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var fraction by remember {
        val max = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: max
        mutableFloatStateOf(cur.toFloat() / max.toFloat())
    }
    var changeToken by remember { mutableLongStateOf(0L) }
    var visible by remember { mutableStateOf(false) }

    DisposableEffect(context, audioManager) {
        if (audioManager == null) {
            return@DisposableEffect onDispose {}
        }
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<MainActivity>()
            .firstOrNull()
        var lastVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        fun pushVolumeNow() {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            lastVol = cur
            fraction = (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
            changeToken++
        }

        val previousInterceptor = activity?.onVolumeKeyIntercept
        activity?.onVolumeKeyIntercept = { keyCode ->
            val dir = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                AudioManager.ADJUST_RAISE
            } else {
                AudioManager.ADJUST_LOWER
            }
            // flags = 0 suprime o popup nativo do sistema Android
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
            pushVolumeNow()
            true
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (cur != lastVol) {
                    pushVolumeNow()
                }
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer,
        )
        onDispose {
            activity?.onVolumeKeyIntercept = previousInterceptor
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    LaunchedEffect(changeToken) {
        if (changeToken > 0L) {
            visible = true
            delay(1_800L)
            visible = false
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 45),
        label = "reelsVolumeFraction",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(260)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.28f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(Color.White),
            )
        }
    }
}
