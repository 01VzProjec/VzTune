/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Joins artist catalog tracks with exact video-ID matches in local and active-account playlists.
package com.vztechcore.vztune.ui.screens.artist

import com.vztechcore.vztune.ui.components.badges.ArtistPlatform

import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.LocalPlaylist
import com.vztechcore.vztune.data.auth.AccountState

data class ArtistLibraryUsage(val track: Track, val locations: List<ArtistLibraryLocation>)
data class ArtistLibraryLocation(
    val key: String, val title: String, val origin: String,
    val thumbnail: String? = null, val isLike: Boolean = false,
)

internal val ArtistLibraryLocation.platform: ArtistPlatform
    get() = when (origin) {
        "VzTune" -> ArtistPlatform.VZTUBE
        "YouTube" -> ArtistPlatform.YOUTUBE
        "YouTube Music" -> ArtistPlatform.YT_MUSIC
        else -> ArtistPlatform.REMOTE
    }

internal fun buildArtistLibraryUsage(catalog: List<Track>, favorites: List<Track>, playlists: List<LocalPlaylist>, account: AccountState): List<ArtistLibraryUsage> {
    // Both supported sources share YouTube video IDs; different uploads remain separate.
    val index = catalog.filter { it.id.isNotBlank() }.associateBy { it.id }
    val matches = linkedMapOf<String, LinkedHashMap<String, ArtistLibraryLocation>>()
    fun add(id: String, place: ArtistLibraryLocation) {
        if (id in index) matches.getOrPut(id) { linkedMapOf() }[place.key] = place
    }
    favorites.forEach { add(it.id, ArtistLibraryLocation("favorite", "Favoritos", "VzTune", isLike = true)) }
    playlists.forEach { playlist ->
        // Prefer the user's cover and fall back to artwork already used by the playlist.
        val place = ArtistLibraryLocation("local:${playlist.id}", playlist.name, "VzTune",
            thumbnail = playlist.coverPath?.takeIf { it.isNotBlank() } ?: playlist.mosaic.firstOrNull())
        playlist.tracks.mapNotNull { it.toTrack() }.forEach { add(it.id, place) }
    }
    if (account.isLoggedIn) {
        account.likedVideoIds.forEach { add(it, ArtistLibraryLocation("yt-liked", "Curtidos", "YouTube", isLike = true)) }
        account.likedMusicIds.forEach { add(it, ArtistLibraryLocation("music-liked", "Curtidas", "YouTube Music", isLike = true)) }
        account.myPlaylists.forEach { playlist ->
            val place = ArtistLibraryLocation("account:${playlist.id.removePrefix("VL")}",
                playlist.title.ifBlank { "Playlist sem nome disponível" }, "Conta YouTube", thumbnail = playlist.thumbnailUrl)
            playlist.videoIds.forEach { add(it, place) }
        }
    }
    return index.mapNotNull { (id, track) -> matches[id]?.let { ArtistLibraryUsage(track, it.values.toList()) } }
}
