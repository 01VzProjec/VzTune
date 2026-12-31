#!/usr/bin/env python3
"""
Part 3:
  Fixes:
    1. Shorts/Feed like button: show AuthGateSheet when logged out instead of redirecting to login.
    2. Feed: pause playback immediately when switching AppTab + resolve & display channel @handle.
    3. Feed: keep ShortsCommentsPanel above docked AppBottomBar (not clipped).
    4. Feed: hide AppBottomBar in Android PiP ("Janela") mode via PlaybackChrome.
    5. Shorts/Feed: render #hashtags in description sheet as rounded pill balloons (ChannelAbout style).
    6. Shorts/Feed: adapt video bottomPad proportionally to Description and Comments sheets.
  New systems / updates:
    7. Batch background link pre-resolution (up to 3 concurrent) with 30-min TTL in ShortsCacheHolder,
       evicting temporary in-memory stream/info entries 3+ positions behind current index while keeping
       LibraryCache intact.
    8. New custom Feed icons (FeedOutline.kt + FeedFilled.kt) converted from user SVGs and wired into AppTab.

Run from the VzTune repository root (after Part 1 and Part 2):
    python3 edit_part3_fixes_and_prefetch.py

Idempotent: safe to re-run after applying.
"""
from __future__ import annotations

import os
import sys
from pathlib import Path


def replace_once(text: str, old: str, new: str, label: str) -> tuple[str, bool]:
    if new and new in text:
        return text, False
    count = text.count(old)
    if count == 0:
        raise RuntimeError(f"Trecho não encontrado ({label}). Verifique se as Partes 1 e 2 foram aplicadas.")
    if count > 1:
        raise RuntimeError(f"Trecho ambíguo ({count}x) em {label}.")
    return text.replace(old, new, 1), True


def write_if_changed(path: Path, old: str, new: str, changed: list[str]) -> None:
    if new != old:
        path.write_text(new, encoding="utf-8")
        changed.append(str(path))


def create_feed_icons(root: Path, created: list[str]) -> None:
    nav_dir = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/navigation"
    nav_dir.mkdir(parents=True, exist_ok=True)

    outline_path = nav_dir / "FeedOutline.kt"
    outline_code = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedFeedOutline: ImageVector? = null

val AppIcons.FeedOutline: ImageVector
    get() {
        cachedFeedOutline?.let { return it }
        return ImageVector.Builder(
            name = "FeedOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 48f,
            viewportHeight = 48f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M17.5 7 H22.5 Q24 7 24 8.5 V9.5 Q24 11 25.5 11 H30.5 Q37 11 37 17.5 V38.5 Q37 45 30.5 45 H25.5 Q24 45 24 43.5 V42.5 Q24 41 22.5 41 H17.5 Q11 41 11 34.5 V13.5 Q11 7 17.5 7 Z"
                ).toNodes(),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = PathParser().parsePathString(
                    "M22 21.5 L29 26 L22 30.5 Z"
                ).toNodes(),
                fill = SolidColor(Color.White),
            )
        }.build().also { cachedFeedOutline = it }
    }
"""
    if not outline_path.exists() or outline_path.read_text(encoding="utf-8") != outline_code:
        outline_path.write_text(outline_code, encoding="utf-8")
        created.append(str(outline_path))

    filled_path = nav_dir / "FeedFilled.kt"
    filled_code = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedFeedFilled: ImageVector? = null

val AppIcons.FeedFilled: ImageVector
    get() {
        cachedFeedFilled?.let { return it }
        return ImageVector.Builder(
            name = "FeedFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 48f,
            viewportHeight = 48f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M17.5 7 H22.5 Q24 7 24 8.5 V9.5 Q24 11 25.5 11 H30.5 Q37 11 37 17.5 V38.5 Q37 45 30.5 45 H25.5 Q24 45 24 43.5 V42.5 Q24 41 22.5 41 H17.5 Q11 41 11 34.5 V13.5 Q11 7 17.5 7 Z M22 21.5 L29 26 L22 30.5 Z"
                ).toNodes(),
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd,
            )
        }.build().also { cachedFeedFilled = it }
    }
"""
    if not filled_path.exists() or filled_path.read_text(encoding="utf-8") != filled_code:
        filled_path.write_text(filled_code, encoding="utf-8")
        created.append(str(filled_path))


def update_app_tab(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppTab.kt"
    orig = p.read_text(encoding="utf-8")
    if "AppIcons.FeedFilled" in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "import com.vztechcore.vztune.ui.icons.player.PlayCircleFilled\n",
        "import com.vztechcore.vztune.ui.icons.navigation.FeedFilled\nimport com.vztechcore.vztune.ui.icons.navigation.FeedOutline\n",
        "AppTab Feed icon imports",
    )
    txt, _ = replace_once(
        txt,
        '    FEED("Feed", AppIcons.PlayCircleFilled, AppIcons.PlayCircleFilled),',
        '    FEED("Feed", AppIcons.FeedFilled, AppIcons.FeedOutline),',
        "AppTab FEED icons",
    )
    write_if_changed(p, orig, txt, changed)


def update_playback_chrome(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt"
    orig = p.read_text(encoding="utf-8")
    if "isInPiP: Boolean = false" in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "    isFeedScreen: Boolean = false,\n",
        "    isFeedScreen: Boolean = false,\n    isInPiP: Boolean = false,\n",
        "PlaybackChrome isInPiP param",
    )
    txt, _ = replace_once(
        txt,
        "    if (isShortsScreen) return",
        "    if (isShortsScreen || isInPiP) return",
        "PlaybackChrome hide chrome in PiP",
    )
    write_if_changed(p, orig, txt, changed)


def update_app_nav_host(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    orig = p.read_text(encoding="utf-8")
    if "isInPiP = rootActivity.isInShortsPiP" in orig:
        return
    txt = orig

    # Ensure DisposableEffect import
    if "import androidx.compose.runtime.DisposableEffect" not in txt:
        txt, _ = replace_once(
            txt,
            "import androidx.compose.runtime.LaunchedEffect\n",
            "import androidx.compose.runtime.DisposableEffect\nimport androidx.compose.runtime.LaunchedEffect\n",
            "AppNavHost DisposableEffect import",
        )

    # Resolve rootActivity once for PiP state in PlaybackChrome
    txt, _ = replace_once(
        txt,
        "    val isTrackInfoScreen = backStackEntry?.destination?.hasRoute<Routes.TrackInfo>() == true\n",
        """    val isTrackInfoScreen = backStackEntry?.destination?.hasRoute<Routes.TrackInfo>() == true
    val navContext = androidx.compose.ui.platform.LocalContext.current
    val rootActivity = remember(navContext) {
        generateSequence(navContext) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<com.vztechcore.vztune.MainActivity>().firstOrNull()
    }
""",
        "AppNavHost rootActivity for PiP",
    )

    # Pause Feed playback immediately when leaving Routes.Feed via AppTab or back navigation
    txt, _ = replace_once(
        txt,
        """                        LaunchedEffect(backStackEntry, activity.isInShortsPiP) {
                            if (backStackEntry == feedEntry && !activity.isShortsPiPActive() &&
                                activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                                vm.resumeFromRemembered()
                            }
                        }""",
        """                        LaunchedEffect(backStackEntry, activity.isInShortsPiP) {
                            if (backStackEntry == feedEntry && !activity.isShortsPiPActive() &&
                                activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                                vm.resumeFromRemembered()
                            } else if (backStackEntry != feedEntry && !activity.isShortsPiPActive()) {
                                vm.pauseAndRememberPosition()
                            }
                        }
                        DisposableEffect(feedEntry) {
                            onDispose {
                                if (!activity.isShortsPiPActive()) {
                                    vm.pauseAndRememberPosition()
                                }
                            }
                        }""",
        "AppNavHost pause Feed on tab switch",
    )

    # Pass isInPiP to PlaybackChrome
    txt, _ = replace_once(
        txt,
        "                isFeedScreen = isFeedScreen,\n",
        "                isFeedScreen = isFeedScreen,\n                isInPiP = rootActivity?.isInShortsPiP == true,\n",
        "AppNavHost pass isInPiP to PlaybackChrome",
    )
    write_if_changed(p, orig, txt, changed)


def update_shorts_view_model(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
    orig = p.read_text(encoding="utf-8")
    if "shortChannelHandles" in orig and "batchPrefetchJob" in orig:
        return
    txt = orig

    # Import Semaphore for safe bounded batch pre-resolution
    if "kotlinx.coroutines.sync.Semaphore" not in txt:
        txt, _ = replace_once(
            txt,
            "import kotlinx.coroutines.coroutineScope\n",
            "import kotlinx.coroutines.coroutineScope\nimport kotlinx.coroutines.sync.Semaphore\nimport kotlinx.coroutines.sync.withPermit\n",
            "ShortsViewModel Semaphore imports",
        )

    # Add handle/avatar cache maps + batch prefetch state
    txt, _ = replace_once(
        txt,
        "    private val shortChannelIds = mutableMapOf<String, String>()\n",
        """    private val shortChannelIds = mutableMapOf<String, String>()
    private val shortChannelHandles = mutableMapOf<String, String>()
    private val shortChannelAvatars = mutableMapOf<String, String>()
    private var batchPrefetchJob: Job? = null
    private val batchPrefetchSemaphore = Semaphore(3)
""",
        "ShortsViewModel channel handle cache and batch prefetch fields",
    )

    # Strict eviction: remove in-memory entries 3+ positions behind current (index - 3, -4, ...)
    # while keeping LibraryCache completely untouched.
    txt, _ = replace_once(
        txt,
        """    private fun pruneCache(current: Int) {
        val keep = (current - 2..current + 2).mapNotNull { items.getOrNull(it)?.id }.toSet()
        val now = System.currentTimeMillis()
        val toRemove = infoCache.keys.filter { id ->
            val expired = (now - (infoCacheAt[id] ?: 0L)) > SHORTS_INFO_TTL_MS
            val far = id !in keep && infoCache.size > 12
            expired || far
        }
        toRemove.forEach { infoCache.remove(it); infoCacheAt.remove(it) }
        val it = prefetchJobs.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val idx = items.indexOfFirst { t -> t.id == e.key }
            val farJob = idx == -1 || idx < current - 2 || idx > current + 2
            if (farJob) {
                e.value.cancel()
                it.remove()
            }
        }
    }""",
        """    private fun pruneCache(current: Int) {
        val now = System.currentTimeMillis()
        val toRemove = infoCache.keys.filter { id ->
            val expired = (now - (infoCacheAt[id] ?: 0L)) > SHORTS_INFO_TTL_MS
            val idx = items.indexOfFirst { t -> t.id == id }
            // Remove everything 3+ positions behind current (or outside current loaded list).
            // LibraryCache is NEVER touched here.
            val passedThreeBehind = idx != -1 && idx <= current - 3
            val orphaned = idx == -1 && infoCache.size > 12
            expired || passedThreeBehind || orphaned
        }
        toRemove.forEach { id ->
            infoCache.remove(id)
            infoCacheAt.remove(id)
        }
        val it = prefetchJobs.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val idx = items.indexOfFirst { t -> t.id == e.key }
            if (idx == -1 || idx <= current - 3) {
                e.value.cancel()
                it.remove()
            }
        }
    }""",
        "ShortsViewModel pruneCache evict 3 behind",
    )

    # Enable prefetchAround for BOTH Feed and Channel Shorts (batch resolve remaining items + warm next 2)
    txt, _ = replace_once(
        txt,
        """        // Prefetch ativo apenas no modo Feed; Shorts normal mantem carregamento unico.
        if (!isFeedMode) return
        pruneCache(index)
        // -1 e -2: ja estao guardados, nao faz nada.
        // +1: FULL, +2: PEEK. Nada de getShortPlaybackInfo pesado no prefetch.
        val fullTrack = items.getOrNull(index + 1)
        if (fullTrack != null && getValidCached(fullTrack.id) == null && prefetchJobs[fullTrack.id]?.isActive != true) {
            prefetchJobs[fullTrack.id] = viewModelScope.launch {
                prefetchOne(fullTrack.id, maxBytes = if (isWifi()) 600L * 1024L else 350L * 1024L, delayMs = 0L)
            }
        }
        val peekTrack = items.getOrNull(index + 2)
        if (peekTrack != null && getValidCached(peekTrack.id) == null && prefetchJobs[peekTrack.id]?.isActive != true) {
            prefetchJobs[peekTrack.id] = viewModelScope.launch {
                prefetchOne(peekTrack.id, maxBytes = 300L * 1024L, delayMs = 800L)
            }
        }""",
        """        pruneCache(index)
        if (items.size <= 1) return
        // +1: FULL bytes warm, +2: PEEK bytes warm
        val fullTrack = items.getOrNull(index + 1)
        if (fullTrack != null && getValidCached(fullTrack.id) == null && prefetchJobs[fullTrack.id]?.isActive != true) {
            prefetchJobs[fullTrack.id] = viewModelScope.launch {
                prefetchOne(fullTrack.id, maxBytes = if (isWifi()) 600L * 1024L else 350L * 1024L, delayMs = 0L)
            }
        }
        val peekTrack = items.getOrNull(index + 2)
        if (peekTrack != null && getValidCached(peekTrack.id) == null && prefetchJobs[peekTrack.id]?.isActive != true) {
            prefetchJobs[peekTrack.id] = viewModelScope.launch {
                prefetchOne(peekTrack.id, maxBytes = 300L * 1024L, delayMs = 600L)
            }
        }
        // Batch pre-resolve stream URLs for upcoming loaded Shorts (kept up to 30 min, evicted at index - 3)
        scheduleBatchPrefetch(fromIndex = index + 1)""",
        "ShortsViewModel prefetchAround Feed and Channel Shorts",
    )

    # Resolve & apply channel @handle and avatar in loadChannelVerification
    txt, _ = replace_once(
        txt,
        """            val id = route.channelId.takeIf { it.startsWith("UC") }
                ?: shortChannelIds[videoId]
                ?: musicRepository.getChannelForVideo(videoId)?.channelId?.also { shortChannelIds[videoId] = it }
            if (id == null) return@launch
            val kind = musicRepository.browseChannelVerifiedKind(id)
            if (isFeedMode) {
                _state.update { current ->
                    if (current.index == index && items.getOrNull(index)?.id == videoId) {
                        current.copy(channelId = id)
                    } else current
                }""",
        """            val fixedId = route.channelId.takeIf { it.startsWith("UC") }
            var id = fixedId ?: shortChannelIds[videoId]
            var handle = shortChannelHandles[videoId]
            var avatar = shortChannelAvatars[videoId]
            if (id == null || (isFeedMode && handle.isNullOrBlank())) {
                val ch = musicRepository.getChannelForVideo(videoId)
                if (ch != null) {
                    if (id == null) {
                        id = ch.channelId
                        shortChannelIds[videoId] = id
                    }
                    ch.channelUrl?.let { url ->
                        val parsed = Regex("/@([A-Za-z0-9._-]{3,})").find(url)?.groupValues?.getOrNull(1)
                        if (!parsed.isNullOrBlank()) {
                            handle = "@$parsed"
                            shortChannelHandles[videoId] = handle
                        }
                    }
                    ch.avatarUrl?.takeIf { it.isNotBlank() }?.let {
                        avatar = it
                        shortChannelAvatars[videoId] = it
                    }
                }
            }
            if (id == null) return@launch
            val kind = musicRepository.browseChannelVerifiedKind(id)
            if (isFeedMode) {
                _state.update { current ->
                    if (current.index == index && items.getOrNull(index)?.id == videoId) {
                        current.copy(
                            channelId = id,
                            channelHandle = handle ?: current.channelHandle,
                            channelAvatarUrl = current.channelAvatarUrl?.takeIf { it.isNotBlank() } ?: avatar,
                        )
                    } else current
                }""",
        "ShortsViewModel resolve channelHandle in Feed",
    )

    # Reset channelHandle per short in Feed mode (don't leak previous channel's @handle)
    txt, _ = replace_once(
        txt,
        """                channelId = if (isFeedMode) (shortChannelIds[track.id] ?: "") else it.channelId,
                channelName = if (route.channelId.isBlank()) track.artist else it.channelName,""",
        """                channelId = if (isFeedMode) (shortChannelIds[track.id] ?: "") else it.channelId,
                channelHandle = if (isFeedMode) shortChannelHandles[track.id] else it.channelHandle,
                channelName = if (route.channelId.isBlank()) track.artist else it.channelName,""",
        "ShortsViewModel reset channelHandle in Feed",
    )

    # Add scheduleBatchPrefetch helper and trigger it right after first Feed batch loads
    txt, _ = replace_once(
        txt,
        """            if (wasEmpty && items.isNotEmpty()) {
                onPageSettled(0, forceReload = true)
            }""",
        """            if (wasEmpty && items.isNotEmpty()) {
                onPageSettled(0, forceReload = true)
            }
            scheduleBatchPrefetch(fromIndex = (_state.value.index + 1).coerceAtLeast(1))""",
        "ShortsViewModel trigger batch prefetch after feed batch",
    )

    txt, _ = replace_once(
        txt,
        """    override fun onCleared() {
        feedSignalJob?.cancel()
        loadJob?.cancel()""",
        """    private fun scheduleBatchPrefetch(fromIndex: Int) {
        if (items.size <= 1) return
        if (batchPrefetchJob?.isActive == true) return
        val start = fromIndex.coerceAtLeast(0)
        if (start >= items.size) return
        val snapshot = items.drop(start).map { it.id }
        batchPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            snapshot.forEach { vid ->
                if (getValidCached(vid) != null) return@forEach
                val idxNow = items.indexOfFirst { it.id == vid }
                if (idxNow == -1 || idxNow <= _state.value.index - 3) return@forEach
                launch {
                    batchPrefetchSemaphore.withPermit {
                        if (getValidCached(vid) != null) return@withPermit
                        val idxCheck = items.indexOfFirst { it.id == vid }
                        if (idxCheck == -1 || idxCheck <= _state.value.index - 3) return@withPermit
                        runCatching {
                            val fast = musicRepository.getShortStreamsFast(vid)
                            if (fast.isNotEmpty()) {
                                putCached(vid, YouTubeRepository.ShortPlaybackInfo(streams = fast))
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        batchPrefetchJob?.cancel()
        feedSignalJob?.cancel()
        loadJob?.cancel()""",
        "ShortsViewModel scheduleBatchPrefetch helper and cancel",
    )

    write_if_changed(p, orig, txt, changed)


def update_shorts_screen(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
    orig = p.read_text(encoding="utf-8")
    if "showLoginGate" in orig and "Não dá pra curtir sem conta" in orig:
        return
    txt = orig

    # 0. Add ExperimentalLayoutApi to ShortsScreen @OptIn for hashtag FlowRow
    txt, _ = replace_once(
        txt,
        "@OptIn(ExperimentalMaterial3Api::class)\n@Composable\ninternal fun ShortsScreen(",
        "@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)\n@Composable\ninternal fun ShortsScreen(",
        "ShortsScreen ExperimentalLayoutApi OptIn",
    )

    # 1. Like button: open AuthGateSheet when logged out instead of redirecting to login
    txt, _ = replace_once(
        txt,
        """                    ShortActionLabeled(
                        icon = if (activeVideoId != null && Auth.isLiked(activeVideoId)) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,
                        label = state.info?.likeCount?.takeIf { it >= 0L }?.let(::vzShortCount) ?: "",
                        onClick = { Auth.openLike(activeVideoId) },
                    )""",
        """                    ShortActionLabeled(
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
                    )""",
        "ShortsScreen like button AuthGateSheet",
    )

    # 2. Adaptive bottomPad for BOTH comments and description sheets (+ Feed bottom bar inset)
    txt, _ = replace_once(
        txt,
        """    val feedBottomInset = if (isFeedMode) 56.dp else 0.dp
    val commentsHeight = LocalConfiguration.current.screenHeightDp.dp * 0.68f
    val panelTotal = ((state.commentsTotalCount.takeIf { state.commentsVideoId == currentTrack.id })
        ?: state.info?.commentCount)?.takeIf { it >= 0 }
    val bottomPad by animateDpAsState(
        targetValue = if (showComments) commentsHeight else if (showDescription) 460.dp else 0.dp,
        animationSpec = tween(250),
        label = "shortsDescPad",
    )""",
        """    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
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
    )""",
        "ShortsScreen adaptive bottomPad for sheets",
    )

    # 3. Position ShortsCommentsPanel ABOVE docked AppBottomBar in Feed mode
    txt, _ = replace_once(
        txt,
        """            AnimatedVisibility(
                visible = showComments,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(220)) { it },
            ) {""",
        """            AnimatedVisibility(
                visible = showComments,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .let { if (isFeedMode) it.navigationBarsPadding().padding(bottom = feedBottomInset) else it },
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(220)) { it },
            ) {""",
        "ShortsScreen comments sheet above AppBottomBar",
    )

    # 4. Description sheet height matches descriptionMaxHeight + hashtags as rounded pill balloons
    txt, _ = replace_once(
        txt,
        """                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)""",
        """                Modifier.fillMaxWidth().heightIn(max = descriptionMaxHeight).verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)""",
        "ShortsScreen description sheet height synced",
    )

    txt, _ = replace_once(
        txt,
        """                val descText = state.info?.description?.takeIf { it.isNotBlank() } ?: currentTrack.title
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(12.dp)
                ) {
                    ShortDescriptionText(descText)
                }""",
        """                val descText = state.info?.description?.takeIf { it.isNotBlank() } ?: currentTrack.title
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
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }""",
        "ShortsScreen hashtag balloon pills",
    )

    write_if_changed(p, orig, txt, changed)


def main() -> int:
    root = Path.cwd()
    if not (root / "app/src/main/kotlin/com/vztechcore/vztune").is_dir():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    created: list[str] = []
    changed: list[str] = []

    create_feed_icons(root, created)
    update_app_tab(root, changed)
    update_playback_chrome(root, changed)
    update_app_nav_host(root, changed)
    update_shorts_view_model(root, changed)
    update_shorts_screen(root, changed)

    print("=== Part 3 concluída ===")
    print(f"Arquivos criados:     {len(created)}")
    for c in created:
        print(f"  NEW  {os.path.relpath(c, root)}")
    print(f"Arquivos atualizados: {len(changed)}")
    for m in changed:
        print(f"  MOD  {os.path.relpath(m, root)}")
    if not created and not changed:
        print("Status: tudo já estava aplicado (0 alterações).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())