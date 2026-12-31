/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.cards

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Playlist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.R
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.player.MediaThumbnail
import com.vztechcore.vztune.ui.components.player.ThumbnailShape
import com.vztechcore.vztune.ui.components.player.playbackOf
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.player.PlayArrow
import com.vztechcore.vztune.ui.icons.media.Lists
import com.vztechcore.vztune.ui.icons.media.PlaylistAdd
import com.vztechcore.vztune.ui.icons.actions.PlayNext
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.AddToQueue

fun formatViewCount(count: Long?): String? {
    if (count == null || count <= 0) return null
    if (count == 1L) return "1 visualização"
    return when {
        count < 1_000 -> "$count visualizações"
        count < 1_000_000 -> formatOneDecimal(count / 1_000.0) + " mil visualizações"
        count < 1_000_000_000 -> {
            val v = count / 1_000_000.0
            val base = formatOneDecimal(v)
            if (v < 1.05) base + " milhão visualizações" else base + " milhões visualizações"
        }
        else -> formatOneDecimal(count / 1_000_000_000.0) + " bilhões visualizações"
    }
}

private fun formatOneDecimal(v: Double): String {
    val s = "%.1f".format(v).replace(".", ",")
    return if (s.endsWith(",0")) s.dropLast(2) else s
}

/** Duração "m:ss" / "h:mm:ss" pra bolha da thumbnail. Null quando não sabe. */
fun formatDurationLabel(seconds: Long): String? {
    if (seconds <= 0) return null
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "1,2 mi visualizações • há 2 dias" (o que existir dos dois). */
/** Views compactas pros cards: "534", "1,2 mil", "1,2 mi", "1,2 bi" (sem a palavra visualizacoes). */
fun formatViewsCompact(count: Long?): String? {
    if (count == null || count <= 0) return null
    return when {
        count < 1_000 -> "$count"
        count < 1_000_000 -> formatOneDecimal(count / 1_000.0) + " mil"
        count < 1_000_000_000 -> formatOneDecimal(count / 1_000_000.0) + " mi"
        else -> formatOneDecimal(count / 1_000_000_000.0) + " bi"
    }
}

fun videoViewsDate(track: Track): String? {
    val views = formatViewsCompact(track.viewCount)
    val date = track.publishedText?.takeIf { it.isNotBlank() }
    return listOfNotNull(views, date).joinToString(" • ").takeIf { it.isNotBlank() }
}

fun videoMetaLine(track: Track): String? = videoViewsDate(track)

/** Bolha preta com a duração total do vídeo (canto da thumbnail decidido pelo pai). */
@Composable
fun DurationBubble(seconds: Long, modifier: Modifier = Modifier) {
    val label = formatDurationLabel(seconds) ?: return
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
