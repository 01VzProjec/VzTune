#!/usr/bin/env python3
"""
Part 5:
  1. Exclusive, instant top volume bar: intercept KEYCODE_VOLUME_UP/DOWN in MainActivity
     without FLAG_SHOW_UI so Android's native volume slider is suppressed and ReelsVolumeBar
     updates synchronously with near-zero delay (ContentObserver kept as fallback).
  2. Hold left or right side of the screen (30% each side) for 2x playback speed in Feed & Shorts,
     with subtle "2x" indicator while held and automatic restore on release.
  3. Clickable #hashtag balloon pills -> new Routes.HashtagShorts page:
     - Left-aligned back button + clicked #hashtag title.
     - Reuses existing ShortCard & ShortsOptionsSheet in a 3-column infinite grid.
     - Shows VzTechCore Loading() when loading / paginating.
     - Opening a card launches ShortsScreen with the full hashtag list (swipeable + batch prefetch).
     - Pauses Feed/Short when opening hashtag page and resumes on return.
     - Immediately clears temporary ShortsCacheHolder entries for those hashtag videos when exiting
       the hashtag page (instead of waiting 30 minutes).

Run from the VzTune repository root (after Parts 1, 2, 3, and 4):
    python3 edit_part5_volume_2x_hashtag.py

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
        raise RuntimeError(f"Trecho não encontrado ({label}). Verifique se as Partes 1–4 foram aplicadas.")
    if count > 1:
        raise RuntimeError(f"Trecho ambíguo ({count}x) em {label}.")
    return text.replace(old, new, 1), True


def write_if_changed(path: Path, old: str, new: str, changed: list[str]) -> None:
    if new != old:
        path.write_text(new, encoding="utf-8")
        changed.append(str(path))


def update_main_activity(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/MainActivity.kt"
    orig = p.read_text(encoding="utf-8")
    if "onVolumeKeyIntercept" in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "import android.os.Bundle\n",
        "import android.os.Bundle\nimport android.view.KeyEvent\n",
        "MainActivity KeyEvent import",
    )
    txt, _ = replace_once(
        txt,
        "    private var onShortsPiPStopped: (() -> Unit)? = null\n",
        """    private var onShortsPiPStopped: (() -> Unit)? = null
    internal var onVolumeKeyIntercept: ((Int) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val interceptor = onVolumeKeyIntercept
        if (interceptor != null &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
             event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                return interceptor(event.keyCode)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
""",
        "MainActivity dispatchKeyEvent volume interceptor",
    )
    write_if_changed(p, orig, txt, changed)


def update_routes(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/Routes.kt"
    orig = p.read_text(encoding="utf-8")
    if "data class HashtagShorts(" in orig:
        return
    txt, _ = replace_once(
        orig,
        "    @Serializable data object Login\n",
        """    @Serializable data class HashtagShorts(val tag: String)
    @Serializable data object Login
""",
        "Routes.HashtagShorts",
    )
    write_if_changed(p, orig, txt, changed)


def update_shorts_cache_holder(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsCacheHolder.kt"
    orig = p.read_text(encoding="utf-8")
    if "fun clearAllForIds(" in orig:
        return
    txt, _ = replace_once(
        orig,
        "    fun clearFor(id: String) { infoCache.remove(id); infoCacheAt.remove(id) }\n",
        """    fun clearFor(id: String) { infoCache.remove(id); infoCacheAt.remove(id) }
    fun clearAllForIds(ids: Collection<String>) {
        ids.forEach { id ->
            infoCache.remove(id)
            infoCacheAt.remove(id)
        }
    }
""",
        "ShortsCacheHolder clearAllForIds",
    )
    write_if_changed(p, orig, txt, changed)


def create_hashtag_shorts_screen(root: Path, created: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/HashtagShortsScreen.kt"
    code = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vztechcore.vztune.ui.screens.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.data.prefs.store.FavoriteTracksStore
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import com.vztechcore.vztune.ui.components.cards.ShortCard
import com.vztechcore.vztune.ui.components.cards.ShortsOptionsSheet
import com.vztechcore.vztune.ui.components.feedback.Loading
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import com.vztechcore.vztune.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HashtagShortsUiState(
    val tag: String = "",
    val items: List<Track> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class HashtagShortsViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val favoriteTracksStore: FavoriteTracksStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<Routes.HashtagShorts>()
    private val normalizedTag: String = route.tag.trim().let {
        if (it.startsWith("#")) it else "#$it"
    }
    private val searchId = "hashtag:${normalizedTag.lowercase()}"
    private val loadedIds = mutableSetOf<String>()
    private var pageIndex = 0
    private var cleared = false

    private val _state = MutableStateFlow(HashtagShortsUiState(tag = normalizedTag))
    val uiState: StateFlow<HashtagShortsUiState> = _state.asStateFlow()

    init {
        load(initial = true)
    }

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        load(initial = false)
    }

    fun retry() {
        load(initial = _state.value.items.isEmpty())
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            favoriteTracksStore.toggle(track.copy(libraryKind = LibraryMediaKind.SHORT))
        }
    }

    private fun load(initial: Boolean) {
        _state.update {
            it.copy(
                isLoading = initial && it.items.isEmpty(),
                isLoadingMore = !initial,
                error = null,
            )
        }
        viewModelScope.launch {
            val res = runCatching {
                youTubeRepository.searchShorts(
                    query = normalizedTag,
                    loadMore = pageIndex > 0,
                    pageSize = 30,
                    searchId = searchId,
                )
            }.getOrNull()

            if (res == null) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = if (it.items.isEmpty()) "Não foi possível carregar os Shorts." else null,
                    )
                }
                return@launch
            }

            pageIndex++
            val newTracks = res.items.map { it.track }.filter { it.id.isNotBlank() && it.id !in loadedIds }
            newTracks.forEach { loadedIds.add(it.id) }
            _state.update { st ->
                val merged = st.items + newTracks
                st.copy(
                    items = merged,
                    isLoading = false,
                    isLoadingMore = false,
                    hasMore = res.hasMore && (newTracks.isNotEmpty() || res.items.isNotEmpty()),
                    error = if (merged.isEmpty()) "Nenhum Short encontrado para $normalizedTag." else null,
                )
            }
        }
    }

    /** Limpa imediatamente o cache temporário dos Shorts buscados nesta página de hashtag. */
    fun clearTempCache() {
        if (cleared) return
        cleared = true
        if (loadedIds.isNotEmpty()) {
            ShortsCacheHolder.clearAllForIds(loadedIds)
            loadedIds.clear()
        }
    }

    override fun onCleared() {
        clearTempCache()
        super.onCleared()
    }
}

@Composable
fun HashtagShortsScreen(
    state: HashtagShortsUiState,
    favoriteKeys: Set<String>,
    onBackClick: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onShortClick: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    var optionsFor by remember { mutableStateOf<Track?>(null) }
    val gridState = rememberLazyGridState()

    val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
    LaunchedEffect(lastVisible, state.items.size, state.hasMore, state.isLoadingMore) {
        if (state.items.isNotEmpty() && state.hasMore && !state.isLoadingMore && lastVisible >= state.items.size - 6) {
            onLoadMore()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackClick) {
                Icon(AppIcons.ArrowBackIos, contentDescription = "Voltar", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = state.tag,
                style = MaterialTheme.typography.titleLarge,
                color = HashtagBlue,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when {
            state.isLoading && state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Carregando ${state.tag}...", color = Color.White.copy(alpha = 0.75f))
                        Spacer(Modifier.height(12.dp))
                        Loading(modifier = Modifier.size(120.dp))
                    }
                }
            }
            state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                        Text(state.error ?: "Nenhum Short encontrado.", color = Color.White.copy(alpha = 0.85f))
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onRetry) {
                            Text("Tentar de novo", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                ) {
                    itemsIndexed(state.items, key = { idx, t -> "${t.id}_$idx" }) { _, track ->
                        ShortCard(
                            track = track,
                            onClick = { onShortClick(track) },
                            onMoreClick = { optionsFor = track },
                        )
                    }
                    if (state.isLoadingMore) {
                        item(span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Loading(modifier = Modifier.size(96.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    optionsFor?.let { track ->
        val isFav = StoredTrack.from(track.copy(libraryKind = LibraryMediaKind.SHORT)).key in favoriteKeys
        ShortsOptionsSheet(
            track = track,
            isFavorite = isFav,
            onToggleFavorite = onToggleFavorite,
            onDismiss = { optionsFor = null },
        )
    }
}
"""
    if not p.exists() or p.read_text(encoding="utf-8") != code:
        p.write_text(code, encoding="utf-8")
        created.append(str(p))


def update_shorts_screen(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
    orig = p.read_text(encoding="utf-8")
    if "isHolding2x" in orig and "onOpenHashtag" in orig:
        return
    txt = orig

    # Import KeyEvent and MainActivity if missing
    if "import android.view.KeyEvent\n" not in txt:
        txt, _ = replace_once(
            txt,
            "import android.view.WindowManager\n",
            "import android.view.KeyEvent\nimport android.view.WindowManager\n",
            "ShortsScreen KeyEvent import",
        )
    if "import com.vztechcore.vztune.MainActivity\n" not in txt:
        txt, _ = replace_once(
            txt,
            "import com.vztechcore.vztune.core.domain.music.Track\n",
            "import com.vztechcore.vztune.MainActivity\nimport com.vztechcore.vztune.core.domain.music.Track\n",
            "ShortsScreen MainActivity import",
        )

    # Add onOpenHashtag param
    txt, _ = replace_once(
        txt,
        "    isFeedMode: Boolean = false,\n)",
        "    isFeedMode: Boolean = false,\n    onOpenHashtag: (String) -> Unit = {},\n)",
        "ShortsScreen onOpenHashtag param",
    )

    # Add isHolding2x state
    txt, _ = replace_once(
        txt,
        "    var cueVisible by remember { mutableStateOf(false) }\n",
        "    var cueVisible by remember { mutableStateOf(false) }\n    var isHolding2x by remember { mutableStateOf(false) }\n",
        "ShortsScreen isHolding2x state",
    )

    # Restore playback speed on dispose if holding 2x
    txt, _ = replace_once(
        txt,
        """        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }""",
        """        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (isHolding2x) {
                isHolding2x = false
                player.setPlaybackSpeed(state.speed)
            }
        }""",
        "ShortsScreen restore speed on dispose",
    )

    # Edge long-press 2x in gestureModifier
    txt, _ = replace_once(
        txt,
        """        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { onTogglePlayPause() },
                onDoubleTap = { scale = 1f; offset = Offset.Zero },
            )
        }""",
        """        .pointerInput(state.speed) {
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
        }""",
        "ShortsScreen edge hold 2x gesture",
    )

    # Show subtle "2x" badge near top while holding
    txt, _ = replace_once(
        txt,
        """            ReelsVolumeBar(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp, start = 20.dp, end = 20.dp),
            )""",
        """            AnimatedVisibility(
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
            )""",
        "ShortsScreen 2x indicator badge",
    )

    # Make hashtag balloon pills clickable -> open HashtagShorts screen
    txt, _ = replace_once(
        txt,
        """                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.1f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),""",
        """                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.1f))
                                    .clickable {
                                        showDescription = false
                                        onOpenHashtag(tag)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),""",
        "ShortsScreen clickable hashtag pills",
    )

    # Upgrade ReelsVolumeBar to intercept hardware volume keys directly (no native popup, instant response)
    txt, _ = replace_once(
        txt,
        """    DisposableEffect(context, audioManager) {
        if (audioManager == null) {
            return@DisposableEffect onDispose {}
        }
        var lastVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (cur != lastVol) {
                    lastVol = cur
                    fraction = (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                    changeToken++
                }
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer,
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }""",
        """    DisposableEffect(context, audioManager) {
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
    }""",
        "ShortsScreen instant hardware volume intercept",
    )

    # Snappier animation duration (45ms instead of 120ms)
    txt, _ = replace_once(
        txt,
        "animationSpec = tween(durationMillis = 120),",
        "animationSpec = tween(durationMillis = 45),",
        "ShortsScreen ReelsVolumeBar snappy duration",
    )

    write_if_changed(p, orig, txt, changed)


def update_app_nav_host(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    orig = p.read_text(encoding="utf-8")
    if "composable<Routes.HashtagShorts>" in orig:
        return
    txt = orig

    # Imports
    txt, _ = replace_once(
        txt,
        "import com.vztechcore.vztune.ui.screens.shorts.ShortsFeed\n",
        """import com.vztechcore.vztune.ui.screens.shorts.HashtagShortsScreen
import com.vztechcore.vztune.ui.screens.shorts.HashtagShortsViewModel
import com.vztechcore.vztune.ui.screens.shorts.ShortsFeed
""",
        "AppNavHost HashtagShorts imports",
    )

    # Treat HashtagShorts as detail screen (hide bottom bar)
    txt, _ = replace_once(
        txt,
        "    val isDetailScreen = isMediaListScreen || isArtistScreen || isArtistListScreen || isLibraryListScreen || isDownloadsScreen || isLoginScreen\n",
        """    val isHashtagShortsScreen = backStackEntry?.destination?.hasRoute<Routes.HashtagShorts>() == true
    val isDetailScreen = isMediaListScreen || isArtistScreen || isArtistListScreen || isLibraryListScreen || isDownloadsScreen || isLoginScreen || isHashtagShortsScreen
""",
        "AppNavHost isHashtagShortsScreen detail flag",
    )

    # Wire onOpenHashtag in Routes.Feed ShortsScreen
    txt, _ = replace_once(
        txt,
        """                            commentPosting = state.commentPosting,
                            isFeedMode = true,
                        )""",
        """                            commentPosting = state.commentPosting,
                            isFeedMode = true,
                            onOpenHashtag = { tag ->
                                vm.pauseAndRememberPosition()
                                navController.navigate(Routes.HashtagShorts(tag = tag))
                            },
                        )""",
        "AppNavHost Feed onOpenHashtag",
    )

    # Wire onOpenHashtag in Routes.Shorts ShortsScreen
    txt, _ = replace_once(
        txt,
        """            onLikeComment = vm::toggleShortCommentLike,
            commentPosting = state.commentPosting,
        )""",
        """            onLikeComment = vm::toggleShortCommentLike,
            commentPosting = state.commentPosting,
            onOpenHashtag = { tag ->
                vm.pauseAndRememberPosition()
                navController.navigate(Routes.HashtagShorts(tag = tag))
            },
        )""",
        "AppNavHost Shorts onOpenHashtag",
    )

    # Register composable<Routes.HashtagShorts>
    txt, _ = replace_once(
        txt,
        """                                composable<Routes.Login> {""",
        """                composable<Routes.HashtagShorts> {
                    ScreenSlideIn(fromLeft = false) {
                        val vm: HashtagShortsViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        HashtagShortsScreen(
                            state = state,
                            favoriteKeys = favoriteKeys,
                            onBackClick = {
                                vm.clearTempCache()
                                navController.popBackStack()
                            },
                            onLoadMore = vm::loadMore,
                            onRetry = vm::retry,
                            onToggleFavorite = vm::toggleFavorite,
                            onShortClick = { track ->
                                val idx = state.items.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                navController.navigate(
                                    Routes.Shorts(
                                        feedKey = ShortsFeed.put(state.items),
                                        startIndex = idx,
                                        channelId = "",
                                        channelName = track.artist,
                                        channelAvatarUrl = track.channelAvatarUrl,
                                    )
                                )
                            },
                        )
                    }
                }
                                composable<Routes.Login> {""",
        "AppNavHost register Routes.HashtagShorts",
    )

    write_if_changed(p, orig, txt, changed)


def main() -> int:
    root = Path.cwd()
    if not (root / "app/src/main/kotlin/com/vztechcore/vztune").is_dir():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    created: list[str] = []
    changed: list[str] = []

    update_main_activity(root, changed)
    update_routes(root, changed)
    update_shorts_cache_holder(root, changed)
    create_hashtag_shorts_screen(root, created)
    update_shorts_screen(root, changed)
    update_app_nav_host(root, changed)

    print("=== Part 5 concluída ===")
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