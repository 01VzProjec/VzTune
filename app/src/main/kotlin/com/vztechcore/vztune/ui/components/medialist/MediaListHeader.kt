/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.medialist

import com.vztechcore.vztune.ui.screens.medialist.MediaListCircleButton
import com.vztechcore.vztune.ui.screens.medialist.MediaListTab
import com.vztechcore.vztune.ui.screens.medialist.MediaListUiState

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vztechcore.vztune.R
import com.vztechcore.vztune.core.domain.search.SortOrder
import com.vztechcore.vztune.ui.components.player.DefaultPlaylistCover
import com.vztechcore.vztune.ui.components.player.PlaylistCoverPalette
import com.vztechcore.vztune.ui.components.player.PlaylistMosaic
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.actions.Sort
import com.vztechcore.vztune.ui.icons.actions.StopCircle
import com.vztechcore.vztune.ui.icons.actions.Sync
import com.vztechcore.vztune.ui.icons.media.DownloadForOffline
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.icons.player.Play
import com.vztechcore.vztune.ui.icons.player.Shuffle

@Composable
internal fun MediaListExpandedHeader(
    state: MediaListUiState,
    dominantColor: Color = Color.Black,
    allTracksDownloaded: Boolean = false,
    onBackClick: () -> Unit,
    onTabSelected: (MediaListTab) -> Unit,
    onPlayAllClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onSearchClick: () -> Unit,
    onMoreClick: () -> Unit,
    onSortClick: () -> Unit,
    onShuffleToggle: () -> Unit,
    onFavoriteClick: () -> Unit,
    onArtistClick: (() -> Unit)? = null,
) {
    // O tom da capa fica no topo; a transição termina em preto AMOLED.
    val chameleonBase = Color.Black
    val thumbnail = state.thumbnailUrl?.takeUnless { PlaylistCoverPalette.isDefaultColorToken(it) }
    val backdrop = rememberPlaylistBackdrop(thumbnail)

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(320.dp)
                .background(backdrop)
        ) {
            // Holder 1:1 por baixo da capa da playlist/album: aparece enquanto
            // a capa carrega/falha, no lugar do vazio.
            if (thumbnail.isNullOrBlank()) Image(
                painter = painterResource(R.drawable.holder),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val hasDefaultColorToken = PlaylistCoverPalette.isDefaultColorToken(state.thumbnailUrl)
            when {
                state.isLocal && !hasDefaultColorToken && !state.thumbnailUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = state.thumbnailUrl,
                        contentDescription = state.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                state.mosaicThumbnails.size >= 4 -> {
                    PlaylistMosaic(state.mosaicThumbnails)
                }
                state.isLocal -> {
                    DefaultPlaylistCover(
                        seed = state.listId,
                        coverPath = state.thumbnailUrl,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    AsyncImage(
                        model = state.thumbnailUrl,
                        contentDescription = state.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.42f),
                                0.48f to Color.Transparent,
                                0.82f to chameleonBase.copy(alpha = 0.78f),
                                1.0f to chameleonBase,
                            )
                        )
                    )
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MediaListCircleButton(AppIcons.ArrowBackIos, "Voltar", onBackClick)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Ordem igual as playlists: Lupa, Favoritar, 3 pontinhos
                    MediaListCircleButton(AppIcons.Search, "Pesquisar", onSearchClick)
                    if (state.showFavorite) {
                        MediaListCircleButton(
                            icon = if (state.isFavorite) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,
                            contentDescription = if (state.isFavorite) "Remover dos favoritos" else "Favoritar",
                            onClick = onFavoriteClick,
                        )
                    }
                    MediaListCircleButton(AppIcons.MoreVert, "Mais opções", onMoreClick)
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .offset(y = (-12).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(8.dp))

            val ownerName = (state.owner ?: state.subtitle)?.takeIf { it.isNotBlank() }
            if (!ownerName.isNullOrBlank()) {
                val isClickableOwner = !state.isLocal && onArtistClick != null
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (isClickableOwner) {
                                Modifier
                                    .clickable { onArtistClick?.invoke() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            } else {
                                Modifier
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (!state.ownerAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = state.ownerAvatarUrl,
                            contentDescription = ownerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = ownerName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.92f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            val statsText = if (state.isAlbum) {
                listOfNotNull(
                    "Álbum",
                    state.year?.takeIf { it.isNotBlank() },
                    state.trackCountLabel.takeIf { state.allTracks.isNotEmpty() },
                    state.totalDurationLabel.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
            } else {
                listOfNotNull(
                    "Playlist",
                    state.year?.takeIf { it.isNotBlank() },
                    state.trackCountLabel.takeIf { (state.originalTrackCount ?: state.allTracks.size) > 0 },
                    state.totalDurationLabel.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
            }

            if (statsText.isNotBlank()) {
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (state.showTabs) {
            MediaListTabs(state.selectedTab, onTabSelected)
            Spacer(Modifier.height(12.dp))
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF1E40AF))
                    .clickable { onPlayAllClick() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Play,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "Play",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable { onShuffleClick() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Shuffle,
                    contentDescription = "Aleatório",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (allTracksDownloaded) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.DownloadForOffline,
                        contentDescription = if (state.isAlbum) "Álbum baixado" else "Playlist baixada",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (state.isSortEnabled && state.sortOrder == SortOrder.SHUFFLE) {
                IconButton(onClick = onShuffleToggle) {
                    Icon(
                        imageVector = if (state.isShuffling) AppIcons.StopCircle else AppIcons.Sync,
                        contentDescription = "Sortear animado",
                        tint = if (state.isShuffling) Color(0xFF1E40AF) else Color.White,
                    )
                }
            }

            if (state.isSortEnabled) {
                IconButton(onClick = onSortClick) {
                    Icon(
                        AppIcons.Sort,
                        contentDescription = "Ordenar",
                        tint = Color.White,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
internal fun MediaListCollapsedHeader(
    title: String,
    thumbnailUrl: String?,
    onBackClick: () -> Unit,
    dominantColor: Color = Color.Black,
    onSearchClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    circularThumbnail: Boolean = false,
    showFavorite: Boolean = false,
    isFavorite: Boolean = false,
    onFavoriteClick: (() -> Unit)? = null,
    onShareClick: (() -> Unit)? = null,
) {
    val barTint = remember(dominantColor) {
        lerp(Color.Black, dominantColor, 0.38f)
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        barTint.copy(alpha = 0.98f),
                        barTint.copy(alpha = 0.88f),
                        Color.Transparent,
                    )
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaListCircleButton(AppIcons.ArrowBackIos, "Voltar", onBackClick)
        Spacer(Modifier.width(12.dp))
        if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(if (circularThumbnail) CircleShape else RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onSearchClick != null) {
            IconButton(onClick = onSearchClick) {
                Icon(AppIcons.Search, contentDescription = "Pesquisar", tint = Color.White)
            }
        }
        // Colapsado também fica Lupa, Favoritar, 3 pontinhos (quando tem favoritar)
        if (showFavorite && onFavoriteClick != null) {
            IconButton(onClick = onFavoriteClick) {
                Icon(
                    imageVector = if (isFavorite) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,
                    contentDescription = if (isFavorite) "Remover dos favoritos" else "Favoritar",
                    tint = if (isFavorite) Color(0xFFEF4444) else Color.White,
                )
            }
        }
        if (onShareClick != null) {
            IconButton(onClick = onShareClick) {
                Icon(AppIcons.Share, contentDescription = "Compartilhar", tint = Color.White)
            }
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick) {
                Icon(AppIcons.MoreVert, contentDescription = "Mais opções", tint = Color.White)
            }
        }
    }
}

@Composable
private fun rememberPlaylistBackdrop(url: String?): Color {
    val context = LocalContext.current
    val result by produceState<Pair<String, Color>?>(null, url) {
        value = null
        if (url.isNullOrBlank()) return@produceState
        try {
            val request = ImageRequest.Builder(context).data(url).size(48, 48).scale(coil.size.Scale.FIT).allowHardware(false).build()
            val image = context.imageLoader.execute(request) as? SuccessResult ?: return@produceState
            val bitmap = (image.drawable as? BitmapDrawable)?.bitmap ?: return@produceState
            val color = withContext(Dispatchers.Default) {
                val bins = IntArray(512)
                val reds = IntArray(512)
                val greens = IntArray(512)
                val blues = IntArray(512)
                val step = (maxOf(bitmap.width, bitmap.height) / 48).coerceAtLeast(1)
                for (y in 0 until bitmap.height step step) for (x in 0 until bitmap.width step step) {
                    val pixel = bitmap.getPixel(x, y)
                    if (android.graphics.Color.alpha(pixel) < 160) continue
                    val r = android.graphics.Color.red(pixel)
                    val g = android.graphics.Color.green(pixel)
                    val b = android.graphics.Color.blue(pixel)
                    val bin = ((r shr 5) shl 6) or ((g shr 5) shl 3) or (b shr 5)
                    bins[bin]++
                    reds[bin] += r; greens[bin] += g; blues[bin] += b
                }
                val best = bins.indices.maxByOrNull { bins[it] } ?: 0
                val count = bins[best]
                if (count == 0) Color.Black else Color(
                    (reds[best] * .64f / count).toInt(),
                    (greens[best] * .64f / count).toInt(),
                    (blues[best] * .64f / count).toInt(),
                )
            }
            value = url to color
        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
    return result?.takeIf { it.first == url }?.second ?: Color.Black
}
