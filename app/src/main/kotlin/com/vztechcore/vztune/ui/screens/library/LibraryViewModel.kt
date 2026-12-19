/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library

import com.vztechcore.vztune.ui.components.player.SmartPlaybackQueue
import com.vztechcore.vztune.data.prefs.models.isLocalPlaylistId

import com.vztechcore.vztune.R
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.models.DownloadedPlaylist
import com.vztechcore.vztune.data.prefs.store.DownloadedPlaylistsStore
import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore
import com.vztechcore.vztune.data.prefs.store.FavoritePlaylistsStore
import com.vztechcore.vztune.data.prefs.models.LocalPlaylist
import com.vztechcore.vztune.data.prefs.store.LocalPlaylistsStore
import com.vztechcore.vztune.data.prefs.store.*
import com.vztechcore.vztune.data.prefs.store.PlaylistCoverStorage
import com.vztechcore.vztune.data.prefs.models.StoredPlaylist
import com.vztechcore.vztune.data.prefs.models.newLocalPlaylistId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    historyStore: PlayHistoryStore,
    private val localStore: LocalPlaylistsStore,
    favoritesStore: FavoritePlaylistsStore,
    downloadedPlaylistsStore: DownloadedPlaylistsStore,
    downloadedTracksStore: DownloadedTracksStore,
    private val coverStorage: PlaylistCoverStorage,
    private val playerController: PlayerController,
    favoriteTracks: FavoriteTracksStore,
    mostPlayed: MostPlayedStore,
    followed: FollowedArtistsStore,
    cache: VzLibraryCache,
    savedShortSounds: SavedShortSoundsStore,
    accountBridge: LibraryAccountBridge,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(LibraryTab.OVERVIEW)


    // combine() de 6 flows caía na sobrecarga vararg (Array<T>) e não compilava
    // no coroutines 1.9.0 / Kotlin 2.0.21 deste projeto. Aninhado em 4 + 2 (que já
    // compilam aqui) resolve sem mudar o comportamento.
    private val baseState = combine(
        selectedTab,
        historyStore.tracks,
        localStore.items,
        favoritesStore.items,
    ) { tab, recent, mine, favorites ->
        BaseLibraryState(tab, recent, mine, favorites)
    }

    private val downloadedState = combine(
        downloadedPlaylistsStore.items,
        downloadedTracksStore.downloadedKeys,
    ) { downloaded, downloadedKeys ->
        DownloadedLibraryState(downloaded, downloadedKeys)
    }

    private val localState = combine(
        baseState,
        downloadedState,
    ) { base, dl ->
        // Playlists criadas no app ficam em Suas playlists, sem apagar as faixas.
        val visibleDownloaded = dl.downloaded.filter { item ->
            !isLocalPlaylistId(item.id) && item.trackKeys.isNotEmpty() && item.trackKeys.all { it in dl.downloadedKeys }
        }
        LibraryUiState(
            selectedTab = base.tab,
            recentTracks = base.recent,
            myPlaylists = base.mine.map { it.toItem() },
            favoritePlaylists = base.favorites.mapNotNull { favorite ->
                if (favorite.id.startsWith("local:")) base.mine.firstOrNull { it.id == favorite.id }?.toItem()
                else favorite.toItem()
            },
            downloadedPlaylists = visibleDownloaded.map { it.toItem() },
        )
    }
    private fun preview(thumbs: List<String?>, detail: String? = null) =
        LibraryPreview(thumbs.size, thumbs.take(2).filterNotNull(), detail)

    private val mediaPreviews = combine(favoriteTracks.tracks, mostPlayed.tracks,
        downloadedTracksStore.items, downloadedTracksStore.downloadedKeys, cache.entries) { favorites, popular, downloads, keys, cached ->
        mapOf(
            LibraryShortcut.FAVORITES to preview(favorites.map { it.thumbnailUrl }),
            LibraryShortcut.MOST_PLAYED to preview(popular.map { it.thumbnailUrl }),
            LibraryShortcut.DOWNLOADS to preview(downloads.filter { it.key in keys }.map { it.thumbnailUrl }),
            LibraryShortcut.CACHE to preview(cached.map { it.track.thumbnailUrl }, libraryBytes(cached.sumOf { it.bytes })),
        )
    }
    val uiState: StateFlow<LibraryUiState> = combine(localState, mediaPreviews, followed.items, savedShortSounds.items, accountBridge.account) { local, previews, channels, sounds, account ->
        val avatars = (channels + account?.subscriptions.orEmpty().map { it.artist }).distinctBy { it.id }.map { it.thumbnailUrl }
        local.copy(
            selectedTab = if (local.selectedTab == LibraryTab.YOUTUBE && account == null) LibraryTab.VZTUNE else local.selectedTab,
            youtubeConnected = account != null,
            youtubePlaylists = account?.youtubePlaylists.orEmpty(),
            vzTubePlaylists = account?.vzTubePlaylists.orEmpty(),
            previews = previews + mapOf(LibraryShortcut.FOLLOWED to preview(avatars), LibraryShortcut.SOUNDS to preview(sounds.map { it.thumbnailUrl })),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    private data class BaseLibraryState(
        val tab: LibraryTab,
        val recent: List<Track>,
        val mine: List<LocalPlaylist>,
        val favorites: List<StoredPlaylist>,
    )

    private data class DownloadedLibraryState(
        val downloaded: List<DownloadedPlaylist>,
        val downloadedKeys: Set<String>,
    )

    fun onTabSelected(tab: LibraryTab) {
        selectedTab.value = tab
    }

    fun onTrackClick(track: Track) { playerController.playQueue(SmartPlaybackQueue.build(track, uiState.value.recentTracks), 0) }

    /** Creates a local playlist; without a cover it shows the thumbnails of its tracks. */
    init {
        viewModelScope.launch {
            localStore.items.collect { playlists ->
                for (playlist in playlists) {
                    if (LocalPlaylistsStore.needsGeneratedCover(playlist.coverPath)) {
                        localStore.ensureEclipseCover(playlist.id, R.drawable.app_icon)
                    }
                }
            }
        }
    }

    fun createPlaylist(name: String, coverUri: Uri?) = createPlaylist(name, coverUri, null)

    fun createPlaylist(name: String, coverUri: Uri?, description: String?) {
        viewModelScope.launch {
            val id = newLocalPlaylistId()
            val coverPath = if (coverUri == null) coverStorage.saveDefault(id, R.drawable.app_icon)
                else coverStorage.save(id, coverUri)
            if (coverPath == null) return@launch
            localStore.addFirst(LocalPlaylist(id = id, name = name.trim(), coverPath = coverPath, description = description))
        }
    }

    private fun LocalPlaylist.toItem() = LibraryPlaylistItem(
        id = id,
        title = name,
        subtitle = "Sua playlist",
        imageUrl = coverPath ?: mosaic.firstOrNull(),
        mosaic = if (coverPath == null) mosaic else emptyList(),
    )

    private fun StoredPlaylist.toItem() = LibraryPlaylistItem(
        id = id,
        title = title,
        subtitle = owner,
        imageUrl = thumbnailUrl,
        mosaic = mosaic,
        isAlbum = isAlbum,
    )

    private fun DownloadedPlaylist.toItem() = LibraryPlaylistItem(
        id = id,
        title = title,
        subtitle = owner ?: if (isAlbum) "Álbum baixado" else "Playlist baixada",
        imageUrl = thumbnailUrl ?: mosaic.firstOrNull(),
        mosaic = mosaic,
        isAlbum = isAlbum,
    )
}
