/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.artist

import com.vztechcore.vztune.core.domain.music.VerifiedKind
import com.vztechcore.vztune.core.domain.music.Album
import com.vztechcore.vztune.core.domain.music.Artist
import com.vztechcore.vztune.core.domain.music.BrowseRef
import com.vztechcore.vztune.core.domain.music.Playlist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.youtube.ChannelAboutInfo

data class ArtistUiState(
    val artistId: String,
    val name: String,
    val channelHandle: String? = null,
    val thumbnailUrl: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val subscribers: String? = null,
    val views: String? = null,
    val description: String? = null,
    val debugLog: String? = null,
    val topSongs: List<Track> = emptyList(),
    val songsMore: BrowseRef? = null,
    val albums: List<Album> = emptyList(),
    val albumsMore: BrowseRef? = null,
    val singles: List<Album> = emptyList(),
    val singlesMore: BrowseRef? = null,
    val videos: List<Track> = emptyList(),

    val shorts: List<Track> = emptyList(),
    val channelPlaylists: List<Playlist> = emptyList(),
    val bannerUrl: String? = null,

    val videoCountText: String? = null,
    val playlistsLabel: String? = null,
    val about: ChannelAboutInfo? = null,

    val initialTab: Int = 0,

    val selectedChannelTab: Int = 0,

    val channelScrollIndexByTab: Map<Int, Int> = emptyMap(),
    val channelScrollOffsetByTab: Map<Int, Int> = emptyMap(),

    val channelVideosHasMore: Boolean = false,
    val channelPlaylistsHasMore: Boolean = false,
    val channelShortsHasMore: Boolean = false,
    val isLoadingMoreChannelShorts: Boolean = false,
    val isSubscribedYouTube: Boolean = false,
    val isLoadingMoreChannelPlaylists: Boolean = false,
    val isLoadingMoreChannelVideos: Boolean = false,
    val isYouTubeChannel: Boolean = false,
    val videosMore: BrowseRef? = null,
    val featured: List<Playlist> = emptyList(),
    val featuredMore: BrowseRef? = null,
    val relatedArtists: List<Artist> = emptyList(),
    val isFollowing: Boolean = false,

    val foundProfiles: List<Artist> = emptyList(),
    val isLoadingFoundProfiles: Boolean = true,

    val hasMoreVideos: Boolean = false,
    val hasMorePlaylists: Boolean = false,
    val isLoadingMoreVideos: Boolean = false,
    val isLoadingMorePlaylists: Boolean = false,
    val monthlyListeners: String? = null,
    val subscriptionChannelId: String? = null,
    val livePerformances: List<Track> = emptyList(),
    val libraryUsage: List<ArtistLibraryUsage> = emptyList(),
    val verifiedKind: VerifiedKind = VerifiedKind.NONE,
) {

    val foundArtists: List<Artist>
        get() = foundProfiles.filter { it.source == Source.YOUTUBE_MUSIC }

    val foundChannels: List<Artist>
        get() = foundProfiles.filter { it.source == Source.YOUTUBE }

    val statsLabel: String
        get() = listOfNotNull(subscribers, views).filter { it.isNotBlank() }.joinToString(" • ")
}

val ArtistUiState.mostViewedVideo: com.vztechcore.vztune.core.domain.music.Track?
    get() = videos.maxByOrNull { it.viewCount ?: -1L }?.takeIf { (it.viewCount ?: 0L) > 0 }
        ?: videos.firstOrNull()

val ArtistUiState.videosByViews: List<com.vztechcore.vztune.core.domain.music.Track>
    get() = videos.sortedByDescending { it.viewCount ?: -1L }
