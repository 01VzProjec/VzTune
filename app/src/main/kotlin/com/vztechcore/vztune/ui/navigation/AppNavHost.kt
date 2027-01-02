/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.animation.EnterTransition
import androidx.navigation.compose.rememberNavController
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.LibraryMediaKind
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.data.prefs.models.isLocalPlaylistId
import com.vztechcore.vztune.ui.components.AppCredits
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.auth.LocalAccountSetupSheet
import com.vztechcore.vztune.ui.components.feedback.EclipseBackground
import com.vztechcore.vztune.ui.components.notifications.InfoBarHost
import com.vztechcore.vztune.ui.components.notifications.InfoCenter
import com.vztechcore.vztune.ui.components.feedback.rememberDominantColor
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.components.sheets.TrackMenuContext
import com.vztechcore.vztune.ui.components.sheets.TrackMenuViewModel
import com.vztechcore.vztune.ui.components.sheets.TrackOptionsSheet
import com.vztechcore.vztune.ui.screens.artist.ArtistScreen
import com.vztechcore.vztune.ui.screens.account.AccountScreen
import com.vztechcore.vztune.ui.screens.account.channel.AccountChannelScreen
import com.vztechcore.vztune.ui.screens.artist.ArtistViewModel
import com.vztechcore.vztune.ui.screens.artist.list.ArtistListScreen
import com.vztechcore.vztune.ui.screens.artist.list.ArtistListViewModel
import com.vztechcore.vztune.ui.screens.downloads.DownloadBannerViewModel
import com.vztechcore.vztune.ui.screens.downloads.DownloadsScreen
import com.vztechcore.vztune.ui.screens.downloads.DownloadsViewModel
import com.vztechcore.vztune.ui.screens.library.LibraryScreen
import com.vztechcore.vztune.ui.screens.login.LoginScreen
import com.vztechcore.vztune.ui.screens.library.LibraryViewModel
import com.vztechcore.vztune.ui.screens.library.list.LibraryListScreen
import com.vztechcore.vztune.ui.screens.library.list.LibraryListViewModel
import com.vztechcore.vztune.ui.screens.main.MiniPlayerViewModel
import com.vztechcore.vztune.ui.screens.medialist.MediaListScreen
import com.vztechcore.vztune.ui.screens.medialist.MediaListViewModel
import com.vztechcore.vztune.ui.screens.shorts.HashtagShortsScreen
import com.vztechcore.vztune.ui.screens.shorts.HashtagShortsViewModel
import com.vztechcore.vztune.ui.screens.shorts.ShortsFeed
import com.vztechcore.vztune.ui.screens.shorts.ShortsScreen
import com.vztechcore.vztune.ui.screens.shorts.ShortsViewModel
import com.vztechcore.vztune.ui.screens.search.SearchProfileVisit
import com.vztechcore.vztune.ui.screens.search.SearchScreen
import com.vztechcore.vztune.ui.screens.search.SearchViewModel
import com.vztechcore.vztune.ui.screens.trackinfo.TrackInfoScreen
import com.vztechcore.vztune.ui.screens.trackinfo.TrackInfoViewModel
import com.vztechcore.vztune.ui.theme.VzOnSurface

private data class ActiveTrackMenu(
    val track: Track,
    val context: TrackMenuContext = TrackMenuContext.DEFAULT,
    val localPlaylistId: String? = null,
)

@Composable
fun AppNavHost(modifier: Modifier = Modifier) {
    com.vztechcore.vztune.ui.components.auth.YouTubeActions()
    val navController = rememberNavController()
    var showLocalSetup by remember {
        mutableStateOf(
            !Auth.hasCompletedLocalSetup &&
                !Auth.isLoggedIn &&
                !Auth.isIncognito &&
                Auth.savedAccounts.isEmpty(),
        )
    }
    if (showLocalSetup) {
        LocalAccountSetupSheet(
            onCreate = { name, uri ->
                Auth.createOrUpdateLocalAccount(
                    context = navController.context,
                    name = name,
                    avatarUri = uri,
                )
                showLocalSetup = false
            },
            onSkip = {
                Auth.markLocalSetupSkipped(navController.context)
                showLocalSetup = false
            },
            onGoYouTubeLogin = {
                Auth.markLocalSetupSkipped(navController.context)
                showLocalSetup = false
                navController.navigate(Routes.Login) { launchSingleTop = true }
            },
        )
    }
    fun openLibraryShort(track: Track, items: List<Track>) {
        val feed = (items.ifEmpty { listOf(track) }).distinctBy { it.id }
        val index = feed.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        navController.navigate(Routes.Shorts(feedKey = ShortsFeed.put(feed), startIndex = index,
            channelId = "", channelName = track.artist, channelAvatarUrl = track.channelAvatarUrl))
    }
    val backStackEntry by navController.currentBackStackEntryAsState()

    val currentTab = when {
        backStackEntry?.destination?.hasRoute<Routes.Search>() == true -> AppTab.SEARCH
        backStackEntry?.destination?.hasRoute<Routes.Feed>() == true -> AppTab.FEED
        backStackEntry?.destination?.hasRoute<Routes.Library>() == true -> AppTab.LIBRARY
        backStackEntry?.destination?.hasRoute<Routes.Account>() == true -> AppTab.ACCOUNT
        else -> AppTab.HOME
    }

    var lastTab by remember { mutableStateOf(AppTab.HOME) }
    fun tabFromLeft(tab: AppTab): Boolean = tab.ordinal < lastTab.ordinal
    LaunchedEffect(backStackEntry) {
        val tab = when {
            backStackEntry?.destination?.hasRoute<Routes.Search>() == true -> AppTab.SEARCH
            backStackEntry?.destination?.hasRoute<Routes.Feed>() == true -> AppTab.FEED
            backStackEntry?.destination?.hasRoute<Routes.Library>() == true -> AppTab.LIBRARY
            backStackEntry?.destination?.hasRoute<Routes.Account>() == true -> AppTab.ACCOUNT
            backStackEntry?.destination?.hasRoute<Routes.Home>() == true -> AppTab.HOME
            else -> null
        }
        if (tab != null) lastTab = tab
    }

    val isMediaListScreen = backStackEntry?.destination?.hasRoute<Routes.MediaList>() == true
    val isArtistScreen = backStackEntry?.destination?.hasRoute<Routes.Artist>() == true
    val isArtistListScreen = backStackEntry?.destination?.hasRoute<Routes.ArtistList>() == true
    val isLibraryListScreen = backStackEntry?.destination?.hasRoute<Routes.LibraryList>() == true
    val isDownloadsScreen = backStackEntry?.destination?.hasRoute<Routes.Downloads>() == true
    val isLoginScreen = backStackEntry?.destination?.hasRoute<Routes.Login>() == true
    val isAccountChannelScreen = backStackEntry?.destination?.hasRoute<Routes.AccountChannel>() == true
    val isHashtagShortsScreen = backStackEntry?.destination?.hasRoute<Routes.HashtagShorts>() == true
    val isDetailScreen = isMediaListScreen || isArtistScreen || isArtistListScreen || isLibraryListScreen || isDownloadsScreen || isLoginScreen || isAccountChannelScreen || isHashtagShortsScreen
    val isShortsScreen = backStackEntry?.destination?.hasRoute<Routes.Shorts>() == true
    val isFeedScreen = backStackEntry?.destination?.hasRoute<Routes.Feed>() == true
    val isTrackInfoScreen = backStackEntry?.destination?.hasRoute<Routes.TrackInfo>() == true
    val navContext = androidx.compose.ui.platform.LocalContext.current
    val rootActivity = remember(navContext) {
        generateSequence(navContext) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<com.vztechcore.vztune.MainActivity>().firstOrNull()
    }

    val playback = LocalNowPlaying.current
    val track = playback.currentTrack

    val miniPlayerVm: MiniPlayerViewModel = hiltViewModel()
    val bannerVm: DownloadBannerViewModel = hiltViewModel()
    val menuVm: TrackMenuViewModel = hiltViewModel()

    val dominantColor = rememberDominantColor(track?.thumbnailUrl)
    val isMinimized by miniPlayerVm.isMinimized.collectAsStateWithLifecycle()
    val bannerTrack by bannerVm.bannerTrack.collectAsStateWithLifecycle()

    val favoriteKeys by menuVm.favoriteKeys.collectAsStateWithLifecycle()
    val downloadedKeys by menuVm.downloadedKeys.collectAsStateWithLifecycle()
    val activeDownloads by menuVm.activeDownloads.collectAsStateWithLifecycle()
    val localPlaylists by menuVm.localPlaylists.collectAsStateWithLifecycle()
    val resolvedAlbum by menuVm.resolvedAlbum.collectAsStateWithLifecycle()

    var activeMenu by remember { mutableStateOf<ActiveTrackMenu?>(null) }

    fun openTrackMenu(
        targetTrack: Track,
        context: TrackMenuContext = TrackMenuContext.DEFAULT,
        localPlaylistId: String? = null,
    ) {
        menuVm.resolveAlbumFor(targetTrack)
        activeMenu = ActiveTrackMenu(targetTrack, context, localPlaylistId)
    }

    LaunchedEffect(Unit) {
        menuVm.navigationEvent.collect { event ->
            when (event) {
                is TrackMenuViewModel.MenuNavigationEvent.OpenAlbum -> navController.openAlbum(event.album)
                is TrackMenuViewModel.MenuNavigationEvent.OpenArtist -> navController.navigate(
                    Routes.Artist(event.artist.id, event.artist.name, event.artist.thumbnailUrl, isYouTubeChannel = event.artist.source == Source.YOUTUBE)
                )
            }
        }
    }

    LaunchedEffect(backStackEntry?.destination?.route) {
        if (backStackEntry?.destination?.hasRoute<Routes.Search>() == true) {
            miniPlayerVm.setMinimized(true)
        }
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -30f) miniPlayerVm.setMinimized(true)
                else if (available.y > 30f) miniPlayerVm.setMinimized(false)
                return Offset.Zero
            }
        }
    }

    activeMenu?.let { menu ->
        val key = StoredTrack.from(menu.track).key
        TrackOptionsSheet(
            track = menu.track,
            menuContext = menu.context,
            resolvedAlbum = resolvedAlbum,
            isFavorite = key in favoriteKeys,
            isDownloaded = key in downloadedKeys,
            downloadItem = activeDownloads[key],
            localPlaylists = localPlaylists,
            onDismiss = { activeMenu = null },
            onRemoveFromRecentHistory = menuVm::onRemoveFromRecentHistory,
            onRemoveFromLocalPlaylist = { t ->
                menu.localPlaylistId?.let { pid -> menuVm.onRemoveFromLocalPlaylist(pid, t) }
            },
            onToggleFavorite = menuVm::onToggleFavorite,
            onAddToPlaylist = menuVm::onAddToPlaylist,
            onRemoveFromPlaylist = menuVm::onRemoveFromLocalPlaylist,
            onCreatePlaylist = menuVm::createPlaylistAndAddTrack,
            onCreatePlaylistWithDescription = menuVm::createPlaylistAndAddTrackWithDescription,
            onPlayNext = menuVm::onPlayNext,
            onAddToQueue = menuVm::onAddToQueue,
            onDownload = menuVm::onDownload,
            onRemoveDownload = menuVm::onRemoveDownload,
            onOpenDownloadsScreen = { navController.navigate(Routes.Downloads) },
            onOpenAlbum = { album -> navController.openAlbum(album) },
            onOpenAlbumForTrack = menuVm::onOpenAlbumForTrack,
            onOpenArtistByName = menuVm::onOpenArtistByName,
            onOpenArtistForTrack = menuVm::onOpenArtistForTrack,
            onOpenChannelForTrack = menuVm::onOpenChannelForTrack,
            onStartRadio = menuVm::onStartRadio,
            onTrackInfo = { t -> navController.navigateToTrackInfo(t) },
        )
    }

    EclipseBackground(baseColor = dominantColor) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.Home,

                enterTransition = { EnterTransition.None },

                exitTransition = { vzHoldTransition() },
                popEnterTransition = { vzPopEnterTransition() },
                popExitTransition = { vzPopExitTransition() },
            ) {
                composable<Routes.Home> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.HOME)) {
                        Box(Modifier.fillMaxSize())
                    }
                }
                composable<Routes.Feed> { feedEntry ->
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.FEED)) {
                        val vm: ShortsViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val activity = remember(context) {
                            generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                                .filterIsInstance<com.vztechcore.vztune.MainActivity>().first()
                        }
                        LaunchedEffect(backStackEntry, activity.isInShortsPiP) {
                            if (backStackEntry == feedEntry && !activity.isShortsPiPActive() &&
                                activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                                vm.resumeFromRemembered()
                            } else if (backStackEntry != feedEntry && !activity.isShortsPiPActive()) {
                                vm.pauseAndRememberPosition()
                            }
                        }
                        DisposableEffect(feedEntry) {
                            onDispose {
                                if (!activity.isShortsPiPActive()) {
                                    vm.pauseAndRememberPosition()
                                }
                            }
                        }
                        ShortsScreen(
                            activityLifecycle = activity.lifecycle,
                            isCurrentDestination = { navController.currentBackStackEntry == feedEntry },
                            isInPiP = activity.isInShortsPiP,
                            isPiPActive = activity::isShortsPiPActive,
                            onPauseAndRemember = vm::pauseAndRememberPosition,
                            onResumeRemembered = vm::resumeFromRemembered,
                            onEnterPiP = { if (vm.player.isPlaying) activity.requestShortsPiP(vm::pauseAndRememberPosition) },
                            state = state,
                            player = vm.player,
                            onBackClick = { },
                            onPageSettled = vm::onPageSettled,
                            onTogglePlayPause = vm::togglePlayPause,
                            onToggleMute = vm::toggleMute,
                            onSpeedChange = vm::setSpeed,
                            onQualityModeSelect = vm::selectQualityMode,
                            onToggleFavorite = vm::toggleFavorite,
                            onToggleFollow = vm::toggleFollow,
                            onRetry = vm::retryCurrent,
                            onLoadComments = vm::loadComments,
                            onLoadMoreComments = vm::loadMoreComments,
                            onRetryComments = vm::retryComments,
                            onReplies = vm::loadShortReplies,
                            onSortComments = vm::sortComments,
                            onLoadCommentAuthor = vm::loadCommentAuthor,
                            isFollowingCommentAuthor = vm::isFollowingCommentAuthor,
                            onFollowCommentAuthor = vm::toggleCommentAuthor,
                            onOpenCommentAuthor = { id, name, avatar ->
                                vm.pauseAndRememberPosition()
                                navController.navigate(Routes.Artist(id = id, name = name, thumbnailUrl = avatar, isYouTubeChannel = true))
                            },
                            onOpenChannel = {
                                if (state.channelId.isNotBlank()) {
                                    vm.pauseAndRememberPosition()
                                    navController.navigate(
                                        Routes.Artist(
                                            id = state.channelId,
                                            name = state.channelName,
                                            thumbnailUrl = state.channelAvatarUrl,
                                            isYouTubeChannel = true,
                                            initialTab = 3,
                                        )
                                    )
                                }
                            },
                            onPostComment = vm::postShortComment,
                            onLikeComment = vm::toggleShortCommentLike,
                            commentPosting = state.commentPosting,
                            isFeedMode = true,
                            onOpenHashtag = { tag ->
                                vm.pauseAndRememberPosition()
                                navController.navigate(Routes.HashtagShorts(tag = tag))
                            },
                        )
                    }
                }

                composable<Routes.Library> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.LIBRARY)) {
                        val vm: LibraryViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        LibraryScreen(
                            state = state,
                            onTabSelected = vm::onTabSelected,
                            onShortcutClick = { navController.navigate(Routes.LibraryList(it.name)) },
                            onTrackClick = vm::onTrackClick,
                            onShortClick = ::openLibraryShort,
                            onTrackInfoClick = { t ->
                                openTrackMenu(t, context = TrackMenuContext.RECENT_HISTORY)
                            },
                            onPlaylistClick = { item ->
                                navController.navigate(
                                    Routes.MediaList(
                                        id = item.id,

                                        isAlbum = item.isAlbum,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.imageUrl,
                                        sourceName = item.sourceName,
                                    )
                                )
                            },
                            onCreatePlaylist = { name, cover -> vm.createPlaylist(name, cover) },
                            onCreatePlaylistWithDescription = vm::createPlaylist,
                        )
                    }
                }

                composable<Routes.LibraryList> { entry ->
                    ScreenSlideIn(fromLeft = false) {
                        val vm: LibraryListViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val route = entry.toRoute<Routes.LibraryList>()
                        LibraryListScreen(
                            state = state,
                            settings = route.settings,
                            onBackClick = { navController.popBackStack() },
                            onPlaySelection = vm::playSelection,
                            onShortClick = ::openLibraryShort,
                            onCachePolicy = vm::changePolicy,
                            onRemoveSound = vm::removeSound,
                            onOpenSoundSource = { sound ->
                                val vid = sound.sourceShortId
                                if (vid != null && vid.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                                    val item = Track(id = vid, title = sound.title, artist = sound.creator.orEmpty(),
                                        thumbnailUrl = sound.thumbnailUrl, source = Source.YOUTUBE, libraryKind = LibraryMediaKind.SHORT)
                                    openLibraryShort(item, listOf(item))
                                }
                            },
                            onOpenSettings = { navController.navigate(route.copy(settings = true)) },
                            onTrackInfoClick = { t -> openTrackMenu(t, context = TrackMenuContext.DEFAULT) },
                            onArtistClick = { artist ->
                                navController.navigate(Routes.Artist(artist.id, artist.name, artist.thumbnailUrl, isYouTubeChannel = artist.isYouTubeChannel, verifiedKind = artist.verifiedKind))
                            },
                            onDownloadsHistoryClick = { navController.navigate(Routes.Downloads) },
                        )
                    }
                }

                composable<Routes.Downloads> {
                    ScreenSlideIn(fromLeft = false) {
                        val vm: DownloadsViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        DownloadsScreen(
                            state = state,
                            onBackClick = { navController.popBackStack() },
                            onTabSelected = vm::onTabSelected,
                            onTogglePauseResume = vm::onTogglePauseResume,
                            onCancelDownload = vm::onCancelDownload,
                            onDeleteDownload = vm::onDeleteDownload,
                            onPlayTrack = vm::onPlayTrack,
                            onOpenShort = { track -> openLibraryShort(track, listOf(track)) },
                            onPauseAll = vm::onPauseAll,
                            onResumeAll = vm::onResumeAll,
                            onCancelAll = vm::onCancelAll,
                        )
                    }
                }

                composable<Routes.Account> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.ACCOUNT)) {
                        AccountScreen(
                            onOpenMyChannel = {
                                navController.navigate(Routes.AccountChannel) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenChannel = { id, name, avatar ->
                                navController.navigate(
                                    Routes.Artist(
                                        id = id,
                                        name = name,
                                        thumbnailUrl = avatar,
                                        isYouTubeChannel = true,
                                    )
                                )
                            },
                            onOpenPlaylist = { playlist ->
                                navController.navigate(
                                    Routes.MediaList(
                                        id = playlist.id,
                                        isAlbum = false,
                                        title = playlist.title,
                                        subtitle = "${playlist.videoCount} vídeos",
                                        thumbnailUrl = playlist.thumbnailUrl,
                                        sourceName = "YOUTUBE",
                                    )
                                )
                            },
                            onOpenLogin = {
                                navController.navigate(Routes.Login) { launchSingleTop = true }
                            },
                            onOpenSearch = {
                                navController.navigate(Routes.Search) { launchSingleTop = true }
                            },
                            onGoHome = {
                                if (!navController.popBackStack<Routes.Home>(inclusive = false)) {
                                    navController.navigate(Routes.Home) { launchSingleTop = true }
                                }
                            },
                        )
                    }
                }

                composable<Routes.AccountChannel> {
                    ScreenSlideIn(fromLeft = false) {
                        AccountChannelScreen(
                            onBack = { navController.popBackStack() },
                            onOpenSearch = {
                                navController.navigate(Routes.Search) { launchSingleTop = true }
                            },
                        )
                    }
                }

                composable<Routes.Search> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.SEARCH)) {
                        val vm: SearchViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()

                        LaunchedEffect(Unit) {
                            vm.navigationEvent.collect { event ->
                                when (event) {
                                    is SearchViewModel.NavigationEvent.OpenPlaylist -> navController.navigate(
                                        Routes.MediaList(
                                            id = event.id,
                                            isAlbum = false,
                                            title = event.title,
                                            subtitle = event.owner,
                                            thumbnailUrl = event.thumbnailUrl,
                                            sourceName = event.sourceName,
                                        )
                                    )
                                    is SearchViewModel.NavigationEvent.OpenArtist -> navController.navigate(
                                        Routes.Artist(
                                            id = event.id,
                                            name = event.name,
                                            thumbnailUrl = event.thumbnailUrl,
                                            isYouTubeChannel = event.isYouTubeChannel,
                                            verifiedKind = event.verifiedKind,
                                        )
                                    )
                                    is SearchViewModel.NavigationEvent.OpenShort -> {
                                        if (navController.currentDestination?.hasRoute<Routes.Search>() == true) {
                                            navController.navigate(Routes.Shorts(
                                                feedKey = ShortsFeed.put(listOf(event.track)),
                                                startIndex = 0,
                                                channelId = event.channelId,
                                                channelName = event.channelName,
                                                channelAvatarUrl = event.avatarUrl,
                                                channelHandle = event.handle,
                                            )) { launchSingleTop = true }
                                        }
                                    }
                                    is SearchViewModel.NavigationEvent.OpenAlbum -> navController.navigate(
                                        Routes.MediaList(
                                            id = event.id,
                                            isAlbum = true,
                                            title = event.title,
                                            subtitle = event.artist,
                                            thumbnailUrl = event.thumbnailUrl,
                                        )
                                    )
                                }
                            }
                        }

                        SearchScreen(
                            state = state,
                            favoriteKeys = favoriteKeys,
                            downloadedKeys = downloadedKeys,
                            activeDownloads = activeDownloads,
                            localPlaylists = localPlaylists,
                            resolvedAlbum = resolvedAlbum,
                            onHome = {
                                if (!navController.popBackStack<Routes.Home>(inclusive = false)) {
                                    navController.navigate(Routes.Home) { launchSingleTop = true }
                                }
                            },
                            searchByLyrics = vm::searchLyrics,
                            onOpenVisit = { navController.navigate(Routes.Artist(it.id, it.name, it.avatar, it.channel, verifiedKind = it.verifiedKind)) },
                            onVisitPlay = vm::playVisit,
                            onVisitFollow = vm::followVisit,
                            followsVisit = vm::followsVisit,
                            onQueryChange = vm::onQueryChange,
                            onFocusChanged = vm::onFocusChanged,
                            onFilterSelect = vm::onFilterSelect,
                            onSubmit = vm::onSubmit,
                            onRefresh = vm::onRefresh,
                            onRemoveHistory = vm::onRemoveHistory,
                            onClearHistory = vm::onClearHistory,
                            onLoadMore = vm::onLoadMore,
                            onHitClick = vm::onHitClick,
                            onPlayNextClick = vm::onPlayNextClick,
                            onAddToQueueClick = vm::onAddToQueueClick,
                            onToggleFavorite = vm::onToggleFavorite,
                            onAddToPlaylist = vm::onAddToPlaylist,
                            onRemoveFromPlaylist = menuVm::onRemoveFromLocalPlaylist,
                            onCreatePlaylist = menuVm::createPlaylistAndAddTrack,
                            onCreatePlaylistWithDescription = menuVm::createPlaylistAndAddTrackWithDescription,
                            onDownloadTrack = vm::onDownloadTrack,
                            onRemoveDownload = vm::onRemoveDownload,
                            onOpenDownloadsScreen = { navController.navigate(Routes.Downloads) },
                            onPrepareTrackMenu = { t -> menuVm.resolveAlbumFor(t) },
                            onOpenAlbum = { album -> navController.openAlbum(album) },
                            onOpenArtistByName = vm::onOpenArtistByName,
                        onOpenArtistForTrack = vm::onOpenArtistForTrack,
                        onOpenChannelForTrack = menuVm::onOpenChannelForTrack,
                            onTrackInfoClick = { navController.navigateToTrackInfo(it) },
                        )
                    }
                }

                composable<Routes.MediaList> {
                    ScreenSlideIn(fromLeft = false) {
                        val vm: MediaListViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val playlistId = state.listId
                        val menuCtx = when {
                            state.isAlbum -> TrackMenuContext.DEFAULT
                            state.isLocal || isLocalPlaylistId(playlistId) -> TrackMenuContext.LOCAL_PLAYLIST
                            else -> TrackMenuContext.EXTERNAL_PLAYLIST
                        }

                        LaunchedEffect(Unit) {
                            vm.navigationEvent.collect { event ->
                                when (event) {
                                    is MediaListViewModel.NavigationEvent.OpenArtist -> navController.navigate(
                                        Routes.Artist(event.artist.id, event.artist.name, event.artist.thumbnailUrl, isYouTubeChannel = event.artist.source == Source.YOUTUBE)
                                    )
                                    MediaListViewModel.NavigationEvent.CloseScreen -> navController.popBackStack()
                                }
                            }
                        }

                        MediaListScreen(
                            state = state,
                            activeDownloads = activeDownloads,
                            onBackClick = { navController.popBackStack() },
                            onTabSelected = vm::onTabSelected,
                            onTrackClick = vm::onTrackClick,
                            onPlayAllClick = vm::onPlayAll,
                            onShuffleClick = vm::onShuffle,
                            onSortSelected = vm::onSortOrderSelected,
                            onReorder = vm::onReorder,
                            onStartShuffle = vm::startShuffle,
                            onShuffleOnce = vm::shuffleOnce,
                            onStopShuffle = vm::stopShuffle,
                            onPlayNextClick = vm::onPlayNextClick,
                            onAddToQueueClick = vm::onAddToQueueClick,
                            onTrackInfoClick = { t ->
                                openTrackMenu(
                                    targetTrack = t,
                                    context = menuCtx,
                                    localPlaylistId = playlistId.takeIf { menuCtx == TrackMenuContext.LOCAL_PLAYLIST },
                                )
                            },
                            onFavoriteClick = vm::onFavoriteClick,
                            onPlayNextAll = vm::onPlayNextAll,
                            onAddToQueueAll = vm::onAddToQueueAll,
                            onDownloadAll = vm::onDownloadAll,
                            onOpenDownloadsScreen = { navController.navigate(Routes.Downloads) },
                            onOpenArtistByName = vm::onOpenArtistByName,
                            onOpenArtist = vm::onOpenArtist,
                            onAlbumClick = { album ->
                                if (album.id != state.listId) navController.openAlbum(album)
                            },
                            onDeleteLocalPlaylist = vm::onDeleteLocalPlaylist,
                            onRenameLocalPlaylist = vm::onRenameLocalPlaylist,
                            onChangeLocalPlaylistCover = vm::onChangeLocalPlaylistCover,
                            onRestoreLocalPlaylistCover = vm::onRestoreLocalPlaylistCover,
                            onRemoveLocalTracks = vm::onRemoveLocalTracks,
                            playlistActions = vm,
                        )
                    }
                }

                composable<Routes.Artist> { entry ->
                    val visit = entry.toRoute<Routes.Artist>()
                    if (Auth.isOwnChannel(visit.id)) {
                        LaunchedEffect(visit.id) {
                            navController.navigate(Routes.Account) {
                                popUpTo(entry.destination.id) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                        return@composable
                    }
                    ScreenSlideIn(fromLeft = false) {
                        val vm: ArtistViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(entry, state.name, state.thumbnailUrl, state.subscribers, state.verifiedKind) {
                            menuVm.recordProfileVisit(SearchProfileVisit(
                                visit.id, state.name.ifBlank { visit.name }, state.thumbnailUrl ?: visit.thumbnailUrl,
                                visit.isYouTubeChannel, state.subscribers,
                                verifiedKind = state.verifiedKind,
                            ))
                        }
                        ArtistScreen(
                            state = state,
                            onBackClick = { navController.popBackStack() },
                            onRandomClick = vm::onRandomClick,
                        onPlayAllClick = vm::onPlayAllClick,
                            onFollowClick = vm::onFollowClick,
                            onSongClick = vm::onSongClick,
                            onVideoClick = vm::onVideoClick,
                            onTrackInfoClick = { t -> openTrackMenu(t, context = TrackMenuContext.DEFAULT) },
                            onAlbumClick = { navController.openAlbum(it) },
                            onPlaylistClick = { navController.openPlaylist(it) },
                            onArtistClick = { artist ->
                                navController.navigate(Routes.Artist(artist.id, artist.name, artist.thumbnailUrl, isYouTubeChannel = artist.source == Source.YOUTUBE))
                            },
                            onSeeAllClick = { kind, ref ->
                                navController.navigate(
                                    Routes.ArtistList(
                                        artistId = state.artistId,
                                        artistName = state.name,
                                        kind = kind.name,
                                        browseId = ref.browseId,
                                        params = ref.params,
                                    )
                                )
                            },
favoriteKeys = favoriteKeys,
onToggleFavorite = { track ->
    menuVm.onToggleFavorite(if (state.shorts.any { it.id == track.id && it.source == track.source })
        track.copy(libraryKind = LibraryMediaKind.SHORT) else track)
},
onShortClick = { t ->
    val idx = state.shorts.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
    val feedKey = ShortsFeed.put(state.shorts)
    navController.navigate(
        Routes.Shorts(
            feedKey = feedKey,
            startIndex = idx,
            channelId = state.artistId,
            channelName = state.name,
            channelAvatarUrl = state.thumbnailUrl,
            channelHandle = state.channelHandle,
        )
    )
},
                            onLoadMoreChannelVideos = vm::loadMoreChannelVideos,
                            onLoadMoreChannelPlaylists = vm::loadMoreChannelPlaylists,
                            onLoadMoreChannelShorts = vm::loadMoreChannelShorts,
                            onToggleYouTubeSubscribe = vm::onToggleYouTubeSubscribe,
                            onPlaylistPlayNext = vm::onPlaylistPlayNext,
                            onPlaylistAddToQueue = vm::onPlaylistAddToQueue,
                            onSavePlaylistToLibrary = vm::onSavePlaylistToLibrary,

                            onChannelTabSelected = vm::onChannelTabSelected,
                            onChannelScrollSaved = vm::onChannelScrollSaved,
                            onProfileClick = { profile ->
                                navController.navigate(
                                    Routes.Artist(profile.id, profile.name, profile.thumbnailUrl, isYouTubeChannel = profile.source == Source.YOUTUBE, verifiedKind = profile.verifiedKind)
                                ) { popUpTo<Routes.Artist> { inclusive = true } }
                            },
                        )
                    }
                }

                composable<Routes.ArtistList> {
                    ScreenSlideIn(fromLeft = false) {
                        val vm: ArtistListViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        ArtistListScreen(
                            state = state,
                            onBackClick = { navController.popBackStack() },
                            onLoadMore = vm::onLoadMore,
                            onTrackClick = vm::onTrackClick,
                            onTrackInfoClick = { t -> openTrackMenu(t, context = TrackMenuContext.DEFAULT) },
                            onAlbumClick = { navController.openAlbum(it) },
                            onPlaylistClick = { navController.openPlaylist(it) },
                        )
                    }
                }

composable<Routes.Shorts> { shortsEntry ->
    ScreenSlideIn(fromLeft = false) {
        val vm: ShortsViewModel = hiltViewModel()
        val state by vm.uiState.collectAsStateWithLifecycle()
        val context = androidx.compose.ui.platform.LocalContext.current
        val activity = remember(context) {
            generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<com.vztechcore.vztune.MainActivity>().first()
        }
        LaunchedEffect(backStackEntry, activity.isInShortsPiP) {
            if (backStackEntry == shortsEntry && !activity.isShortsPiPActive() &&
                activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                vm.resumeFromRemembered()
            }
        }
        ShortsScreen(
            activityLifecycle = activity.lifecycle,
            isCurrentDestination = { navController.currentBackStackEntry == shortsEntry },
            isInPiP = activity.isInShortsPiP,
            isPiPActive = activity::isShortsPiPActive,
            onPauseAndRemember = vm::pauseAndRememberPosition,
            onResumeRemembered = vm::resumeFromRemembered,
            onEnterPiP = { if (vm.player.isPlaying) activity.requestShortsPiP(vm::pauseAndRememberPosition) },
            state = state,
            player = vm.player,
            onBackClick = { navController.popBackStack() },
            onPageSettled = vm::onPageSettled,
            onTogglePlayPause = vm::togglePlayPause,
            onToggleMute = vm::toggleMute,
            onSpeedChange = vm::setSpeed,
onQualityModeSelect = vm::selectQualityMode,
            onToggleFavorite = vm::toggleFavorite,
            onToggleFollow = vm::toggleFollow,
            onRetry = vm::retryCurrent,
            onLoadComments = vm::loadComments,
            onLoadMoreComments = vm::loadMoreComments,
            onRetryComments = vm::retryComments,
            onReplies = vm::loadShortReplies,
            onSortComments = vm::sortComments,
            onLoadCommentAuthor = vm::loadCommentAuthor,
            isFollowingCommentAuthor = vm::isFollowingCommentAuthor,
            onFollowCommentAuthor = vm::toggleCommentAuthor,
            onOpenCommentAuthor = { id, name, avatar ->
                vm.pauseAndRememberPosition()
                navController.navigate(Routes.Artist(id = id, name = name, thumbnailUrl = avatar, isYouTubeChannel = true))
            },
            onOpenChannel = {
                if (state.channelId.isNotBlank()) {
                    vm.pauseAndRememberPosition()
                    navController.navigate(
                    Routes.Artist(
                        id = state.channelId,
                        name = state.channelName,
                        thumbnailUrl = state.channelAvatarUrl,
                        isYouTubeChannel = true,
                        initialTab = 3,
                    )
                    )
                }
            },
            onPostComment = vm::postShortComment,
            onLikeComment = vm::toggleShortCommentLike,
            commentPosting = state.commentPosting,
            onOpenHashtag = { tag ->
                vm.pauseAndRememberPosition()
                navController.navigate(Routes.HashtagShorts(tag = tag))
            },
        )
    }
}
                composable<Routes.HashtagShorts> {
                    ScreenSlideIn(fromLeft = false) {
                        val vm: HashtagShortsViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        HashtagShortsScreen(
                            state = state,
                            favoriteKeys = favoriteKeys,
                            onBackClick = {
                                vm.clearTempCache()
                                navController.popBackStack()
                            },
                            onLoadMore = vm::loadMore,
                            onRetry = vm::retry,
                            onToggleFavorite = vm::toggleFavorite,
                            onShortClick = { track ->
                                val idx = state.items.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                navController.navigate(
                                    Routes.Shorts(
                                        feedKey = ShortsFeed.put(state.items),
                                        startIndex = idx,
                                        channelId = "",
                                        channelName = track.artist,
                                        channelAvatarUrl = track.channelAvatarUrl,
                                    )
                                )
                            },
                        )
                    }
                }
                                composable<Routes.Login> {
                    ScreenSlideIn(fromLeft = false) {
                        LoginScreen(onBackClick = { navController.popBackStack() })
                    }
                }
composable<Routes.TrackInfo> {
                    ScreenSlideIn(fromLeft = false) {
                        val vm: TrackInfoViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        TrackInfoScreen(
                            state = state,
                            isDownloaded = state.isDownloaded,
                            onBackClick = { navController.popBackStack() },
                            onFavoriteClick = vm::onFavoriteClick,
                            onAddToPlaylist = vm::onAddToPlaylist,
                            onDownloadClick = {
                                if (state.isDownloaded) vm.onRemoveDownloadClick() else vm.onDownloadClick()
                            },
                        )
                    }
                }
            }

            PlaybackChrome(
                navController = navController,
                currentTab = currentTab,
                playback = playback,
                track = track,
                dominantColor = dominantColor,
                miniPlayerVm = miniPlayerVm,
                isMinimized = isMinimized,
                isDetailScreen = isDetailScreen,
isTrackInfoScreen = isTrackInfoScreen,
isShortsScreen = isShortsScreen,
                isFeedScreen = isFeedScreen,
                isInPiP = rootActivity?.isInShortsPiP == true,
                bannerTrack = bannerTrack,
                onDismissBanner = bannerVm::dismissBanner,
                onViewDownloadsClick = { navController.navigate(Routes.Downloads) },
            )

            InfoBarHost(InfoCenter.GLOBAL)
        }
    }
}

@Composable
private fun Placeholder(message: String) {
    Box(Modifier.fillMaxSize()) {
        Text(text = message, color = VzOnSurface, modifier = Modifier.align(Alignment.Center))
        AppCredits(Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
    }
}
