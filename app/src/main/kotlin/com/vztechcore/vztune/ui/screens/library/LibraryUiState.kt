/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.actions.StarOutline
import com.vztechcore.vztune.ui.icons.media.CloudDownload
import com.vztechcore.vztune.ui.icons.media.Download
import com.vztechcore.vztune.ui.icons.media.Groups
import com.vztechcore.vztune.ui.icons.media.PlaylistAdd
import com.vztechcore.vztune.ui.icons.media.TrendingUp
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicFilled

/** The five tabs of the Library screen. */
enum class LibraryTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Sua biblioteca", AppIcons.LibraryMusicFilled),
    VZTUNE("Playlists do VzTube", AppIcons.StarOutline),
    YOUTUBE("Suas playlists do YouTube", AppIcons.PlaylistAdd),
    MY_PLAYLISTS("Suas playlists", AppIcons.PlaylistAdd),
    FAVORITES("Playlists favoritadas", AppIcons.FavoriteOutline),
    DOWNLOADS("Playlists baixadas", AppIcons.Download),
}

/** The four shortcut cards on top of "Sua biblioteca"; each one opens its own list. */
enum class LibraryShortcut(val label: String, val icon: ImageVector, val accent: Color) {
    FAVORITES("Favoritos", AppIcons.FavoriteFilled, Color(0xFFEC4899)),
    MOST_PLAYED("Mais visualizados", AppIcons.TrendingUp, Color(0xFF8B5CF6)),
    FOLLOWED("Inscrito", AppIcons.Groups, Color(0xFF38BDF8)),
    DOWNLOADS("Baixados", AppIcons.CloudDownload, Color(0xFF10B981)),
    CACHE("Cache", AppIcons.CloudDownload, Color(0xFF75C8FF)),
    SOUNDS("Sons salvos", AppIcons.LibraryMusicFilled, Color(0xFF9DB7FF)),
}

/** One playlist card of the Library grids (local, favorite or downloaded). */
data class LibraryPlaylistItem(
    val id: String,
    val title: String,
    val subtitle: String?,
    val imageUrl: String?,
    val mosaic: List<String> = emptyList(),
    val isAlbum: Boolean = false,
    val sourceName: String? = null,
)

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.OVERVIEW,
    val recentTracks: List<Track> = emptyList(),
    val myPlaylists: List<LibraryPlaylistItem> = emptyList(),
    val favoritePlaylists: List<LibraryPlaylistItem> = emptyList(),
    val downloadedPlaylists: List<LibraryPlaylistItem> = emptyList(),
    val vzTubePlaylists: List<LibraryPlaylistItem> = emptyList(),
    val youtubePlaylists: List<LibraryPlaylistItem> = emptyList(),
    val youtubeConnected: Boolean = false,
    val previews: Map<LibraryShortcut, LibraryPreview> = emptyMap(),
)

data class LibraryPreview(val count: Int, val thumbs: List<String>, val detail: String? = null)
