/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
// Loads artist data, builds the shuffle queue, and observes saved track memberships.
package com.vztechcore.vztune.ui.screens.artist

import com.vztechcore.vztune.core.domain.music.VerifiedKind
import com.vztechcore.vztune.core.domain.music.mergeVerification
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.player.PlayerController
import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import com.vztechcore.vztune.data.prefs.models.LocalPlaylist
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.data.prefs.store.FollowedArtistsStore
import com.vztechcore.vztune.data.prefs.store.LocalPlaylistsStore
import com.vztechcore.vztune.core.domain.music.Playlist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.data.ytmusic.YTMusicRepository
import com.vztechcore.vztune.data.music.MusicRepository
import com.vztechcore.vztune.ui.navigation.Routes
import com.vztechcore.vztune.data.prefs.store.FavoriteTracksStore
import com.vztechcore.vztune.data.auth.AccountRepo
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArtistViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val ytMusicRepository: YTMusicRepository,
    private val musicRepository: MusicRepository,
    private val playerController: PlayerController,
    private val followedStore: FollowedArtistsStore,
    private val localPlaylistsStore: LocalPlaylistsStore,
    private val favoriteTracksStore: FavoriteTracksStore,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<Routes.Artist>()

    private val _uiState = MutableStateFlow(
        ArtistUiState(
            artistId = route.id,
            selectedChannelTab = route.initialTab,
            name = route.name,
            verifiedKind = route.verifiedKind,
thumbnailUrl = route.thumbnailUrl,
isYouTubeChannel = route.isYouTubeChannel,
initialTab = route.initialTab,
)
    )
    val uiState: StateFlow<ArtistUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            musicRepository.channelVerification.collect { kinds ->
                val kind = kinds[route.id] ?: VerifiedKind.NONE
                _uiState.update { it.copy(verifiedKind = it.verifiedKind.mergeVerification(kind)) }
            }
        }
        loadContent()
        loadFoundProfiles()
        if (!route.isYouTubeChannel) observeArtistLibrary()
        viewModelScope.launch {
            followedStore.isFollowing(route.id).collect { following ->
                _uiState.update { it.copy(isFollowing = following) }
            }
        }
        // ACCOUNT - Check de 1 canal, fura os 5 minutos. Nao puxa lista toda.
        // Se o canal for UC... checa inscricao real no YouTube. Se nao for UC,
        // o repositorio retorna null e mantem o cache.
        if (route.isYouTubeChannel) viewModelScope.launch {
            runCatching { AccountRepo.checkChannel(route.id) }
        }
    }

    // FIX8_ARTIST - Se UC tem canal real, o canal e a verdade. Se YT Music devolver nome totalmente diferente, ignora YT Music.
    // Antes: se YT Music devolvesse qualquer artista nao-vazio (ex: Moldrin para JazzGhost), mostrava o errado e nunca tentava o canal.
    // FIX14 REBUILD - Regra: tem faixa de musica = ARTISTA (so InnerTube). Sem musica = CANAL (NewPipe).
    // Antes: juntava os dois mundos e o artista caia como canal. Agora nao mistura mais.
        // FIX19 - Separacao total: quem veio do YouTube fica no YouTube, quem veio do YT Music fica no YT Music.
    // Antes: carregava os dois mundos e se o YT Music tivesse QUALQUER faixa (mesmo de outro artista com nome parecido, ex: musica "TH" dentro do video do canal "th") mostrava o YT Music e descartava o canal. O YT Music tinha preferencia.
    // Agora: route.isYouTubeChannel == true -> SO NewPipe browseChannel, sem InnerTube. false -> SO InnerTube browseArtist, sem NewPipe. Sem fallback pro outro mundo.
    private fun loadContent() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            if (route.isYouTubeChannel) {
                val channel = runCatching { musicRepository.browseChannel(route.id) }.getOrNull()
                if (channel != null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false, errorMessage = null,
                            name = channel.channelName ?: it.name,
                            channelHandle = channel.channelHandle ?: it.channelHandle,
                            verifiedKind = it.verifiedKind.mergeVerification(channel.verifiedKind),
                            thumbnailUrl = channel.avatarUrl ?: it.thumbnailUrl,
                            subscribers = channel.subscriberCount ?: it.subscribers,
                            description = channel.description ?: it.description,
                            debugLog = channel.debugLog,
                            topSongs = emptyList(), songsMore = null,
                            albums = emptyList(), albumsMore = null,
                            singles = emptyList(), singlesMore = null,
                            videos = channel.videos.take(200), videosMore = null, // edit-5: so 200 de primeira
                            featured = emptyList(), featuredMore = null, relatedArtists = emptyList(),
                            shorts = channel.shorts.take(100), // edit-5: so 100 shorts
                            channelPlaylists = channel.playlists.take(100), // edit-5: so 100 playlists
                            bannerUrl = channel.bannerUrl ?: it.bannerUrl,
                            videoCountText = channel.videoCountText,
                            playlistsLabel = channel.playlistsLabel,
                            about = channel.about,
                            isYouTubeChannel = true,
                            channelVideosHasMore = musicRepository.hasMoreChannelVideos(route.id), isLoadingMoreChannelVideos = false,
                            channelPlaylistsHasMore = musicRepository.hasMoreChannelPlaylists(route.id),
                            channelShortsHasMore = musicRepository.hasMoreChannelShorts(route.id), isLoadingMoreChannelShorts = false, isLoadingMoreChannelPlaylists = false,
                        )
                    }
                    return@launch
                }
                _uiState.update { it.copy(isLoading = false, errorMessage = "Não foi possível carregar este canal.") }
                return@launch
            }
            // YT Music: SO InnerTube, nunca NewPipe
            val music = runCatching { ytMusicRepository.browseArtist(route.id) }.getOrNull()
            if (music != null) _uiState.update { it.copy(verifiedKind = it.verifiedKind.mergeVerification(music.verifiedKind)) }
            if (music != null && (music.topSongs.isNotEmpty() || music.albums.isNotEmpty() || music.singles.isNotEmpty() || music.videos.isNotEmpty())) {
                _uiState.update {
                    it.copy(
                        isLoading = false, errorMessage = null,
                        name = music.name.takeUnless { n -> n == "Artista" || n == "Unknown Artist" } ?: it.name,
                        thumbnailUrl = music.thumbnailUrl ?: it.thumbnailUrl,
                        subscribers = music.subscribers, views = music.views, description = music.description,
                        monthlyListeners = music.monthlyListeners, livePerformances = music.livePerformances,
                        subscriptionChannelId = music.subscriptionChannelId,
                        topSongs = music.topSongs, songsMore = music.songsMore,
                        albums = music.albums, albumsMore = music.albumsMore,
                        singles = music.singles, singlesMore = music.singlesMore,
                        videos = music.videos, videosMore = music.videosMore,
                        featured = music.featured, featuredMore = music.featuredMore,
                        relatedArtists = music.relatedArtists,
                        shorts = emptyList(), channelPlaylists = emptyList(), bannerUrl = null, isYouTubeChannel = false,
                    )
                }
                // Only join a public channel when its stable ID exactly matches the artist ID.
                if (Regex("UC[A-Za-z0-9_-]{22}").matches(route.id)) {
                    val channel = musicRepository.browseChannel(route.id)
                    if (channel != null) _uiState.update {
                        it.copy(subscribers = channel.subscriberCount ?: it.subscribers, channelPlaylists = channel.playlists)
                    }
                }
                return@launch
            }
            _uiState.update { it.copy(isLoading = false, errorMessage = "Não foi possível carregar este artista.") }
        }
    }

/** Tocar tudo: toca todas as musicas do artista em ordem (nao embaralhado). */
    fun onPlayAllClick() {
        val songs = _uiState.value.topSongs
        if (songs.isEmpty()) return
        playerController.playQueue(songs, 0)
    }

    // Play the artist catalog in shuffled order; do not append recommendations.
    fun onRandomClick() {
        val state = _uiState.value
        val pool = if (state.isYouTubeChannel) state.topSongs.ifEmpty { state.videos }
            else (state.topSongs + state.livePerformances).distinctBy { it.id }
        if (pool.isNotEmpty()) playerController.playQueue(pool.shuffled(), 0)
    }

    private fun observeArtistLibrary() {
        viewModelScope.launch {
            val catalog = _uiState.map { it.topSongs + it.videos + it.livePerformances }.distinctUntilChanged()
            combine(catalog, favoriteTracksStore.tracks, localPlaylistsStore.items, AccountRepo.account, ::buildArtistLibraryUsage)
                .collect { entries -> _uiState.update { it.copy(libraryUsage = entries) } }
        }
    }

    // Perfis com o MESMO nome no outro mundo: canal do YouTube -> artistas do YT Music; artista -> canais do YouTube.
    private fun loadFoundProfiles() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFoundProfiles = true) }
            val found = runCatching {
                musicRepository.findSameNameProfiles(route.name, wantYouTubeChannels = !route.isYouTubeChannel)
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(foundProfiles = found, isLoadingFoundProfiles = false) }
        }
    }

    fun onFollowClick() {
        val state = _uiState.value
        viewModelScope.launch {
            followedStore.toggle(FollowedArtist(state.artistId, state.name, state.thumbnailUrl,
                isYouTubeChannel = state.isYouTubeChannel, handle = state.channelHandle, subscriberLabel = state.subscribers, verifiedKind = state.verifiedKind))
        }
    }

    fun onSongClick(track: Track) {
        val songs = _uiState.value.topSongs
        val idx = songs.indexOfFirst { it.id == track.id }
        if (idx >= 0) playerController.playQueue(songs, idx) else playerController.playQueue(listOf(track), 0)
    }

    // FIX18 - Buscar mais: busca proxima pagina do UU e soma na mesma lista. Mais recentes / Em alta ganham mais itens. Mais antigos se atualiza sozinho porque ele e a mesma lista invertida, sem botao proprio.
    fun loadMoreChannelVideos() {
        val state = _uiState.value
        if (state.isLoadingMoreChannelVideos) return
        if (!state.channelVideosHasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreChannelVideos = true) }
            val more = runCatching { musicRepository.loadMoreChannelVideos(route.id) }.getOrDefault(emptyList())
            val current = _uiState.value.videos
            val merged = (current + more).distinctBy { it.id }
            _uiState.update {
                it.copy(
                    videos = merged,
                    channelVideosHasMore = musicRepository.hasMoreChannelVideos(route.id),
                    isLoadingMoreChannelVideos = false,
                )
            }
        }
    }

    // FIX20 - Buscar mais playlists: proxima pagina do /playlists, soma na mesma lista.
    fun loadMoreChannelPlaylists() {
        val state = _uiState.value
        if (state.isLoadingMoreChannelPlaylists) return
        if (!state.channelPlaylistsHasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreChannelPlaylists = true) }
            val more = runCatching { musicRepository.loadMoreChannelPlaylists(route.id) }.getOrDefault(emptyList())
            val current = _uiState.value.channelPlaylists
            val merged = (current + more).distinctBy { it.id }
            _uiState.update {
                it.copy(
                    channelPlaylists = merged,
                    channelPlaylistsHasMore = musicRepository.hasMoreChannelPlaylists(route.id),
                    isLoadingMoreChannelPlaylists = false,
                )
            }
        }
    }

    // edit-6 - Buscar mais Shorts: proxima pagina, soma na mesma lista.
    fun loadMoreChannelShorts() {
        val state = _uiState.value
        if (state.isLoadingMoreChannelShorts) return
        if (!state.channelShortsHasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreChannelShorts = true) }
            val more = runCatching { musicRepository.loadMoreChannelShorts(route.id) }.getOrDefault(emptyList())
            val current = _uiState.value.shorts
            val merged = (current + more).distinctBy { it.id }
            _uiState.update {
                it.copy(
                    shorts = merged,
                    channelShortsHasMore = musicRepository.hasMoreChannelShorts(route.id),
                    isLoadingMoreChannelShorts = false,
                )
            }
        }
    }

    // edit-6 - Inscreva-se no YouTube (local, gate de login feito na UI). FASE 2: chama InnerTube logado.
    fun onToggleYouTubeSubscribe() {
        _uiState.update { it.copy(isSubscribedYouTube = !it.isSubscribedYouTube) }
    }

    // FIX ABA CANAL: aba atual no ViewModel, sobrevive a navegacao.
    fun onChannelTabSelected(tab: Int) {
        if (tab == _uiState.value.selectedChannelTab) return
        _uiState.update { it.copy(selectedChannelTab = tab) }
    }
    // FIX SCROLL: salva posicao por aba, restaura ao voltar pra ela.
    fun onChannelScrollSaved(tab: Int, index: Int, offset: Int) {
        val cur = _uiState.value
        if (cur.channelScrollIndexByTab[tab] == index && cur.channelScrollOffsetByTab[tab] == offset) return
        _uiState.update {
            it.copy(
                channelScrollIndexByTab = it.channelScrollIndexByTab + (tab to index),
                channelScrollOffsetByTab = it.channelScrollOffsetByTab + (tab to offset),
            )
        }
    }

    fun onVideoClick(track: Track) {
        val videos = _uiState.value.videos
        val idx = videos.indexOfFirst { it.id == track.id }
        if (idx >= 0) playerController.playQueue(videos, idx) else playerController.playQueue(listOf(track), 0)
    }


        private suspend fun loadChannelPlaylistTracks(playlist: Playlist): List<Track> {
        // FIX19 - Playlist do canal: YouTube -> NewPipe, YT Music -> InnerTube. Nunca cruza.
        if (playlist.source == Source.YOUTUBE) {
            return runCatching { musicRepository.getYouTubePlaylistTracks(playlist.id) }.getOrDefault(emptyList())
        }
        if (_uiState.value.isYouTubeChannel) return runCatching { musicRepository.getYouTubePlaylistTracks(playlist.id) }.getOrDefault(emptyList())
        return runCatching { ytMusicRepository.browsePlaylist(playlist.id).tracks }.getOrDefault(emptyList())
    }

    fun onPlaylistPlayNext(playlist: Playlist) {
        viewModelScope.launch {
            val tracks = loadChannelPlaylistTracks(playlist)
            if (tracks.isEmpty()) return@launch
            for (track in tracks.asReversed()) playerController.addToQueueNext(track)
        }
    }

    fun onPlaylistAddToQueue(playlist: Playlist) {
        viewModelScope.launch {
            val tracks = loadChannelPlaylistTracks(playlist)
            for (track in tracks) playerController.addToQueueEnd(track)
        }
    }

    fun onSavePlaylistToLibrary(playlist: Playlist) {
        viewModelScope.launch {
            val tracks = loadChannelPlaylistTracks(playlist)
            val stored = tracks.map { StoredTrack.from(it) }
            localPlaylistsStore.addFirst(LocalPlaylist(id = playlist.id, name = playlist.title, coverPath = playlist.thumbnailUrl, tracks = stored))
        }
    }
}
