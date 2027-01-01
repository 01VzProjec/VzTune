/*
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
