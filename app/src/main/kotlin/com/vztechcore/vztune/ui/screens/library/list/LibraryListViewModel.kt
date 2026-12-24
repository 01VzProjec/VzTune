/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library.list

import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import com.vztechcore.vztune.core.domain.music.mergeVerification
import com.vztechcore.vztune.core.domain.music.VerifiedKind
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.core.domain.music.libraryMediaKind
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.store.*
import com.vztechcore.vztune.ui.navigation.Routes
import com.vztechcore.vztune.ui.screens.library.LibraryAccountBridge
import com.vztechcore.vztune.ui.screens.library.LibraryShortcut
import com.vztechcore.vztune.ui.screens.library.libraryTrackKey
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryListViewModel @Inject constructor(
    savedState: SavedStateHandle,
    favorites: FavoriteTracksStore,
    mostPlayed: MostPlayedStore,
    followed: FollowedArtistsStore,
    downloads: DownloadedTracksStore,
    private val playerController: PlayerController,
    private val cache: VzLibraryCache,
    private val soundStore: SavedShortSoundsStore,
    accountBridge: LibraryAccountBridge,
    private val youTubeRepository: YouTubeRepository,
    private val ytMusicRepository: YTMusicRepository,
) : ViewModel() {
    private val shortcut = runCatching { LibraryShortcut.valueOf(savedState.toRoute<Routes.LibraryList>().kind) }
        .getOrDefault(LibraryShortcut.FAVORITES)
    private val media: Flow<LibraryListUiState> = when (shortcut) {
        LibraryShortcut.FAVORITES -> favorites.tracks.map { LibraryListUiState(shortcut, tracks = it) }
        LibraryShortcut.MOST_PLAYED -> mostPlayed.items.map { entries ->
            val ordered = entries.sortedByDescending { it.count }
            LibraryListUiState(shortcut, tracks = ordered.mapNotNull { it.track.toTrack() }, counts = ordered.associate { it.track.key to it.count })
        }
        LibraryShortcut.DOWNLOADS -> combine(downloads.items, downloads.downloadedKeys) { entries, keys ->
            LibraryListUiState(shortcut, tracks = entries.filter { it.key in keys }.map { it.toTrack() })
        }
        LibraryShortcut.CACHE -> combine(cache.entries, cache.policy) { entries, policy ->
            LibraryListUiState(shortcut, tracks = entries.map { it.track }, policy = policy,
                cachedBytes = entries.groupBy { libraryTrackKey(it.track) }.mapValues { e -> e.value.sumOf { it.bytes } })
        }
        LibraryShortcut.SOUNDS -> soundStore.items.map { LibraryListUiState(shortcut, sounds = it) }
        LibraryShortcut.FOLLOWED -> combine(followed.items, accountBridge.account) { locals, account ->
            val local = locals.associateBy { it.id }
            val remote = account?.subscriptions.orEmpty().groupBy { it.artist.id }
            val subscriptions = (local.keys + remote.keys).mapNotNull { id ->
                val entries = remote[id].orEmpty()
                val localArtist = local[id]
                val artist = entries.firstOrNull()?.artist ?: localArtist ?: return@mapNotNull null
                LibrarySubscription(artist.copy(thumbnailUrl = artist.thumbnailUrl ?: localArtist?.thumbnailUrl,
                    isYouTubeChannel = artist.isYouTubeChannel || localArtist?.isYouTubeChannel == true,
                    verifiedKind = entries.fold(artist.verifiedKind) { kind, entry ->
                        kind.mergeVerification(entry.artist.verifiedKind)
                    }.mergeVerification(localArtist?.verifiedKind ?: VerifiedKind.NONE)
                        .mergeVerification(youTubeRepository.knownChannelVerification(id))),
                    localArtist != null, entries.flatMap { it.origins }.toSet())
            }
            LibraryListUiState(shortcut, artists = subscriptions.map { it.artist }, subscriptions = subscriptions, youtubeConnected = account != null)
        }
    }
    val uiState: StateFlow<LibraryListUiState> = media.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryListUiState(shortcut))

    init {
        if (shortcut == LibraryShortcut.FOLLOWED) viewModelScope.launch {
            val attempted = mutableSetOf<String>()
            followed.items.collect { artists ->
                attempted.retainAll(artists.map { it.id }.toSet())
                for (artist in artists) {
                    val known = artist.verifiedKind.mergeVerification(youTubeRepository.knownChannelVerification(artist.id))
                    val kind = if (known != VerifiedKind.NONE) known else if (!attempted.add(artist.id)) continue
                    else if (artist.isYouTubeChannel) youTubeRepository.browseChannelVerifiedKind(artist.id)
                    else ytMusicRepository.browseArtistVerifiedKind(artist.id)
                    if (kind != artist.verifiedKind && kind != VerifiedKind.NONE) {
                        followed.update(artist.id) { it.copy(verifiedKind = it.verifiedKind.mergeVerification(kind)) }
                    }
                }
            }
        }
    }

    fun playSelection(track: Track, visible: List<Track>) {
        val queue = visible.filter { (it.libraryMediaKind() == LibraryMediaKind.SHORT) ==
            (track.libraryMediaKind() == LibraryMediaKind.SHORT) }.distinctBy(::libraryTrackKey)
        val index = queue.indexOfFirst { libraryTrackKey(it) == libraryTrackKey(track) }
        if (index >= 0) playerController.playQueue(queue, index) else playerController.playQueue(listOf(track), 0)
    }
    fun changePolicy(value: VzCachePolicy) = cache.setPolicy(value)
    fun removeSound(id: String) { viewModelScope.launch { soundStore.remove(id) } }
}
