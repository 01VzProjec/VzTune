/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vztechcore.vztune.ui.screens.search.components

import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.vztechcore.vztune.ui.icons.actions.Delete
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.screens.search.SearchProfileVisit
import com.vztechcore.vztune.ui.screens.search.SearchVisitRow
import com.vztechcore.vztune.ui.components.AppCredits
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.navigation.Search

private val RECENT_CARD_HEIGHT = 120.dp

@Composable
fun SearchHome(
    recentTracks: List<Track>,
    history: List<String>,
    onPickTrack: (Track) -> Unit,
    onPickQuery: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
    related: List<String> = emptyList(),
    visits: List<SearchProfileVisit> = emptyList(),
    queryTimes: Map<String, Long> = emptyMap(),
    onReuseQuery: (String) -> Unit = onPickQuery,
    onOpenVisit: (SearchProfileVisit) -> Unit = {},
    onVisitPlay: (SearchProfileVisit, Boolean) -> Unit = { _, _ -> },
    onVisitFollow: (SearchProfileVisit) -> Unit = {},
    followsVisit: (SearchProfileVisit) -> kotlinx.coroutines.flow.Flow<Boolean> = { kotlinx.coroutines.flow.flowOf(false) },
) {
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        ModalBottomSheet(onDismissRequest = { confirmClear = false }, containerColor = Color(0xFF121829), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Apagar histórico de pesquisa?", style = MaterialTheme.typography.titleLarge)
                Text("Isso remove as pesquisas e os perfis visitados do histórico.")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { confirmClear = false }) { Text("Cancelar", color = Color.White) }
                    TextButton(onClick = { confirmClear = false; onClearHistory() }) { Text("Apagar", color = Color(0xFF93C5FD)) }
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 200.dp),
    ) {
        if (recentTracks.isNotEmpty()) {
            item(key = "recent_row") {
                Column(Modifier.fillMaxWidth()) {
                    SectionTitle("Tocadas recentemente")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recentTracks, key = { "r_${it.source.name}_${it.id}" }) { track ->
                            RecentTrackCard(track = track, onClick = { onPickTrack(track) })
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }

        if (history.isNotEmpty() || visits.isNotEmpty()) {
            item(key = "history_header") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { SectionTitle("Histórico de pesquisa", horizontalPadding = 0) }
                    IconButton(onClick = { confirmClear = true }) {
                        Icon(VzIcons.Delete, "Apagar histórico de pesquisa", tint = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
            val ordered = (history.map { Triple<Long, String?, SearchProfileVisit?>(queryTimes[it] ?: 0L, it, null) } +
                visits.map { Triple<Long, String?, SearchProfileVisit?>(it.visitedAt, null, it) }).sortedByDescending { it.first }
            items(ordered, key = { (_, q, v) -> if (v == null) "h_$q" else "visit:${v.key}" }) { (_, q, v) ->
                if (v != null) SearchVisitRow(v, { onOpenVisit(v) }, { onVisitPlay(v, it) }, { onVisitFollow(v) }, followsVisit)
                else if (q != null) HistoryRow(q, { onPickQuery(q) }, { onReuseQuery(q) })
            }
        }
        if (related.isNotEmpty()) {
            item(key = "related") {
                Spacer(Modifier.height(20.dp))
                SectionTitle("Talvez você também goste")
            }
            items(related, key = { "related:$it" }) { query ->
                HistoryRow(query, { onPickQuery(query) }, { onReuseQuery(query) }, suggestion = true)
            }
        }
        item(key = "credits") { AppCredits() }

        if (recentTracks.isEmpty() && history.isEmpty() && visits.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Nada por aqui ainda.\nPesquise algo pra começar :)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, horizontalPadding: Int = 16) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = horizontalPadding.dp),
    )
}

@Composable
private fun RecentTrackCard(track: Track, onClick: () -> Unit) {
    val isVideo = track.source == Source.YOUTUBE
    val cardWidth = if (isVideo) RECENT_CARD_HEIGHT * (16f / 9f) else RECENT_CARD_HEIGHT

    Column(
        Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = cardWidth, height = RECENT_CARD_HEIGHT)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HistoryRow(query: String, onPick: () -> Unit, onReuse: () -> Unit, suggestion: Boolean = false) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onPick)
        .padding(start = 16.dp, end = 8.dp, top = if (suggestion) 6.dp else 3.dp, bottom = if (suggestion) 6.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!suggestion) {
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                Icon(HistoryGlyph, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(query, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = if (suggestion) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
        IconButton(onClick = onReuse, modifier = Modifier.size(48.dp)) {
            Icon(ReuseGlyph, "Colocar na busca", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

private fun glyph(name: String, viewport: Float, data: String) =
    ImageVector.Builder(name, 24.dp, 24.dp, viewport, viewport).apply {
        addPath(pathData = PathParser().parsePathString(data).toNodes(), fill = SolidColor(Color.White))
    }.build()

// SVG Repo 537938, SVG Repo License.
private val HistoryGlyph by lazy { glyph("History", 1024f, "M314.2656 444.3136H132.4032c-28.2624 0-51.2-22.9376-51.2-51.2s22.9376-51.2 51.2-51.2h181.8624c28.2624 0 51.2 22.9376 51.2 51.2s-22.9376 51.2-51.2 51.2zM132.4032 444.3136c-28.2624 0-51.2-22.9376-51.2-51.2V211.2512c0-28.2624 22.9376-51.2 51.2-51.2s51.2 22.9376 51.2 51.2v181.8624c0 28.2624-22.9376 51.2-51.2 51.2zM528.4864 940.9536c-142.0288 0-273.8176-70.656-352.5632-189.0304a51.1488 51.1488 0 1 1 85.1968-56.6272c59.6992 89.8048 159.6416 143.36 267.264 143.36 176.8448 0 320.7168-143.872 320.7168-320.7168S705.2288 197.2224 528.384 197.2224c-135.3728 0-256.8192 85.6064-302.2848 213.0944a51.21024 51.21024 0 0 1-96.4608-34.4064C189.5424 207.7696 349.696 94.72 528.384 94.72c233.2672 0 423.1168 189.8496 423.1168 423.1168S761.6512 940.9536 528.384 940.9536zM632.0128 630.8864H494.08c-28.2624 0-51.2-22.9376-51.2-51.2V364.1344c0-28.2624 22.9376-51.2 51.2-51.2s51.2 22.9376 51.2 51.2v164.352h86.7328c28.2624 0 51.2 22.9376 51.2 51.2s-22.9376 51.2-51.2 51.2z") }
// Eva Icons (MIT), SVG Repo 305449.
private val ReuseGlyph by lazy { glyph("DiagonalArrowLeftUp", 24f, "M17.71 16.29L9.42 8H15a1 1 0 0 0 0-2H7.05a1 1 0 0 0-1 1v8a1 1 0 0 0 1 1H7a1 1 0 0 0 1-1V9.45l8.26 8.26a1 1 0 0 0 1.42 0 1 1 0 0 0 .03-1.42z") }
