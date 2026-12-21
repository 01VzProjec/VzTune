/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Reuses the app icon and the library's platform assets, including the combined remote badge.
package com.vztechcore.vztune.ui.components.badges

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.R

/** Remote means the cache did not establish which surface owns the playlist. */
internal enum class ArtistPlatform(val label: String) {
    VZTUBE("VzTube"), YOUTUBE("YouTube"), YT_MUSIC("YT Music"), REMOTE("YouTube / YT Music"),
}

@Composable
internal fun PlatformBadge(platform: ArtistPlatform, modifier: Modifier = Modifier) {
    when (platform) {
        ArtistPlatform.VZTUBE -> {
            val context = LocalContext.current
            val icon = remember(context) { context.packageManager.getApplicationIcon(context.applicationInfo) }
            AsyncImage(model = icon, contentDescription = null, modifier = modifier.size(24.dp))
        }
        ArtistPlatform.YOUTUBE -> Image(painterResource(R.drawable.vz_library_youtube), null, modifier.size(24.dp))
        ArtistPlatform.YT_MUSIC -> Image(painterResource(R.drawable.vz_library_youtube_music), null, modifier.size(24.dp))
        ArtistPlatform.REMOTE -> Box(modifier.size(width = 39.dp, height = 24.dp)) {
            Image(painterResource(R.drawable.vz_library_youtube), null,
                Modifier.align(Alignment.CenterStart).size(24.dp))
            Image(painterResource(R.drawable.vz_library_youtube_music), null,
                Modifier.align(Alignment.CenterEnd).size(23.dp))
        }
    }
}
