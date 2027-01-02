/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.medialist

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.vztechcore.vztune.core.domain.music.Artist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.search.SortOrder
import com.vztechcore.vztune.data.download.TrackDownloader
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.models.DownloadedPlaylist
import com.vztechcore.vztune.data.prefs.models.StoredPlaylist
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.data.prefs.models.isLocalPlaylistId
import com.vztechcore.vztune.data.prefs.store.FavoritePlaylistsStore
import com.vztechcore.vztune.data.prefs.store.DownloadedPlaylistsStore
import com.vztechcore.vztune.data.prefs.store.LocalPlaylistsStore
import com.vztechcore.vztune.data.prefs.store.MediaListPreferencesStore
import com.vztechcore.vztune.data.ytmusic.YTMusicOwnerValidator
import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import com.vztechcore.vztune.data.music.MusicRepository
import com.vztechcore.vztune.data.youtube.YouTubePlaylistParser
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MediaListViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val ytMusicRepository: YTMusicRepository,
    private val musicRepository: MusicRepository,
    private val playerController: PlayerController,
    private val trackDownloader: TrackDownloader,
    private val store: MediaListPreferencesStore,
    private val favoritesStore: FavoritePlaylistsStore,
    private val localStore: LocalPlaylistsStore,
    private val coverStorage: com.vztechcore.vztune.data.prefs.store.PlaylistCoverStorage,
    private val downloadedPlaylistsStore: DownloadedPlaylistsStore,
) : ViewModel() {

    sealed interface NavigationEvent {
        data class OpenArtist(val artist: Artist) : NavigationEvent
        data object CloseScreen : NavigationEvent
    }

    private val _navigationEvent = MutableSharedFlow<NavigationEvent>()
    val navigationEvent: SharedFlow<NavigationEvent> = _navigationEvent.asSharedFlow()

    private val route = savedStateHandle.toRoute<Routes.MediaList>()

    private val playlistSource = runCatching { com.vztechcore.vztune.core.domain.music.Source.valueOf(route.sourceName ?: "") }.getOrNull()

    private val _uiState = MutableStateFlow(
        MediaListUiState(
            listId = route.id,
            title = route.title,
            subtitle = route.subtitle,
            thumbnailUrl = route.thumbnailUrl,
            isAlbum = route.isAlbum,
            isLocal = isLocalPlaylistId(route.id),
            isYouTubePlaylistOrigin = !route.isAlbum &&
                !isLocalPlaylistId(route.id) && isYouTubePlaylistRoute(),
        )
    )
    val uiState: StateFlow<MediaListUiState> = _uiState.asStateFlow()

    init {
        val savedSort = store.getSortOrder(route.id)
        val savedManual = store.getManualOrder(route.id)
        _uiState.update { it.copy(sortOrder = savedSort, manualOrder = savedManual) }
        loadContent()
        viewModelScope.launch {
            favoritesStore.contains(route.id).collect { favorite ->
                _uiState.update { it.copy(isFavorite = favorite) }
            }
        }
        viewModelScope.launch {
            Auth.sessionGeneration.drop(1).collect {
                if (!_uiState.value.isLocal && isYouTubePlaylistRoute()) {
                    loadContent()
                }
            }
        }
    }

    private fun observeLocalPlaylist() {
        viewModelScope.launch {
            localStore.ensureEclipseCover(route.id, com.vztechcore.vztune.R.drawable.app_icon)
            localStore.playlist(route.id).collect { playlist ->
                _uiState.update {
                    if (playlist == null) {
                        it.copy(isLoading = false, errorMessage = "Playlist não encontrada.")
                    } else {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            title = playlist.name,
                            description = playlist.description,
                            owner = "Você",
                            subtitle = "Você",
                            thumbnailUrl = playlist.coverPath,
                            mosaicThumbnails = playlist.mosaic,
                            allTracks = playlist.tracks.mapNotNull { stored -> stored.toTrack() },
                        )
                    }
                }
            }
        }
    }

    private fun isYouTubePlaylistId(id: String): Boolean {
        var v = id.trim().removePrefix("YT:").trim()
        if (v.startsWith("OLAK")) return false
        if (v.startsWith("RD")) return false

        if (v.startsWith("VL")) v = v.removePrefix("VL")
        return v.startsWith("PL") || v.startsWith("UU") || v.startsWith("FL") || v.startsWith("LL") || v.startsWith("OL")
    }
    private fun isYouTubePlaylistRoute(): Boolean = when (route.sourceName) {
        "YOUTUBE" -> true
        "YOUTUBE_MUSIC" -> false
        else -> isYouTubePlaylistId(route.id)
    }

private fun loadContent() {
        if (_uiState.value.isLocal) {
            observeLocalPlaylist()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                if (route.isAlbum) {
                    val album = ytMusicRepository.browseAlbum(route.id)

                    val resolvedArtist = listOfNotNull(
                        album.artist,
                        route.subtitle,
                        _uiState.value.subtitle,
                    ).firstOrNull { YTMusicOwnerValidator.isValidOwnerName(it) }

                    val resolvedTitle = album.title ?: _uiState.value.title

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            title = resolvedTitle,
                            subtitle = resolvedArtist ?: it.subtitle,
                            owner = resolvedArtist,
                            ownerAvatarUrl = null,
                            artistId = album.artistId,
                            year = album.year,
                            thumbnailUrl = album.coverUrl ?: it.thumbnailUrl,
                            description = album.description,
                            views = album.views,

                            allTracks = album.tracks.distinctBy { "${it.source}_${it.id}" },
                        )
                    }

                    loadMoreAlbumsByArtist(
                        artistName = resolvedArtist,
                        artistId = album.artistId,
                        excludeAlbumTitle = resolvedTitle,
                    )
                } else if (isYouTubePlaylistRoute()) {
                    val isLikedPlaylist = route.id == "LL" || route.id == "VLLL"
                    val browseId = if (route.id.startsWith("VL")) route.id else "VL${route.id}"

                    val authPage = if (Auth.isLoggedIn && (isLikedPlaylist || route.id.startsWith("PL"))) {
                        val authJson = runCatching { Auth.browseWebAuthenticated(browseId) }.getOrNull()
                        if (authJson != null) {
                            runCatching {
                                YouTubePlaylistParser.parsePlaylistPage(
                                    authJson,
                                    ownerFallback = Auth.channelName.orEmpty(),
                                )
                            }.getOrNull()
                        } else null
                    } else null

                    if (authPage != null && authPage.tracks.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                isLoading = false, errorMessage = null,
                                title = if (isLikedPlaylist) "Vídeos favoritados" else authPage.title?.takeIf { v -> v.isNotBlank() } ?: it.title,
                                subtitle = authPage.owner?.takeIf { n -> n.isNotBlank() } ?: it.subtitle,
                                owner = authPage.owner?.takeIf { n -> n.isNotBlank() } ?: it.owner,
                                artistId = authPage.ownerChannelId ?: Auth.channelId ?: it.artistId,
                                ownerAvatarUrl = Auth.channelAvatarUrl ?: it.ownerAvatarUrl,
                                thumbnailUrl = authPage.coverUrl ?: it.thumbnailUrl,
                                description = authPage.description ?: it.description,
                                allTracks = authPage.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                            )
                        }
                    } else if (isLikedPlaylist) {
                        val msg = if (!Auth.isLoggedIn) {
                            "Conecte sua conta para ver seus vídeos favoritados."
                        } else {
                            "Não foi possível carregar seus vídeos favoritados."
                        }
                        _uiState.update { it.copy(isLoading = false, errorMessage = msg) }
                    } else {
                        val ytPage = runCatching { musicRepository.browseYouTubePlaylist(route.id) }.getOrNull()
                        if (ytPage != null && ytPage.tracks.isNotEmpty()) {
                            val ch = runCatching { musicRepository.getChannelForPlaylist(route.id) }.getOrNull()
                            _uiState.update {
                                it.copy(
                                    isLoading = false, errorMessage = null,
                                    title = ytPage.title?.takeIf { v -> v.isNotBlank() } ?: it.title,
                                    subtitle = ytPage.owner?.takeIf { n -> n.isNotBlank() } ?: ch?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.subtitle,
                                    owner = ytPage.owner?.takeIf { n -> n.isNotBlank() } ?: ch?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.owner,
                                    artistId = ytPage.ownerChannelId ?: ch?.channelId ?: it.artistId,
                                    ownerAvatarUrl = ch?.avatarUrl ?: it.ownerAvatarUrl,
                                    thumbnailUrl = ytPage.coverUrl ?: it.thumbnailUrl,
                                    description = ytPage.description ?: it.description,
                                    allTracks = ytPage.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                                )
                            }
                        } else {
                            _uiState.update { it.copy(isLoading = false, errorMessage = null) }

                            val ytmFallback = runCatching { ytMusicRepository.browsePlaylist(route.id) }.getOrNull()
                            if (ytmFallback != null && ytmFallback.tracks.isNotEmpty()) {
                                _uiState.update {
                                    it.copy(
                                        isLoading = false, errorMessage = null,
                                        title = ytmFallback.title ?: it.title,
                                        subtitle = ytmFallback.owner ?: it.subtitle,
                                        owner = ytmFallback.owner ?: it.owner,
                                        artistId = ytmFallback.ownerChannelId ?: it.artistId,
                                        ownerAvatarUrl = ytmFallback.ownerAvatarUrl ?: it.ownerAvatarUrl,
                                        thumbnailUrl = ytmFallback.coverUrl ?: it.thumbnailUrl,
                                        description = ytmFallback.description ?: it.description,
                                        allTracks = ytmFallback.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                                    )
                                }
                            } else {
                                _uiState.update { it.copy(isLoading = false, errorMessage = "Não foi possível carregar esta playlist.") }
                            }
                        }
                    }
                } else {

                    var loadedViaYouTube = false
                    if (playlistSource == Source.YOUTUBE) {
                        val ytChannel = runCatching { musicRepository.getChannelForPlaylist(route.id) }.getOrNull()
                        val ytTracks = runCatching { musicRepository.getYouTubePlaylistTracks(route.id) }.getOrDefault(emptyList())
                        if (ytTracks.isNotEmpty()) {
                            loadedViaYouTube = true
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    title = _uiState.value.title,
                                    subtitle = ytChannel?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.subtitle,
                                    owner = ytChannel?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.owner,
                                    artistId = ytChannel?.channelId ?: it.artistId,
                                    ownerAvatarUrl = ytChannel?.avatarUrl ?: it.ownerAvatarUrl,
                                    allTracks = ytTracks.distinctBy { "${it.source}_${it.id}" },
                                )
                            }
                        }
                    }
                    if (!loadedViaYouTube) {
                    var playlist = ytMusicRepository.browsePlaylist(route.id)
                    if (playlist.tracks.isEmpty()) {
                        delay(1000)
                        playlist = ytMusicRepository.browsePlaylist(route.id)
                    }

                    val resolvedOwner = listOfNotNull(
                        playlist.owner,
                        route.subtitle,
                        _uiState.value.subtitle,
                    ).firstOrNull { YTMusicOwnerValidator.isValidOwnerName(it) }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            title = playlist.title ?: it.title,
                            subtitle = resolvedOwner ?: it.subtitle,
                            owner = resolvedOwner,

                            artistId = playlist.ownerChannelId ?: it.artistId,
                            ownerAvatarUrl = playlist.ownerAvatarUrl,
                            year = playlist.year,
                            views = playlist.views,
                            originalTrackCount = playlist.trackCount,
                            thumbnailUrl = playlist.coverUrl ?: it.thumbnailUrl,
                            description = playlist.description,
                            mosaicThumbnails = playlist.tracks
                                .asSequence()
                                .mapNotNull { t -> t.thumbnailUrl }
                                .distinct()
                                .take(4)
                                .toList(),
                            allTracks = playlist.tracks.distinctBy { "${it.source}_${it.id}" },
                        )
                    }

                    val isYouTubePlaylist = playlistSource == Source.YOUTUBE
                    if (playlist.ownerChannelId.isNullOrBlank() &&
                        playlist.ownerAvatarUrl.isNullOrBlank() &&
                        !resolvedOwner.isNullOrBlank() && !isYouTubePlaylist
                    ) {
                        loadPlaylistOwnerAvatar(resolvedOwner)
                    }

                    if (isYouTubePlaylist && _uiState.value.artistId.isNullOrBlank()) {
                        val channel = runCatching { musicRepository.getChannelForPlaylist(route.id) }.getOrNull()
                        if (channel != null) {
                            _uiState.update {
                                it.copy(
                                    artistId = channel.channelId,
                                    ownerAvatarUrl = channel.avatarUrl ?: it.ownerAvatarUrl,
                                )
                            }
                        }
                    }
                }
                    }
            }.onFailure { e ->
                _uiState.update { it.copy(isLoading = false, errorMessage = "Erro: ${e.message}") }
            }
        }
    }

    private fun loadPlaylistOwnerAvatar(ownerName: String) {
        viewModelScope.launch {
            val primary = ownerName
                .substringBefore(",")
                .substringBefore("&")
                .trim()
            if (primary.isBlank() || primary.equals("YouTube Music", ignoreCase = true)) return@launch
            val resolved = runCatching {
                ytMusicRepository.findChannelOrArtist(primary)
            }.getOrNull()
            if (resolved != null) {
                _uiState.update { current ->
                    current.copy(
                        artistId = current.artistId ?: resolved.id,
                        ownerAvatarUrl = current.ownerAvatarUrl ?: resolved.thumbnailUrl,
                    )
                }
            }
        }
    }

    private fun loadMoreAlbumsByArtist(
        artistName: String?,
        artistId: String?,
        excludeAlbumTitle: String?,
    ) {
        viewModelScope.launch {
            val (artist, moreAlbums) = ytMusicRepository.getMoreAlbumsByArtist(
                artistName = artistName,
                artistId = artistId,
                excludeAlbumId = route.id,
                excludeAlbumTitle = excludeAlbumTitle,
            )
            _uiState.update { current ->
                current.copy(
                    artistId = artist?.id ?: current.artistId,
                    ownerAvatarUrl = artist?.thumbnailUrl ?: current.ownerAvatarUrl,
                    moreAlbumsByArtist = moreAlbums,
                )
            }
        }
    }

    fun onTabSelected(tab: MediaListTab) {
        if (tab == _uiState.value.selectedTab) return
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onSortOrderSelected(order: SortOrder) {
        if (order == _uiState.value.sortOrder) return
        _uiState.update { it.copy(sortOrder = order, isShuffling = false) }
        store.setSortOrder(route.id, order)
    }

    fun onReorder(fromIndex: Int, toIndex: Int) {
        val currentTracks = _uiState.value.getDisplayTracks()
        if (fromIndex !in currentTracks.indices) return
        if (toIndex !in currentTracks.indices) return
        val newList = currentTracks.toMutableList()
        val item = newList.removeAt(fromIndex)
        newList.add(toIndex, item)
        val newOrderIds = newList.map { it.id }
        _uiState.update { it.copy(manualOrder = newOrderIds, sortOrder = SortOrder.MANUAL) }
        store.setManualOrder(route.id, newOrderIds)
        store.setSortOrder(route.id, SortOrder.MANUAL)
    }

    fun startShuffle() { _uiState.update { it.copy(isShuffling = true) } }

    fun shuffleOnce() {
        val currentTracks = _uiState.value.allTracks
        if (currentTracks.isEmpty()) return
        val newOrderIds = currentTracks.map { it.id }.shuffled()
        _uiState.update { it.copy(manualOrder = newOrderIds, sortOrder = SortOrder.SHUFFLE) }
    }

    fun stopShuffle() {
        _uiState.update { it.copy(isShuffling = false) }
        store.setManualOrder(route.id, _uiState.value.manualOrder)
        store.setSortOrder(route.id, SortOrder.SHUFFLE)
    }

    fun onTrackClick(track: Track) {
        val sorted = _uiState.value.getDisplayTracks()

        val idx = sorted.indexOf(track).takeIf { it >= 0 }
            ?: sorted.indexOfFirst { it.id == track.id && it.source == track.source }
        if (idx >= 0) playerController.playQueue(sorted, idx)
        else playerController.playQueue(listOf(track), 0)
    }

    fun onFavoriteClick() {
        val state = _uiState.value
        viewModelScope.launch {
            favoritesStore.toggle(
                StoredPlaylist(
                    id = route.id,
                    title = state.title,
                    owner = state.owner,
                    thumbnailUrl = state.thumbnailUrl,
                    mosaic = state.mosaicThumbnails,
                    isAlbum = state.isAlbum,
                )
            )
        }
    }

    fun onPlayNextClick(track: Track) { playerController.addToQueueNext(track) }

    fun onAddToQueueClick(track: Track) { playerController.addToQueueEnd(track) }

    fun onPlayNextAll() {
        val tracks = _uiState.value.getDisplayTracks()
        tracks.asReversed().forEach { playerController.addToQueueNext(it) }
    }

    fun onAddToQueueAll() {
        val tracks = _uiState.value.getDisplayTracks()
        tracks.forEach { playerController.addToQueueEnd(it) }
    }

    fun onDownloadAll() {
        val tracks = _uiState.value.allTracks
        if (tracks.isNotEmpty()) {
            trackDownloader.downloadAll(tracks)
            if (_uiState.value.isLocal) return

            val state = _uiState.value
            viewModelScope.launch {
                downloadedPlaylistsStore.addFirst(
                    DownloadedPlaylist(
                        id = route.id,
                        title = state.title,
                        owner = state.owner,
                        thumbnailUrl = state.thumbnailUrl,
                        mosaic = state.mosaicThumbnails,
                        isAlbum = state.isAlbum,
                        trackKeys = tracks.map { StoredTrack.from(it).key },
                    )
                )
            }
        }
    }

    fun onOpenArtist() {
        val state = _uiState.value
        val directId = state.artistId?.takeIf { it.startsWith("UC") }
        val artistName = state.owner?.takeIf { it.isNotBlank() }
        if (directId != null && artistName != null) {
            viewModelScope.launch {
                _navigationEvent.emit(
                    NavigationEvent.OpenArtist(
                        Artist(id = directId, name = artistName, thumbnailUrl = state.ownerAvatarUrl, source = if (route.sourceName == "YOUTUBE" || isYouTubePlaylist(state)) Source.YOUTUBE else Source.YOUTUBE_MUSIC)
                    )
                )
            }
            return
        }

        if (route.sourceName == "YOUTUBE" || isYouTubePlaylist(state)) {
            viewModelScope.launch {
                val channel = runCatching { musicRepository.getChannelForPlaylist(route.id) }.getOrNull()
                if (channel != null) {
                    _uiState.update { it.copy(artistId = channel.channelId, ownerAvatarUrl = channel.avatarUrl ?: it.ownerAvatarUrl) }
                    _navigationEvent.emit(
                        NavigationEvent.OpenArtist(
                            Artist(id = channel.channelId, name = channel.channelName.ifBlank { artistName ?: "Canal" }, thumbnailUrl = channel.avatarUrl ?: state.ownerAvatarUrl, source = Source.YOUTUBE)
                        )
                    )
                }
            }
            return
        }
        if (artistName != null) {
            onOpenArtistByName(artistName)
        }
    }

    private fun isYouTubePlaylist(state: MediaListUiState): Boolean =
        state.isYouTubePlaylistOrigin

    fun onOpenArtistByName(artistName: String) {

        if (isYouTubePlaylist(_uiState.value) || playlistSource == Source.YOUTUBE) return
        viewModelScope.launch {

            val albumTitle = _uiState.value.title.takeIf { _uiState.value.isAlbum }
            val found = runCatching {
                ytMusicRepository.resolveArtist(artistName, albumTitle = albumTitle, playlistId = route.id, playlistTitle = _uiState.value.title)
            }.getOrNull()
            if (found != null) {
                _navigationEvent.emit(NavigationEvent.OpenArtist(found))
            }
        }
    }

    fun onDeleteLocalPlaylist() {
        if (!_uiState.value.isLocal) return
        viewModelScope.launch {
            localStore.remove(route.id)
            favoritesStore.remove(route.id)
            downloadedPlaylistsStore.remove(route.id)
            _navigationEvent.emit(NavigationEvent.CloseScreen)
        }
    }

    internal val localPlaylistChoices get() = localStore.items

    internal fun savePlaylistDetails(name: String, description: String?, uri: Uri?, autoCover: Boolean) {
        if (!_uiState.value.isLocal || name.isBlank()) return
        viewModelScope.launch {
            val cover = when {
                uri != null -> coverStorage.save(route.id, uri)
                autoCover -> coverStorage.saveDefault(route.id, com.vztechcore.vztune.R.drawable.app_icon)
                else -> null
            }
            if ((uri != null || autoCover) && cover == null) {
                android.widget.Toast.makeText(context, "Não foi possível salvar a capa.", android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            localStore.updateDetails(route.id, name.trim(), description, cover)
        }
    }

    internal fun copyPlaylistTracks(id: String, tracks: List<Track>) {
        if (!isLocalPlaylistId(id) || id == route.id || tracks.isEmpty()) return
        viewModelScope.launch { localStore.addTracks(id, tracks) }
    }

    internal fun createPlaylistFromSelection(name: String, uri: Uri?, description: String?, tracks: List<Track>) {
        if (name.isBlank() || tracks.isEmpty()) return
        viewModelScope.launch {
            val id = com.vztechcore.vztune.data.prefs.models.newLocalPlaylistId()
            val cover = if (uri == null) coverStorage.saveDefault(id, com.vztechcore.vztune.R.drawable.app_icon)
                else coverStorage.save(id, uri)
            if (cover == null) {
                android.widget.Toast.makeText(context, "Não foi possível salvar a capa.", android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            localStore.addFirst(com.vztechcore.vztune.data.prefs.models.LocalPlaylist(
                id = id, name = name.trim(), coverPath = cover, description = description,
                tracks = tracks.map { StoredTrack.from(it) }.distinctBy { it.key },
            ))
        }
    }

    fun onRemoveLocalTracks(keys: Set<String>) {
        if (!_uiState.value.isLocal || keys.isEmpty()) return
        viewModelScope.launch { localStore.removeTracks(route.id, keys) }
    }

    fun onRenameLocalPlaylist(newTitle: String) {
        if (!_uiState.value.isLocal) return
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            localStore.rename(route.id, clean)
        }
    }

    fun onRestoreLocalPlaylistCover() {
        if (!_uiState.value.isLocal) return
        viewModelScope.launch {
            val saved = coverStorage.saveDefault(route.id, com.vztechcore.vztune.R.drawable.app_icon)
            if (saved != null) localStore.updateCover(route.id, saved)
            else android.widget.Toast.makeText(context, "Não foi possível gerar a capa.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun onChangeLocalPlaylistCover(coverUri: Uri) {
        if (!_uiState.value.isLocal) return
        viewModelScope.launch {
            val saved = coverStorage.save(route.id, coverUri)
            if (saved != null) localStore.updateCover(route.id, saved)
            else android.widget.Toast.makeText(context, "Não foi possível salvar a capa.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun onPlayAll() {
        val sorted = _uiState.value.getDisplayTracks()
        if (sorted.isNotEmpty()) playerController.playQueue(sorted, 0)
    }

    fun onShuffle() {
        val shuffled = _uiState.value.filteredTracks.shuffled()
        if (shuffled.isNotEmpty()) playerController.playQueue(shuffled, 0)
    }
}
