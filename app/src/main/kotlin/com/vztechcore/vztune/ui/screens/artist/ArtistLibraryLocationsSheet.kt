/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Shows verified likes and playlist memberships in a read-only, scrolling bottom sheet.
package com.vztechcore.vztune.ui.screens.artist

import com.vztechcore.vztune.ui.components.badges.ArtistPlatform
import com.vztechcore.vztune.ui.components.badges.PlatformBadge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistLibraryLocationsSheet(entry: ArtistLibraryUsage, onDismiss: () -> Unit) {
    val likes = remember(entry.locations) { entry.locations.filter { it.isLike }.map { it.platform }.distinct() }
    val rows = remember(entry.locations) { entry.locations.filterNot { it.isLike }.chunked(2) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF121829), contentColor = Color.White) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "title") {
                Text(entry.track.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (likes.isNotEmpty()) item(key = "likes") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.10f)).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Curtidas", style = MaterialTheme.typography.titleMedium)
                    if (ArtistPlatform.VZTUBE in likes) PlatformLabel(ArtistPlatform.VZTUBE)
                    val both = ArtistPlatform.YOUTUBE in likes && ArtistPlatform.YT_MUSIC in likes
                    if (both) PlatformLabel(ArtistPlatform.REMOTE, "YouTube e YT Music")
                    else likes.filter { it != ArtistPlatform.VZTUBE }.forEach { PlatformLabel(it) }
                }
            }
            if (rows.isNotEmpty()) item(key = "playlists") { Text("Playlists", style = MaterialTheme.typography.titleMedium) }
            items(rows, key = { it.first().key }) { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { place -> ArtistLibraryPlaylistCard(place, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Square real artwork, with a platform mark underneath and a fallback if no cover is known. */
@Composable
private fun ArtistLibraryPlaylistCard(place: ArtistLibraryLocation, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            PlatformBadge(place.platform)
            if (!place.thumbnail.isNullOrBlank()) {
                AsyncImage(model = place.thumbnail, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Text(place.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        PlatformLabel(place.platform)
    }
}

@Composable
private fun PlatformLabel(platform: ArtistPlatform, label: String = platform.label) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PlatformBadge(platform)
        Text(label, color = Color.LightGray, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
