/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Shows all matching tracks and opens a read-only bottom sheet of their saved locations.
package com.vztechcore.vztune.ui.screens.artist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.components.cards.TrackListRow
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistLibraryUsageScreen(artist: String, entries: List<ArtistLibraryUsage>, onBack: () -> Unit) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = entries.firstOrNull { it.track.id == selectedId }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(VzIcons.ArrowBackIos, "Voltar", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text("Usando em sua biblioteca", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text(artist, color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (entries.isEmpty()) Text("Nenhuma faixa encontrada.", Modifier.padding(16.dp), color = Color.LightGray)
        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
            items(entries, key = { it.track.id }) { entry ->
                val open = { selectedId = entry.track.id }
                TrackListRow(track = entry.track, onClick = open, onMoreClick = open)
            }
        }
    }
    if (selected != null) ModalBottomSheet(onDismissRequest = { selectedId = null }, containerColor = Color(0xFF121829), contentColor = Color.White) {
        Text(selected.track.title, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            items(selected.locations, key = { it.key }) { place ->
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Text(place.title, color = Color.White)
                    Text(place.origin, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
