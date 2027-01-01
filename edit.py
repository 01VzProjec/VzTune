#!/usr/bin/env python3
"""
Updates ONLY:
  app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt

What this fixes / improves:
- Actually renders account.bannerUrl inside the banner box using Coil AsyncImage
  (ContentScale.Crop) with the dark gradient as fallback when null/blank.
- Adds tap-to-view fullscreen overlay for both banner and avatar using VzTune's
  existing ImageViewerOverlay + background blur.
- Redesigns AccountScreen into a cleaner, organic YouTube-style channel header
  (overlapping circular avatar, crisp profile status, quick action pills).
- Reuses the shared ui.components.layout.SectionHeader instead of redefining it locally.
"""

from pathlib import Path
import sys

TARGET_REL = Path(
    "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt"
)

NEW_ACCOUNT_SCREEN = r'''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.data.auth.AccountState
import com.vztechcore.vztune.data.auth.ConnectionState
import com.vztechcore.vztune.data.auth.PlaylistInfo
import com.vztechcore.vztune.data.auth.PublishedVideoInfo
import com.vztechcore.vztune.data.auth.SubscribedChannel
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.components.feedback.Loading
import com.vztechcore.vztune.ui.components.layout.SectionHeader
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ChevronRight
import com.vztechcore.vztune.ui.icons.actions.OpenInNew
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.Sync
import kotlinx.coroutines.launch

private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.10f)
private val PillSurface = Color.White.copy(alpha = 0.10f)
private val MutedText = Color.White.copy(alpha = 0.64f)
private val SubtleText = Color.White.copy(alpha = 0.44f)

@Composable
fun AccountScreen(
    onOpenChannel: (channelId: String, name: String, avatarUrl: String?) -> Unit,
    onOpenPlaylist: (PlaylistInfo) -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        AccountRepo.onEnterPage()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(
                    if (viewerImageUrl != null) Modifier.blur(16.dp) else Modifier,
                ),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            // Top header bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sua conta",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (account.isLoggedIn) {
                        IconButton(
                            onClick = { scope.launch { AccountRepo.refreshManual() } },
                            enabled = !account.isSyncing,
                        ) {
                            Icon(
                                imageVector = AppIcons.Sync,
                                contentDescription = "Atualizar conta",
                                tint = if (account.isSyncing) SubtleText else Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        val cid = account.channelId
                        if (!cid.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    onOpenChannel(
                                        cid,
                                        account.channelName.orEmpty().ifBlank { "Meu canal" },
                                        account.avatarUrl,
                                    )
                                },
                            ) {
                                Icon(
                                    imageVector = AppIcons.OpenInNew,
                                    contentDescription = "Abrir canal",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (!account.isLoggedIn) {
                item {
                    SignedOutCard(onOpenLogin = onOpenLogin)
                }
                return@LazyColumn
            }

            // YouTube-style banner + overlapping avatar header
            item {
                AccountProfileHeader(
                    account = account,
                    onOpenChannel = {
                        val cid = account.channelId ?: return@AccountProfileHeader
                        onOpenChannel(
                            cid,
                            account.channelName.orEmpty().ifBlank { "Meu canal" },
                            account.avatarUrl,
                        )
                    },
                    onRefresh = {
                        if (!account.isSyncing) {
                            scope.launch { AccountRepo.refreshManual() }
                        }
                    },
                    onViewImage = { url -> viewerImageUrl = url },
                )
            }

            // Quick account stats grid
            item {
                Spacer(Modifier.height(18.dp))
                AccountStatsRow(account = account)
            }

            // Subscribed channels carousel
            if (account.subscribedChannels.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(
                        title = "Inscrições (${account.subscribedChannels.size})",
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(account.subscribedChannels, key = { it.id }) { channel ->
                            SubscribedChannelItem(
                                channel = channel,
                                onClick = {
                                    onOpenChannel(channel.id, channel.name, channel.avatarUrl)
                                },
                            )
                        }
                    }
                }
            }

            // Playlists carousel
            if (account.myPlaylists.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(
                        title = "Suas playlists (${account.myPlaylists.size})",
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(account.myPlaylists, key = { it.id }) { playlist ->
                            AccountPlaylistCard(
                                playlist = playlist,
                                onClick = { onOpenPlaylist(playlist) },
                            )
                        }
                    }
                }
            }

            // Published videos section
            if (account.myPublishedVideos.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(
                        title = "Seus vídeos (${account.myPublishedVideos.size})",
                    )
                    Spacer(Modifier.height(6.dp))
                }
                items(account.myPublishedVideos, key = { it.id }) { video ->
                    PublishedVideoRow(video = video)
                }
            }

            // Syncing indicator
            if (account.isSyncing) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Loading(modifier = Modifier.size(64.dp))
                    }
                }
            }

            // Local app stats card
            item {
                Spacer(Modifier.height(20.dp))
                VzStatsPlaceholderCard(account = account)
            }
        }

        // Fullscreen pinch-zoom viewer for banner / avatar
        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )
    }
}

@Composable
private fun AccountProfileHeader(
    account: AccountState,
    onOpenChannel: () -> Unit,
    onRefresh: () -> Unit,
    onViewImage: (String) -> Unit,
) {
    val bannerShape = RoundedCornerShape(16.dp)
    val bannerUrl = account.bannerUrl?.takeIf { it.isNotBlank() }
    val avatarUrl = account.avatarUrl?.takeIf { it.isNotBlank() }
    val hasChannelId = !account.channelId.isNullOrBlank()

    val statusColor = when (account.connection) {
        ConnectionState.ONLINE -> Color(0xFF4ADE80)
        ConnectionState.EXPIRED -> Color(0xFFFBBF24)
        ConnectionState.OFFLINE -> Color(0xFF94A3B8)
    }
    val statusLabel = when (account.connection) {
        ConnectionState.ONLINE -> "Conectado"
        ConnectionState.EXPIRED -> "Sessão expirada"
        ConnectionState.OFFLINE -> "Offline"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        // Banner with real image when available, dark gradient fallback otherwise
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 5.2f)
                .clip(bannerShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1F2937),
                            Color(0xFF111827),
                            Color(0xFF09090B),
                        ),
                    ),
                )
                .border(BorderStroke(1.dp, CardBorder), bannerShape)
                .clickable(enabled = bannerUrl != null) {
                    bannerUrl?.let(onViewImage)
                },
        ) {
            if (bannerUrl != null) {
                AsyncImage(
                    model = bannerUrl,
                    contentDescription = "Banner do canal",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Subtle edge vignette so the banner blends smoothly into the dark theme
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.25f),
                                ),
                            ),
                        ),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Avatar + identity row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(CardSurface)
                    .border(BorderStroke(2.dp, Color.White.copy(alpha = 0.20f)), CircleShape)
                    .clickable(enabled = avatarUrl != null) {
                        avatarUrl?.let(onViewImage)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUrl != null) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = account.channelName ?: "Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.Person,
                        contentDescription = null,
                        tint = MutedText,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = hasChannelId, onClick = onOpenChannel),
            ) {
                Text(
                    text = account.channelName?.takeIf { it.isNotBlank() } ?: "Sua conta",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$statusLabel • ${account.lastSyncText()}",
                        color = MutedText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasChannelId) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = "Ver canal",
                    tint = SubtleText,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(onClick = onOpenChannel),
                )
            }
        }

        // Quick action pills
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (hasChannelId) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onOpenChannel)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.OpenInNew,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Ver canal",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(PillSurface)
                    .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(50))
                    .clickable(enabled = !account.isSyncing, onClick = onRefresh)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = AppIcons.Sync,
                    contentDescription = null,
                    tint = if (account.isSyncing) SubtleText else Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (account.isSyncing) "Atualizando..." else "Atualizar",
                    color = if (account.isSyncing) SubtleText else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AccountStatsRow(account: AccountState) {
    val stats = listOf(
        "Curtidos" to account.likedVideoIds.size.toString(),
        "Músicas" to account.likedMusicIds.size.toString(),
        "Playlists" to account.myPlaylists.size.toString(),
        "Inscrições" to account.subscribedChannelIds.size.toString(),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        stats.forEach { (label, value) ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSurface)
                    .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(14.dp))
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = value,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    color = MutedText,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SubscribedChannelItem(
    channel: SubscribedChannel,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(72.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(CardSurface)
                .border(BorderStroke(1.dp, CardBorder), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (!channel.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.avatarUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = AppIcons.Person,
                    contentDescription = null,
                    tint = MutedText,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = channel.name,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AccountPlaylistCard(
    playlist: PlaylistInfo,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(CardSurface)
                .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (!playlist.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = playlist.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${playlist.videoCount} vídeos",
            color = MutedText,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PublishedVideoRow(video: PublishedVideoInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(124.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(CardSurface)
                .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(10.dp)),
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${video.viewCount} visualizações • ${video.publishedAt}",
                color = MutedText,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VzStatsPlaceholderCard(account: AccountState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(CardSurface)
            .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(
            text = "Estatísticas do app",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Comentários feitos: ${account.myComments.size} • Vídeos publicados: ${account.myPublishedVideos.size}. Mais estatísticas locais serão adicionadas nas próximas atualizações.",
            color = MutedText,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun SignedOutCard(onOpenLogin: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(CardSurface)
            .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = AppIcons.Person,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Nenhuma conta conectada",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Conecte sua conta do YouTube ou YT Music para ver seu perfil, playlists, inscrições e vídeos.",
            color = MutedText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .clickable(onClick = onOpenLogin)
                .padding(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Text(
                text = "Entrar",
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
'''


def main() -> None:
    root = Path.cwd()
    target = root / TARGET_REL
    if not target.exists():
        print(f"ERROR: Target file not found: {target}", file=sys.stderr)
        sys.exit(1)

    target.write_text(NEW_ACCOUNT_SCREEN, encoding="utf-8")
    print(f"OK: Updated ONLY {TARGET_REL}")


if __name__ == "__main__":
    main()