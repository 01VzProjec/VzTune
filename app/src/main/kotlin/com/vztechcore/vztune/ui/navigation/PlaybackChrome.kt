/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.player.PlaybackState
import com.vztechcore.vztune.ui.components.notifications.DownloadStartedBanner
import com.vztechcore.vztune.ui.components.layout.AppBottomBar
import com.vztechcore.vztune.ui.components.player.MiniPlayerBar
import com.vztechcore.vztune.ui.screens.main.MiniPlayerViewModel

@Composable
fun BoxScope.PlaybackChrome(
    navController: NavController,
    currentTab: AppTab,
    playback: PlaybackState,
    track: Track?,
    dominantColor: Color,
    miniPlayerVm: MiniPlayerViewModel,
    isMinimized: Boolean,
    isDetailScreen: Boolean,
    isTrackInfoScreen: Boolean,
    isShortsScreen: Boolean = false,
    isFeedScreen: Boolean = false,
    isInPiP: Boolean = false,
    bannerTrack: Track? = null,
    onDismissBanner: () -> Unit = {},
    onViewDownloadsClick: () -> Unit = {},
) {
    if (isShortsScreen || isInPiP) return
    val accountState by AccountRepo.account.collectAsStateWithLifecycle()
    val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()
    val activeKey by Auth.activeAccountKey.collectAsStateWithLifecycle()
    val isLocalActive = sessionGen >= 0L && activeKey != null &&
        Auth.activeAccountType == Auth.AccountType.LOCAL &&
        Auth.activeAccountId == Auth.LOCAL_ACCOUNT_ID
    val showAccountTab = accountState.isLoggedIn || isLocalActive
    val resolvedAvatar = if (isLocalActive) {
        Auth.channelAvatarUrl
    } else {
        accountState.avatarUrl ?: Auth.channelAvatarUrl
    }
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (isFeedScreen) {
            AppBottomBar(
                selected = currentTab,
                onSelect = { navController.navigateToTab(it) },
                docked = true,
                isLoggedIn = showAccountTab,
                avatarUrl = resolvedAvatar,
            )
            return@Column
        }
        DownloadStartedBanner(
            track = bannerTrack,
            onDismiss = onDismissBanner,
            onViewClick = onViewDownloadsClick,
        )
        if (!isTrackInfoScreen) {
            when {
                track != null && isDetailScreen -> {
                    MiniPlayerBar(
                        track = track,
                        isPlaying = playback.isPlaying,
                        isLoading = playback.isLoading,
                        progress = playback.progress,
                        dominantColor = dominantColor,
                        onPlayPauseClick = miniPlayerVm::togglePlayPause,
                        onNextClick = miniPlayerVm::next,
                        onPrevClick = miniPlayerVm::previous,
                        hasFailed = playback.hasFailed,
                        onRetryClick = miniPlayerVm::retry,
                        onClick = { },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                track != null -> {
                    AnimatedVisibility(
                        visible = isMinimized,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        ) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)) + fadeOut(),
                        modifier = Modifier
                            .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.75f))
                                    .clickable { miniPlayerVm.setMinimized(false) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = currentTab.selectedIcon,
                                    contentDescription = "Abrir Menu",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            MiniPlayerBar(
                                compact = true,
                                track = track,
                                isPlaying = playback.isPlaying,
                                isLoading = playback.isLoading,
                                progress = playback.progress,
                                dominantColor = dominantColor,
                                onPlayPauseClick = miniPlayerVm::togglePlayPause,
                                onNextClick = miniPlayerVm::next,
                                hasFailed = playback.hasFailed,
                                onRetryClick = miniPlayerVm::retry,
                                onClick = { },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = !isMinimized,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        ) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300)) + fadeOut(),
                    ) {
                        Column {
                            MiniPlayerBar(
                                track = track,
                                isPlaying = playback.isPlaying,
                                isLoading = playback.isLoading,
                                progress = playback.progress,
                                dominantColor = dominantColor,
                                onPlayPauseClick = miniPlayerVm::togglePlayPause,
                                onNextClick = miniPlayerVm::next,
                                onPrevClick = miniPlayerVm::previous,
                                hasFailed = playback.hasFailed,
                                onRetryClick = miniPlayerVm::retry,
                                onClick = { },
                            )
                            AppBottomBar(
                                selected = currentTab,
                                onSelect = { navController.navigateToTab(it) },
                                isLoggedIn = showAccountTab,
                                avatarUrl = resolvedAvatar,
                            )
                        }
                    }
                }
                !isDetailScreen -> {
                    AppBottomBar(
                        selected = currentTab,
                        onSelect = { navController.navigateToTab(it) },
                        isLoggedIn = showAccountTab,
                        avatarUrl = resolvedAvatar,
                    )
                }
            }
        }
    }
}
