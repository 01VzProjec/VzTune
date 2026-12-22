/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Holds screen state for artist and channel profiles; the new fields are artist-only.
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
    // Canal do YouTube (FIX5): Shorts e playlists do canal, banner do header.
    val shorts: List<Track> = emptyList(),
    val channelPlaylists: List<Playlist> = emptyList(),
    val bannerUrl: String? = null,
    // Canal: total de videos (InnerTube), nome da aba de playlists e aba Sobre.
    val videoCountText: String? = null,
    val playlistsLabel: String? = null,
    val about: ChannelAboutInfo? = null,
    // Aba inicial do canal (vinda da rota; tela Shorts abre o canal ja em Shorts).
    val initialTab: Int = 0,
    // FIX ABA CANAL: aba atual mora no ViewModel, nao em remember() da tela.
    val selectedChannelTab: Int = 0,
    // Scroll por aba do canal: quando troca de aba e volta, volta no mesmo lugar.
    val channelScrollIndexByTab: Map<Int, Int> = emptyMap(),
    val channelScrollOffsetByTab: Map<Int, Int> = emptyMap(),
    // FIX18 - Canal: tem mais videos no UU? + carregando Buscar mais?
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
    // Perfis com o MESMO nome no outro mundo (canal <-> artista).
    val foundProfiles: List<Artist> = emptyList(),
    val isLoadingFoundProfiles: Boolean = true,
    // Canal: ainda tem video/playlist la no YouTube que nao foi carregado.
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
    /** Artistas do YT Music com o mesmo nome (mundo artista). */
    val foundArtists: List<Artist>
        get() = foundProfiles.filter { it.source == Source.YOUTUBE_MUSIC }
    /** Canais do YouTube com o mesmo nome (mundo canal). */
    val foundChannels: List<Artist>
        get() = foundProfiles.filter { it.source == Source.YOUTUBE }
    /** "1,13 mi de inscritos • 512.669.634 visualizações" (parts are skipped when unknown). */
    val statsLabel: String
        get() = listOfNotNull(subscribers, views).filter { it.isNotBlank() }.joinToString(" • ")
}

/** Video mais famoso do canal (maior viewCount). Null quando nao tem viewCount em nenhum video. */
val ArtistUiState.mostViewedVideo: com.vztechcore.vztune.core.domain.music.Track?
    get() = videos.maxByOrNull { it.viewCount ?: -1L }?.takeIf { (it.viewCount ?: 0L) > 0 }
        ?: videos.firstOrNull()

/** Videos do canal ordenados do mais visto para o menos visto. */
val ArtistUiState.videosByViews: List<com.vztechcore.vztune.core.domain.music.Track>
    get() = videos.sortedByDescending { it.viewCount ?: -1L }
