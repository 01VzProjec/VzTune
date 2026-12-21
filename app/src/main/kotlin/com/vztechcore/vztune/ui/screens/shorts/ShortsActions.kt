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
import com.vztechcore.vztune.ui.components.feedback.VzLoading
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
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.components.cards.formatViewsCompact
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.feedback.VzInfoBarHost
import com.vztechcore.vztune.ui.components.feedback.VzInfoCenter
import com.vztechcore.vztune.ui.components.auth.VzAuthGateSheet
import com.vztechcore.vztune.ui.components.comments.ShortsCommentsPanel
import com.vztechcore.vztune.ui.components.comments.ShortReplyBatch
import com.vztechcore.vztune.ui.components.comments.ShortCommentSession
import com.vztechcore.vztune.ui.components.comments.ShortAuthorProfile
import com.vztechcore.vztune.ui.components.comments.VzComment
import com.vztechcore.vztune.ui.components.comments.vzShortCount
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.vztechcore.vztune.ui.components.auth.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.components.subscribe.VzSubscribeButton
import com.vztechcore.vztune.ui.components.comments.sampleCommentsFor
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

@Composable
internal fun ShortActionLabeled(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(28.dp))
        if (label.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
internal fun QualityModeRow(mode: String, title: String, subtitle: String, current: String, onSelect: (String) -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onSelect(mode); onDone() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = current == mode,
            onClick = { onSelect(mode); onDone() },
            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF60A5FA), unselectedColor = Color.White.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
        }
    }
}

@Composable
internal fun DescStatColumn(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

internal fun shortAgo(text: String?): String {
    val t = text?.trim().orEmpty()
    if (t.isBlank()) return "—"
    return t.removePrefix("há ")
        .replace(" horas", " h").replace(" hora", " h")
        .replace(" minutos", " min").replace(" minuto", " min")
        .replace(" dias", " d").replace(" dia", " d")
        .replace(" semanas", " sem").replace(" semana", " sem")
        .replace(" meses", " mês").replace(" mês", " mês")
        .replace(" anos", " a").replace(" ano", " a")
}

@Composable
internal fun ShortDescriptionText(text: String) {
    // Antes: regex proprio so p/ hashtag + URL direto. Agora: mesmo sistema do canal.
    // URL marinho + sheet, email/nick azul claro copia, telefone verde copia WhatsApp.
    VzDescriptionText(text = text)
}


@Composable
internal fun ShortsCircleButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun ShortAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun DescStatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.width(180.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

internal fun formatPlainCount(n: Long?): String {
    if (n == null || n <= 0L) return "—"
    return String.format("%,d", n).replace(',', '.')
}

@Composable
private fun rememberHashtagText(text: String): AnnotatedString = remember(text) {
    buildAnnotatedString {
        var last = 0
        Regex("#[A-Za-z0-9_À-ÿ]+").findAll(text).forEach { m ->
            if (m.range.first > last) append(text.substring(last, m.range.first))
            withStyle(SpanStyle(color = HashtagBlue)) { append(m.value) }
            last = m.range.last + 1
        }
        if (last < text.length) append(text.substring(last))
    }
}
