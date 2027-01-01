#!/usr/bin/env python3
"""
VzTune Account v3 patch script:
1. Updates ui/components/auth/LoginWebView.kt:
   - Adds `clearCookiesBeforeLoad: Boolean = false` parameter to LoginWebViewContent
     so adding another account wipes the WebView cookies/cache/storage before loading
     Google Sign-In (leaving Auth.savedAccounts cookies completely safe).
2. Updates ui/screens/account/AccountScreen.kt:
   - "Adicionar outra conta" opens LoginWebViewContent(clearCookiesBeforeLoad = true)
     directly in a fullscreen Dialog (skips the explainer screen!).
   - Removes the 4 stat cards (Curtidos, Músicas, Playlists, Inscrições) and the
     "Estatísticas do app" card.
   - Adds "Vídeos favoritados" section + user playlists below using 16:9 horizontal
     cards (thumbnail on the left, title/count on the right).
   - Replaces the "Abrir em..." DropdownMenu with a smooth AnimatedVisibility submenu
     in the app's standard navy-blue SheetContainerColor (0xFF121829) with YouTube and
     YT Music logos on the left.
   - Changes the "Contas" ModalBottomSheet containerColor to navy-blue (0xFF121829)
     matching TrackOptionsSheet / ProfileOptionsSheet / CreatePlaylistSheet.
   - Makes top bar icons larger (SettingsGear 26dp, Search 25dp, NotificationBell 26dp).
   - Paints a smooth top-left radial gradient using the avatar's extracted accent color
     covering nearly half the screen height and fading cleanly into pure black.
"""

from pathlib import Path
import sys

GPL = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
"""

ACCOUNT_SCREEN_V3 = GPL + r'''
package com.vztechcore.vztune.ui.screens.account

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.data.auth.PlaylistInfo
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.auth.LoginWebViewContent
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.components.feedback.Loading
import com.vztechcore.vztune.ui.components.layout.SectionHeader
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Add
import com.vztechcore.vztune.ui.icons.actions.Check
import com.vztechcore.vztune.ui.icons.actions.DownArrow
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.Incognito
import com.vztechcore.vztune.ui.icons.actions.NotificationBell
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.SettingsGear
import com.vztechcore.vztune.ui.icons.navigation.Search

private val NavySheetBackground = Color(0xFF121829)
private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.10f)
private val PillSurface = Color.White.copy(alpha = 0.12f)
private val MutedText = Color.White.copy(alpha = 0.66f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    onOpenMyChannel: () -> Unit,
    onOpenChannel: (channelId: String, name: String, avatarUrl: String?) -> Unit,
    onOpenPlaylist: (PlaylistInfo) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSearch: () -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val savedAccounts = Auth.savedAccounts
    val isIncognito = Auth.isIncognito

    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var showAccountsSheet by remember { mutableStateOf(false) }
    var showOpenInMenu by remember { mutableStateOf(false) }
    var showAddAccountWebView by remember { mutableStateOf(false) }

    val handleText = Auth.channelHandle?.takeIf { it.isNotBlank() }
        ?: account.channelName?.takeIf { it.isNotBlank() }?.let {
            "@" + it.lowercase().replace(Regex("\\s+"), "")
        }

    val accentColor = rememberAvatarAccentColor(account.avatarUrl)

    LaunchedEffect(isIncognito) {
        if (!isIncognito) {
            AccountRepo.onEnterPage()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Top-left radial glow using the avatar's accent color covering nearly half the screen
        if (!isIncognito && account.isLoggedIn) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.48f)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.42f),
                                accentColor.copy(alpha = 0.18f),
                                Color.Transparent,
                            ),
                            center = Offset(0f, 0f),
                            radius = 950f,
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.48f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black,
                            ),
                        ),
                    ),
            )
        }

        if (isIncognito) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(CardSurface)
                        .border(BorderStroke(1.dp, CardBorder), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Incognito,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Modo anônimo ativo",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Suas contas continuam salvas. Desative para voltar à sua conta.",
                    color = MutedText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable { Auth.disableIncognito(context) }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Incognito,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Desativar modo anônimo",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (viewerImageUrl != null) Modifier.blur(16.dp) else Modifier),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            item {
                AccountTopBar(
                    showAccountsPill = account.isLoggedIn || savedAccounts.isNotEmpty(),
                    onAccountsClick = { showAccountsSheet = true },
                    onSettingsClick = { },
                    onSearchClick = onOpenSearch,
                    onNotificationsClick = { },
                )
            }

            if (!account.isLoggedIn) {
                item {
                    SignedOutCard(onOpenLogin = { showAddAccountWebView = true })
                }
                return@LazyColumn
            }

            item {
                AccountIdentitySection(
                    channelName = account.channelName?.takeIf { it.isNotBlank() } ?: "Sua conta",
                    handle = handleText,
                    handleColor = accentColor,
                    avatarUrl = account.avatarUrl,
                    onAvatarClick = {
                        account.avatarUrl?.takeIf { it.isNotBlank() }?.let { viewerImageUrl = it }
                    },
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                AccountActionsRow(
                    hasChannel = !account.channelId.isNullOrBlank(),
                    showOpenInMenu = showOpenInMenu,
                    onViewChannel = onOpenMyChannel,
                    onToggleOpenInMenu = { showOpenInMenu = !showOpenInMenu },
                    onOpenYouTube = {
                        showOpenInMenu = false
                        val cid = account.channelId ?: return@AccountActionsRow
                        openExternalUrl(context, "https://www.youtube.com/channel/$cid")
                    },
                    onOpenYouTubeMusic = {
                        showOpenInMenu = false
                        val cid = account.channelId ?: return@AccountActionsRow
                        openExternalUrl(context, "https://music.youtube.com/channel/$cid")
                    },
                )
            }

            // Favorited videos card
            item {
                Spacer(Modifier.height(22.dp))
                SectionHeader(title = "Vídeos favoritados")
                Spacer(Modifier.height(4.dp))
                FavoritedVideosRow(
                    count = account.likedVideoIds.size,
                    onClick = {
                        onOpenPlaylist(
                            PlaylistInfo(
                                id = "LL",
                                title = "Vídeos favoritados",
                                videoCount = account.likedVideoIds.size,
                                thumbnailUrl = null,
                            ),
                        )
                    },
                )
            }

            // User-created playlists in horizontal 16:9 card layout
            if (account.myPlaylists.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(18.dp))
                    SectionHeader(title = "Suas playlists")
                    Spacer(Modifier.height(4.dp))
                }
                items(account.myPlaylists, key = { it.id }) { playlist ->
                    HorizontalPlaylistCard(
                        playlist = playlist,
                        onClick = { onOpenPlaylist(playlist) },
                    )
                }
            }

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
        }

        // Accounts sheet using the app's standard navy-blue SheetContainerColor (0xFF121829)
        if (showAccountsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAccountsSheet = false },
                sheetState = sheetState,
                containerColor = NavySheetBackground,
                contentColor = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 28.dp),
                ) {
                    Text(
                        text = "Contas",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.height(6.dp))

                    savedAccounts.forEach { saved ->
                        val isActive = saved.id == Auth.activeAccountId && Auth.isLoggedIn
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isActive) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable {
                                    showAccountsSheet = false
                                    Auth.switchAccount(context, saved.id)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(CardSurface)
                                    .border(BorderStroke(1.dp, CardBorder), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!saved.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = saved.avatarUrl,
                                        contentDescription = saved.channelName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = AppIcons.Person,
                                        contentDescription = null,
                                        tint = MutedText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = saved.channelName?.takeIf { it.isNotBlank() } ?: "Conta Google",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!saved.handle.isNullOrBlank()) {
                                    Text(
                                        text = saved.handle,
                                        color = MutedText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isActive) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "Ativa",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showAccountsSheet = false
                                showAddAccountWebView = true
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(CardSurface)
                                .border(BorderStroke(1.dp, CardBorder), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Adicionar outra conta",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showAccountsSheet = false
                                Auth.enableIncognito(context)
                                onGoHome()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(CardSurface)
                                .border(BorderStroke(1.dp, CardBorder), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Incognito,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Modo anônimo",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        // Direct clean WebView for adding another account (no explainer screen!)
        if (showAddAccountWebView) {
            Dialog(
                onDismissRequest = { showAddAccountWebView = false },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnClickOutside = false,
                    dismissOnBackPress = true,
                ),
            ) {
                LoginWebViewContent(
                    clearCookiesBeforeLoad = true,
                    onLoginSuccess = {
                        showAddAccountWebView = false
                        AccountRepo.onSessionChanged()
                    },
                    onDismiss = { showAddAccountWebView = false },
                )
            }
        }

        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )
    }
}

@Composable
private fun AccountTopBar(
    showAccountsPill: Boolean,
    onAccountsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAccountsPill) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PillSurface)
                    .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(50))
                    .clickable(onClick = onAccountsClick)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Contas",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(7.dp))
                Icon(
                    imageVector = AppIcons.DownArrow,
                    contentDescription = "Trocar conta",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Text(
                text = "Sua conta",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.weight(1f))

        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.size(46.dp),
        ) {
            Icon(
                imageVector = AppIcons.SettingsGear,
                contentDescription = "Configurações",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
        IconButton(
            onClick = onSearchClick,
            modifier = Modifier.size(46.dp),
        ) {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = "Pesquisar",
                tint = Color.White,
                modifier = Modifier.size(25.dp),
            )
        }
        IconButton(
            onClick = onNotificationsClick,
            modifier = Modifier.size(46.dp),
        ) {
            Icon(
                imageVector = AppIcons.NotificationBell,
                contentDescription = "Notificações",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun AccountIdentitySection(
    channelName: String,
    handle: String?,
    handleColor: Color,
    avatarUrl: String?,
    onAvatarClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(CardSurface)
                .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.24f)), CircleShape)
                .clickable(enabled = !avatarUrl.isNullOrBlank(), onClick = onAvatarClick),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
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

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channelName,
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!handle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = handle,
                    color = handleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AccountActionsRow(
    hasChannel: Boolean,
    showOpenInMenu: Boolean,
    onViewChannel: () -> Unit,
    onToggleOpenInMenu: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenYouTubeMusic: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable(enabled = hasChannel, onClick = onViewChannel)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Ver canal",
                    color = Color.Black,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (showOpenInMenu) NavySheetBackground else PillSurface)
                    .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(50))
                    .clickable(enabled = hasChannel, onClick = onToggleOpenInMenu)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Abrir em...",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // Animated navy-blue submenu matching the app's sheet style
        AnimatedVisibility(
            visible = showOpenInMenu,
            enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(190, easing = FastOutSlowInEasing)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(NavySheetBackground)
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(16.dp))
                    .padding(vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenYouTube)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YouTubeBrandLogo(size = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "YouTube",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.06f)),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenYouTubeMusic)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YouTubeMusicBrandLogo(size = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "YT Music",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritedVideosRow(
    count: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF1E3A8A), Color(0xFF312E81), Color(0xFF121829)),
                    ),
                )
                .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AppIcons.FavoriteFilled,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Vídeos favoritados",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (count == 1) "1 vídeo" else "$count vídeos",
                color = MutedText,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun HorizontalPlaylistCard(
    playlist: PlaylistInfo,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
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
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (playlist.videoCount == 1) "1 vídeo" else "${playlist.videoCount} vídeos",
                color = MutedText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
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
            text = "Conecte sua conta do YouTube ou YT Music para ver seu perfil e suas playlists.",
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


def patch_login_webview(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/LoginWebView.kt"
    if not p.exists():
        print(f"ERROR: Not found {p}", file=sys.stderr)
        sys.exit(1)
    text = p.read_text(encoding="utf-8")

    # Add WebStorage import if missing
    if "import android.webkit.WebStorage" not in text:
        text = text.replace(
            "import android.webkit.WebView",
            "import android.webkit.WebStorage\nimport android.webkit.WebView",
            1,
        )

    # Add clearCookiesBeforeLoad parameter to LoginWebViewContent
    if "clearCookiesBeforeLoad" not in text:
        old_sig = "fun LoginWebViewContent(\n    onLoginSuccess: () -> Unit,\n    onDismiss: () -> Unit,"
        new_sig = (
            "fun LoginWebViewContent(\n"
            "    onLoginSuccess: () -> Unit,\n"
            "    onDismiss: () -> Unit,\n"
            "    clearCookiesBeforeLoad: Boolean = false,"
        )
        assert old_sig in text, "LoginWebViewContent signature not found"
        text = text.replace(old_sig, new_sig, 1)

        # Clear cookies/cache/storage before loading GOOGLE_SIGNIN_URL when adding a new account
        old_load = "cm.flush()\n                    loadUrl(GOOGLE_SIGNIN_URL)"
        new_load = """if (clearCookiesBeforeLoad) {
                        clearCache(true)
                        clearHistory()
                        clearFormData()
                        runCatching { WebStorage.getInstance().deleteAllData() }
                        cm.removeAllCookies {
                            cm.flush()
                            post { loadUrl(GOOGLE_SIGNIN_URL) }
                        }
                    } else {
                        cm.flush()
                        loadUrl(GOOGLE_SIGNIN_URL)
                    }"""
        assert old_load in text, "loadUrl anchor in LoginWebView.kt not found"
        text = text.replace(old_load, new_load, 1)

    p.write_text(text, encoding="utf-8")
    print(f"PATCHED: {p.relative_to(root)}")


def main() -> None:
    root = Path.cwd()
    patch_login_webview(root)

    acc = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt"
    acc.write_text(ACCOUNT_SCREEN_V3, encoding="utf-8")
    print(f"WROTE: {acc.relative_to(root)}")
    print("\nDONE: Account v3 applied successfully.")


if __name__ == "__main__":
    main()