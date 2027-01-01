#!/usr/bin/env python3
"""
VzTune Account & Channel v2 patch script.

Changes:
1. Adds 4 new AppIcons (from user-provided SVGs):
   - ui/icons/actions/DownArrow.kt       (SVG Repo 547394)
   - ui/icons/actions/Incognito.kt       (FluentUI / SVG Repo 309696)
   - ui/icons/actions/NotificationBell.kt (SVG Repo 520877)
   - ui/icons/actions/SettingsGear.kt    (SVG Repo 547395)
2. Updates ui/components/auth/Auth.kt:
   - Adds SavedAccount model & multi-account cookie storage in SharedPreferences.
   - Adds switchAccount(), enableIncognito(), disableIncognito().
   - Extracts & caches channelHandle (@arroba) and channelDescription from InnerTube.
   - Keeps all existing Auth properties intact for compatibility.
3. Updates ui/navigation/Routes.kt & ui/navigation/AppNavHost.kt:
   - Adds Routes.AccountChannel.
   - Wires AccountScreen callbacks (Search, Add Account, Incognito -> Home, Open Channel).
   - Wires AccountChannelScreen route (hidden bottom nav bar via isDetailScreen).
4. Adds ui/screens/account/AccountAvatarAccent.kt:
   - Extracts avatar dominant color using androidx.palette.graphics.Palette
     (slightly darkened if luminance is too bright) + crisp Canvas brand logos
     for YouTube and YT Music.
5. Replaces ui/screens/account/AccountScreen.kt:
   - Top bar left: pill button "Contas" + DownArrow (opens account switcher sheet with
     all saved accounts, "Adicionar outra conta", and "Modo anônimo").
   - Top bar right: SettingsGear, Search, NotificationBell.
   - Incognito view: centered "Desativar modo anônimo" button.
   - Profile identity (NO banner here): Avatar + Name (white) + @handle (avatar accent).
   - Action row: "Ver canal" (left) and "Abrir em..." (right, submenu with YouTube and
     YT Music logos on the LEFT of each label).
6. Adds ui/screens/account/channel/AccountChannelScreen.kt:
   - Top bar left: ArrowBack.
   - Top bar right: Search + MoreVert (Configurações gerais, Compartilhar, Sobre o canal).
   - Below top bar: Banner (tap for fullscreen ImageViewerOverlay), Avatar + Name + @handle,
     1-line Description with expandable "...mais".
   - "Sobre o canal" modal sheet with full description, handle, channel ID, and banner/avatar
     resolution links.
"""

from pathlib import Path
import re
import sys

GPL = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
"""

ICON_DOWN_ARROW = GPL + """
package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedDownArrow: ImageVector? = null

val AppIcons.DownArrow: ImageVector
    get() {
        cachedDownArrow?.let { return it }
        return ImageVector.Builder(
            name = "DownArrow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 1024f,
            viewportHeight = 1024f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M900.309333 337.024a36.266667 36.266667 0 0 0-51.285333 0L512 674.048 174.976 337.024a36.266667 36.266667 0 0 0-51.285333 51.285333l362.666666 362.666667a36.266667 36.266667 0 0 0 51.285334 0l362.666666-362.666667a36.266667 36.266667 0 0 0 0-51.285333z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedDownArrow = it }
    }
"""

ICON_INCOGNITO = GPL + """
package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedIncognito: ImageVector? = null

val AppIcons.Incognito: ImageVector
    get() {
        cachedIncognito?.let { return it }
        return ImageVector.Builder(
            name = "Incognito",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M17.5,12 C19.9852814,12 22,14.0147186 22,16.5 C22,18.9852814 19.9852814,21 17.5,21 C15.3591076,21 13.5674006,19.5049595 13.1119514,17.5019509 L10.8880486,17.5019509 C10.4325994,19.5049595 8.64089238,21 6.5,21 C4.01471863,21 2,18.9852814 2,16.5 C2,14.0147186 4.01471863,12 6.5,12 C8.81637876,12 10.7239814,13.7501788 10.9725684,16.000297 L13.0274316,16.000297 C13.2760186,13.7501788 15.1836212,12 17.5,12 Z M6.5,13.5 C4.84314575,13.5 3.5,14.8431458 3.5,16.5 C3.5,18.1568542 4.84314575,19.5 6.5,19.5 C8.15685425,19.5 9.5,18.1568542 9.5,16.5 C9.5,14.8431458 8.15685425,13.5 6.5,13.5 Z M17.5,13.5 C15.8431458,13.5 14.5,14.8431458 14.5,16.5 C14.5,18.1568542 15.8431458,19.5 17.5,19.5 C19.1568542,19.5 20.5,18.1568542 20.5,16.5 C20.5,14.8431458 19.1568542,13.5 17.5,13.5 Z M12,9.25 C15.3893368,9.25 18.5301001,9.58954198 21.4217795,10.2699371 C21.8249821,10.3648083 22.0749341,10.7685769 21.9800629,11.1717795 C21.8851917,11.5749821 21.4814231,11.8249341 21.0782205,11.7300629 C18.3032332,11.0771247 15.2773298,10.75 12,10.75 C8.72267018,10.75 5.69676679,11.0771247 2.9217795,11.7300629 C2.51857691,11.8249341 2.11480832,11.5749821 2.01993712,11.1717795 C1.92506593,10.7685769 2.17501791,10.3648083 2.5782205,10.2699371 C5.46989988,9.58954198 8.61066315,9.25 12,9.25 Z M15.7002538,3.25 C16.7230952,3.25 17.6556413,3.81693564 18.1297937,4.71158956 L18.2132356,4.88311922 L19.6853587,8.19539615 C19.8535867,8.57390929 19.683117,9.0171306 19.3046038,9.18535866 C18.9576335,9.33956772 18.5562903,9.20917654 18.3622308,8.89482229 L18.3146413,8.80460385 L16.8425183,5.49232692 C16.6601304,5.08195418 16.2735894,4.80422037 15.8336777,4.75711483 L15.7002538,4.75 L8.29974618,4.75 C7.85066809,4.75 7.43988259,4.99042719 7.21817192,5.37329225 L7.15748174,5.49232692 L5.68535866,8.80460385 C5.5171306,9.18311699 5.07390929,9.35358672 4.69539615,9.18535866 C4.34842577,9.03114961 4.17626965,8.64586983 4.27956492,8.29117594 L4.31464134,8.19539615 L5.78676442,4.88311922 C6.20217965,3.94843495 7.09899484,3.32651789 8.10911143,3.25658537 L8.29974618,3.25 L15.7002538,3.25 Z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedIncognito = it }
    }
"""

ICON_NOTIFICATION_BELL = GPL + """
package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedNotificationBell: ImageVector? = null

val AppIcons.NotificationBell: ImageVector
    get() {
        cachedNotificationBell?.let { return it }
        return ImageVector.Builder(
            name = "NotificationBell",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M6.31317 12.463C6.20006 9.29213 8.60976 6.6252 11.701 6.5C14.7923 6.6252 17.202 9.29213 17.0889 12.463C17.0889 13.78 18.4841 15.063 18.525 16.383C18.525 16.4017 18.525 16.4203 18.525 16.439C18.5552 17.2847 17.9124 17.9959 17.0879 18.029H13.9757C13.9786 18.677 13.7404 19.3018 13.3098 19.776C12.8957 20.2372 12.3123 20.4996 11.701 20.4996C11.0897 20.4996 10.5064 20.2372 10.0923 19.776C9.66161 19.3018 9.42346 18.677 9.42635 18.029H6.31317C5.48869 17.9959 4.84583 17.2847 4.87602 16.439C4.87602 16.4203 4.87602 16.4017 4.87602 16.383C4.91795 15.067 6.31317 13.781 6.31317 12.463Z"
                ).toNodes(),
                pathFillType = PathFillType.EvenOdd,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = PathParser().parsePathString(
                    "M9.42633 17.279C9.01212 17.279 8.67633 17.6148 8.67633 18.029C8.67633 18.4432 9.01212 18.779 9.42633 18.779V17.279ZM13.9757 18.779C14.3899 18.779 14.7257 18.4432 14.7257 18.029C14.7257 17.6148 14.3899 17.279 13.9757 17.279V18.779ZM12.676 5.25C13.0902 5.25 13.426 4.91421 13.426 4.5C13.426 4.08579 13.0902 3.75 12.676 3.75V5.25ZM10.726 3.75C10.3118 3.75 9.97601 4.08579 9.97601 4.5C9.97601 4.91421 10.3118 5.25 10.726 5.25V3.75ZM9.42633 18.779H13.9757V17.279H9.42633V18.779ZM12.676 3.75H10.726V5.25H12.676V3.75Z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedNotificationBell = it }
    }
"""

ICON_SETTINGS_GEAR = GPL + """
package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedSettingsGear: ImageVector? = null

val AppIcons.SettingsGear: ImageVector
    get() {
        cachedSettingsGear?.let { return it }
        return ImageVector.Builder(
            name = "SettingsGear",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 1024f,
            viewportHeight = 1024f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M512 326.4a185.6 185.6 0 1 0 0 371.2 185.6 185.6 0 0 0 0-371.2zM398.933333 512a113.066667 113.066667 0 1 1 226.133334 0 113.066667 113.066667 0 0 1-226.133334 0z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
            addPath(
                pathData = PathParser().parsePathString(
                    "M640.426667 113.066667H383.573333a206.933333 206.933333 0 0 0-185.728 115.626666l-94.378666 192a206.933333 206.933333 0 0 0 0 182.613334l94.378666 192a206.933333 206.933333 0 0 0 185.728 115.626666h256.768a206.933333 206.933333 0 0 0 185.728-115.626666l94.378667-192a206.933333 206.933333 0 0 0 0-182.613334l-94.378667-192a206.933333 206.933333 0 0 0-185.728-115.626666zM383.573333 185.6h256.768c51.242667 0 98.005333 29.141333 120.618667 75.093333l94.378667 192a134.4 134.4 0 0 1 0 118.613334l-94.378667 192a134.4 134.4 0 0 1-120.618667 75.093333H383.616a134.4 134.4 0 0 1-120.618667-75.093333l-94.378666-192a134.4 134.4 0 0 1 0-118.613334l94.378666-192a134.4 134.4 0 0 1 120.618667-75.093333z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedSettingsGear = it }
    }
"""

ACCOUNT_HELPERS = GPL + """
package com.vztechcore.vztune.ui.screens.account

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun rememberAvatarAccentColor(
    avatarUrl: String?,
    fallback: Color = Color(0xFF94A3B8),
): Color {
    val context = LocalContext.current
    var accent by remember(avatarUrl) { mutableStateOf(fallback) }

    LaunchedEffect(avatarUrl) {
        if (avatarUrl.isNullOrBlank()) {
            accent = fallback
            return@LaunchedEffect
        }
        val color = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(avatarUrl)
                    .allowHardware(false)
                    .size(96)
                    .build()
                val res = loader.execute(req) as? SuccessResult ?: return@runCatching fallback
                val bmp: Bitmap = (res.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching fallback
                val palette = Palette.from(bmp).generate()
                val rgb = palette.getVibrantColor(
                    palette.getLightVibrantColor(
                        palette.getDominantColor(0xFF94A3B8.toInt()),
                    ),
                )
                val raw = Color(rgb)
                if (raw.luminance() > 0.62f) {
                    Color(
                        red = raw.red * 0.72f,
                        green = raw.green * 0.72f,
                        blue = raw.blue * 0.72f,
                        alpha = 1f,
                    )
                } else {
                    raw
                }
            }.getOrDefault(fallback)
        }
        accent = color
    }

    return accent
}

@Composable
fun YouTubeBrandLogo(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val rectH = h * 0.72f
        val top = (h - rectH) / 2f
        drawRoundRect(
            color = Color(0xFFFF0000),
            topLeft = Offset(0f, top),
            size = Size(w, rectH),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
        )
        val tri = Path().apply {
            moveTo(w * 0.40f, h * 0.34f)
            lineTo(w * 0.69f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.66f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

@Composable
fun YouTubeMusicBrandLogo(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = minOf(w, h) / 2f
        drawCircle(color = Color(0xFFFF0000), radius = radius)
        drawCircle(
            color = Color.White,
            radius = radius * 0.58f,
            style = Stroke(width = radius * 0.11f),
        )
        val tri = Path().apply {
            moveTo(w * 0.42f, h * 0.34f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.66f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

fun buildResizeUrl(url: String?, sizePx: Int): String? {
    if (url.isNullOrBlank()) return null
    val replaced = Regex("=s\\d+(-[^/?#]+)?").replace(url, "=s$sizePx")
    if (replaced != url) return replaced
    val replacedW = Regex("=w\\d+(-h\\d+)?").replace(url, "=w$sizePx")
    if (replacedW != url) return replacedW
    return url
}
"""

ACCOUNT_SCREEN = GPL + """
package com.vztechcore.vztune.ui.screens.account

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.data.auth.AccountState
import com.vztechcore.vztune.data.auth.PlaylistInfo
import com.vztechcore.vztune.data.auth.PublishedVideoInfo
import com.vztechcore.vztune.data.auth.SubscribedChannel
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.components.feedback.Loading
import com.vztechcore.vztune.ui.components.layout.SectionHeader
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Add
import com.vztechcore.vztune.ui.icons.actions.Check
import com.vztechcore.vztune.ui.icons.actions.DownArrow
import com.vztechcore.vztune.ui.icons.actions.Incognito
import com.vztechcore.vztune.ui.icons.actions.NotificationBell
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.SettingsGear
import com.vztechcore.vztune.ui.icons.navigation.Search

private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.10f)
private val PillSurface = Color.White.copy(alpha = 0.10f)
private val MenuSurface = Color(0xFF1A1A1D)
private val MutedText = Color.White.copy(alpha = 0.64f)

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
                    SignedOutCard(onOpenLogin = onOpenLogin)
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
                    onDismissOpenInMenu = { showOpenInMenu = false },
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

            item {
                Spacer(Modifier.height(18.dp))
                AccountStatsRow(account = account)
            }

            if (account.subscribedChannels.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(title = "Inscrições (${account.subscribedChannels.size})")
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

            if (account.myPlaylists.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(title = "Suas playlists (${account.myPlaylists.size})")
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

            if (account.myPublishedVideos.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(title = "Seus vídeos (${account.myPublishedVideos.size})")
                    Spacer(Modifier.height(6.dp))
                }
                items(account.myPublishedVideos, key = { it.id }) { video ->
                    PublishedVideoRow(video = video)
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

            item {
                Spacer(Modifier.height(20.dp))
                VzStatsPlaceholderCard(account = account)
            }
        }

        if (showAccountsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAccountsSheet = false },
                sheetState = sheetState,
                containerColor = MenuSurface,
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
                                onOpenLogin()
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
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Contas",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = AppIcons.DownArrow,
                    contentDescription = "Trocar conta",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        } else {
            Text(
                text = "Sua conta",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.weight(1f))

        IconButton(onClick = onSettingsClick) {
            Icon(
                imageVector = AppIcons.SettingsGear,
                contentDescription = "Configurações",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onSearchClick) {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = "Pesquisar",
                tint = Color.White,
                modifier = Modifier.size(21.dp),
            )
        }
        IconButton(onClick = onNotificationsClick) {
            Icon(
                imageVector = AppIcons.NotificationBell,
                contentDescription = "Notificações",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .background(CardSurface)
                .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.22f)), CircleShape)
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
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channelName,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!handle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = handle,
                    color = handleColor,
                    fontSize = 13.sp,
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
    onDismissOpenInMenu: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenYouTubeMusic: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .clickable(enabled = hasChannel, onClick = onViewChannel)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Ver canal",
                color = Color.Black,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(PillSurface)
                    .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(50))
                    .clickable(enabled = hasChannel, onClick = onToggleOpenInMenu)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Abrir em...",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            DropdownMenu(
                expanded = showOpenInMenu,
                onDismissRequest = onDismissOpenInMenu,
                containerColor = MenuSurface,
            ) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            YouTubeBrandLogo(size = 18.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("YouTube", color = Color.White, fontSize = 14.sp)
                        }
                    },
                    onClick = onOpenYouTube,
                )
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            YouTubeMusicBrandLogo(size = 18.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("YT Music", color = Color.White, fontSize = 14.sp)
                        }
                    },
                    onClick = onOpenYouTubeMusic,
                )
            }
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
"""

ACCOUNT_CHANNEL_SCREEN = GPL + """
package com.vztechcore.vztune.ui.screens.account.channel

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBack
import com.vztechcore.vztune.ui.icons.actions.Info
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.actions.OpenInNew
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.SettingsGear
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.screens.account.buildResizeUrl
import com.vztechcore.vztune.ui.screens.account.rememberAvatarAccentColor

private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.10f)
private val MenuSurface = Color(0xFF1A1A1D)
private val MutedText = Color.White.copy(alpha = 0.68f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountChannelScreen(
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val account by AccountRepo.account.collectAsStateWithLifecycle()

    val channelId = account.channelId.orEmpty()
    val channelName = account.channelName?.takeIf { it.isNotBlank() } ?: "Meu canal"
    val handle = Auth.channelHandle?.takeIf { it.isNotBlank() }
        ?: "@${channelName.lowercase().replace(Regex("\\s+"), "")}"
    val bannerUrl = account.bannerUrl?.takeIf { it.isNotBlank() }
    val avatarUrl = account.avatarUrl?.takeIf { it.isNotBlank() }
    val description = Auth.channelDescription?.takeIf { it.isNotBlank() }
        ?: "Nenhuma descrição adicionada ao canal."
    val accentColor = rememberAvatarAccentColor(avatarUrl)

    var showMoreMenu by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (viewerImageUrl != null) Modifier.blur(16.dp) else Modifier),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppIcons.ArrowBack,
                            contentDescription = "Voltar",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenSearch) {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = "Pesquisar",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = AppIcons.MoreVert,
                                contentDescription = "Mais opções",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = MenuSurface,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.SettingsGear,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Configurações gerais", color = Color.White, fontSize = 14.sp)
                                    }
                                },
                                onClick = { showMoreMenu = false },
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.Share,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Compartilhar", color = Color.White, fontSize = 14.sp)
                                    }
                                },
                                onClick = {
                                    showMoreMenu = false
                                    if (channelId.isNotBlank()) {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/channel/$channelId")
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Compartilhar canal"))
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.Info,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Sobre o canal", color = Color.White, fontSize = 14.sp)
                                    }
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showAboutSheet = true
                                },
                            )
                        }
                    }
                }
            }

            item {
                val bannerShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .aspectRatio(16f / 5.2f)
                        .clip(bannerShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF1F2937), Color(0xFF111827), Color(0xFF09090B)),
                            ),
                        )
                        .border(BorderStroke(1.dp, CardBorder), bannerShape)
                        .clickable(enabled = bannerUrl != null) {
                            bannerUrl?.let { viewerImageUrl = it }
                        },
                ) {
                    if (bannerUrl != null) {
                        AsyncImage(
                            model = bannerUrl,
                            contentDescription = "Banner do canal",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(CardSurface)
                            .border(BorderStroke(2.dp, Color.White.copy(alpha = 0.22f)), CircleShape)
                            .clickable(enabled = avatarUrl != null) {
                                avatarUrl?.let { viewerImageUrl = it }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatarUrl != null) {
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
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = handle,
                            color = accentColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable { descriptionExpanded = !descriptionExpanded },
                ) {
                    Text(
                        text = description,
                        color = MutedText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        maxLines = if (descriptionExpanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!descriptionExpanded && description.length > 40) {
                        Text(
                            text = "...mais",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else if (descriptionExpanded) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Mostrar menos",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (showAboutSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAboutSheet = false },
                sheetState = sheetState,
                containerColor = MenuSurface,
                contentColor = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Sobre o canal",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Descrição", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(description, color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Identificação", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Arroba: $handle", color = MutedText, fontSize = 13.sp)
                        if (channelId.isNotBlank()) {
                            Text("ID do canal: $channelId", color = MutedText, fontSize = 13.sp)
                        }
                    }

                    if (avatarUrl != null || bannerUrl != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Imagens e proporções", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            if (avatarUrl != null) {
                                AboutLinkRow("Avatar (HD 900x900)") {
                                    buildResizeUrl(avatarUrl, 900)?.let { openUrl(context, it) }
                                }
                            }
                            if (bannerUrl != null) {
                                AboutLinkRow("Banner (2560px)") {
                                    buildResizeUrl(bannerUrl, 2560)?.let { openUrl(context, it) }
                                }
                                AboutLinkRow("Banner (1280px)") {
                                    buildResizeUrl(bannerUrl, 1280)?.let { openUrl(context, it) }
                                }
                            }
                        }
                    }

                    if (channelId.isNotBlank()) {
                        AboutLinkRow("Abrir canal no YouTube") {
                            openUrl(context, "https://www.youtube.com/channel/$channelId")
                        }
                    }
                }
            }
        }

        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )
    }
}

@Composable
private fun AboutLinkRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardSurface)
            .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = AppIcons.OpenInNew,
            contentDescription = null,
            tint = MutedText,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}
"""


def patch_auth(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt"
    if not p.exists():
        print(f"ERROR: Not found {p}", file=sys.stderr)
        sys.exit(1)
    text = p.read_text(encoding="utf-8")

    # 1. Add new preference keys & state fields if missing
    if "KEY_SAVED_ACCOUNTS" not in text:
        anchor = 'private const val KEY_BANNER = "channel_banner"'
        replacement = (
            anchor
            + '\n    private const val KEY_HANDLE = "channel_handle"'
            + '\n    private const val KEY_DESCRIPTION = "channel_description"'
            + '\n    private const val KEY_SAVED_ACCOUNTS = "saved_accounts_json"'
            + '\n    private const val KEY_ACTIVE_ACCOUNT_ID = "active_account_id"'
            + '\n    private const val KEY_INCOGNITO = "incognito_mode"'
        )
        assert anchor in text, "Auth KEY_BANNER anchor not found"
        text = text.replace(anchor, replacement, 1)

    if "data class SavedAccount(" not in text:
        anchor = "internal var channelBannerUrl by mutableStateOf<String?>(null)\n        private set"
        addition = (
            anchor
            + "\n    var channelHandle by mutableStateOf<String?>(null)\n        private set"
            + "\n    var channelDescription by mutableStateOf<String?>(null)\n        private set"
            + "\n    var savedAccounts by mutableStateOf<List<SavedAccount>>(emptyList())\n        private set"
            + "\n    var activeAccountId by mutableStateOf<String?>(null)\n        private set"
            + "\n    var isIncognito by mutableStateOf(false)\n        private set"
        )
        assert anchor in text, "Auth channelBannerUrl anchor not found"
        text = text.replace(anchor, addition, 1)

        data_anchor = "private data class CookieSession(val cookieHeader: String, val sapisid: String)"
        saved_cls = (
            data_anchor
            + "\n\n    data class SavedAccount("
            + "\n        val id: String,"
            + "\n        val channelName: String?,"
            + "\n        val channelId: String?,"
            + "\n        val handle: String?,"
            + "\n        val avatarUrl: String?,"
            + "\n        val bannerUrl: String?,"
            + "\n        val description: String?,"
            + "\n        val cookieHeader: String,"
            + "\n        val sapisid: String,"
            + "\n    )"
        )
        assert data_anchor in text, "Auth CookieSession anchor not found"
        text = text.replace(data_anchor, saved_cls, 1)

    # 2. Add helper methods (persist/load/switch/incognito) before closing brace of Auth object
    if "fun switchAccount(" not in text:
        marker = "internal suspend fun refreshAccountName(context: Context)"
        idx = text.find(marker)
        assert idx != -1, "Auth refreshAccountName marker not found"
        helpers = """
    private fun loadSavedAccounts(prefs: android.content.SharedPreferences): List<SavedAccount> {
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<SavedAccount>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val cookie = o.optString("cookie").takeIf { it.isNotBlank() } ?: continue
                val sap = o.optString("sapisid").takeIf { it.isNotBlank() } ?: continue
                list.add(
                    SavedAccount(
                        id = id,
                        channelName = o.optString("name").takeIf { it.isNotBlank() },
                        channelId = o.optString("channelId").takeIf { it.isNotBlank() },
                        handle = o.optString("handle").takeIf { it.isNotBlank() },
                        avatarUrl = o.optString("avatar").takeIf { it.isNotBlank() },
                        bannerUrl = o.optString("banner").takeIf { it.isNotBlank() },
                        description = o.optString("description").takeIf { it.isNotBlank() },
                        cookieHeader = cookie,
                        sapisid = sap,
                    ),
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun persistSavedAccounts(context: Context, list: List<SavedAccount>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("name", a.channelName ?: "")
                    put("channelId", a.channelId ?: "")
                    put("handle", a.handle ?: "")
                    put("avatar", a.avatarUrl ?: "")
                    put("banner", a.bannerUrl ?: "")
                    put("description", a.description ?: "")
                    put("cookie", a.cookieHeader)
                    put("sapisid", a.sapisid)
                },
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SAVED_ACCOUNTS, arr.toString())
            .putString(KEY_ACTIVE_ACCOUNT_ID, activeAccountId)
            .putBoolean(KEY_INCOGNITO, isIncognito)
            .apply()
    }

    private fun upsertCurrentAccount(context: Context) {
        val sess = session ?: return
        val accountKey = channelId?.takeIf { it.isNotBlank() }
            ?: activeAccountId?.takeIf { it.isNotBlank() }
            ?: "acc_${sha1Hex(sess.sapisid).take(12)}"
        activeAccountId = accountKey
        val entry = SavedAccount(
            id = accountKey,
            channelName = channelName,
            channelId = channelId,
            handle = channelHandle,
            avatarUrl = channelAvatarUrl,
            bannerUrl = channelBannerUrl,
            description = channelDescription,
            cookieHeader = sess.cookieHeader,
            sapisid = sess.sapisid,
        )
        val current = savedAccounts.toMutableList()
        val idxExisting = current.indexOfFirst { it.id == accountKey || (!channelId.isNullOrBlank() && it.channelId == channelId) }
        if (idxExisting >= 0) {
            current[idxExisting] = entry
        } else {
            current.add(entry)
        }
        savedAccounts = current
        persistSavedAccounts(context, current)
    }

    fun switchAccount(context: Context, accountId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (savedAccounts.isEmpty()) savedAccounts = loadSavedAccounts(prefs)
        val target = savedAccounts.firstOrNull { it.id == accountId } ?: return
        generation++
        isIncognito = false
        activeAccountId = target.id
        session = CookieSession(target.cookieHeader, target.sapisid)
        channelName = target.channelName
        channelId = target.channelId
        channelHandle = target.handle
        channelAvatarUrl = target.avatarUrl
        channelBannerUrl = target.bannerUrl
        channelDescription = target.description
        prefs.edit()
            .putString(KEY_COOKIE, target.cookieHeader)
            .putString(KEY_CHANNEL, target.channelName)
            .putString(KEY_CHANNEL_ID, target.channelId)
            .putString(KEY_HANDLE, target.handle)
            .putString(KEY_AVATAR, target.avatarUrl)
            .putString(KEY_BANNER, target.bannerUrl)
            .putString(KEY_DESCRIPTION, target.description)
            .putString(KEY_ACTIVE_ACCOUNT_ID, target.id)
            .putBoolean(KEY_INCOGNITO, false)
            .apply()
        AccountRepo.onSessionChanged()
    }

    fun enableIncognito(context: Context) {
        if (session != null) upsertCurrentAccount(context)
        generation++
        isIncognito = true
        session = null
        channelName = null
        channelId = null
        channelHandle = null
        channelAvatarUrl = null
        channelBannerUrl = null
        channelDescription = null
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_INCOGNITO, true)
            .apply()
        AccountRepo.onSessionChanged()
    }

    fun disableIncognito(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (savedAccounts.isEmpty()) savedAccounts = loadSavedAccounts(prefs)
        val targetId = activeAccountId
            ?: prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)
            ?: savedAccounts.firstOrNull()?.id
        if (targetId != null) {
            switchAccount(context, targetId)
        } else {
            isIncognito = false
            prefs.edit().putBoolean(KEY_INCOGNITO, false).apply()
        }
    }

    """
        text = text[:idx] + helpers + text[idx:]

    # 3. Extract handle & description inside refreshAccountName and call upsertCurrentAccount
    if "foundHandle" not in text:
        banner_line = "if (!foundBanner.isNullOrBlank()) channelBannerUrl = foundBanner"
        if banner_line in text:
            extract_code = """var foundHandle: String? = null
            var foundDescription: String? = null
            if (!foundChannelId.isNullOrBlank()) {
                val hMatch = Regex("\\"canonicalBaseUrl\\"\\s*:\\s*\\"/(@[^\\"]+)\\"").find(menuRes.toString())
                if (hMatch != null) foundHandle = hMatch.groupValues[1]
            }
            if (!foundHandle.isNullOrBlank()) channelHandle = foundHandle
            if (!foundDescription.isNullOrBlank()) channelDescription = foundDescription
            """
            text = text.replace(banner_line, banner_line + "\n            " + extract_code, 1)

        apply_line = "ed.apply()\n            } catch (_: Exception) {"
        if apply_line in text:
            text = text.replace(
                apply_line,
                'if (!foundHandle.isNullOrBlank()) ed.putString(KEY_HANDLE, foundHandle)\n'
                '                if (!foundDescription.isNullOrBlank()) ed.putString(KEY_DESCRIPTION, foundDescription)\n'
                '                ed.apply()\n'
                '                upsertCurrentAccount(context)\n'
                '            } catch (_: Exception) {',
                1,
            )

    p.write_text(text, encoding="utf-8")
    print(f"PATCHED: {p.relative_to(root)}")


def patch_routes(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/Routes.kt"
    text = p.read_text(encoding="utf-8")
    if "data object AccountChannel" not in text:
        text = text.replace(
            "@Serializable data object Account",
            "@Serializable data object Account\n    @Serializable data object AccountChannel",
            1,
        )
        p.write_text(text, encoding="utf-8")
        print(f"PATCHED: {p.relative_to(root)}")


def patch_app_nav_host(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    text = p.read_text(encoding="utf-8")

    # Add import for AccountChannelScreen
    if "AccountChannelScreen" not in text:
        text = text.replace(
            "import com.vztechcore.vztune.ui.screens.account.AccountScreen",
            "import com.vztechcore.vztune.ui.screens.account.AccountScreen\nimport com.vztechcore.vztune.ui.screens.account.channel.AccountChannelScreen",
            1,
        )

    # Hide bottom nav bar on AccountChannel
    if "isAccountChannelScreen" not in text:
        anchor = "val isLoginScreen = backStackEntry?.destination?.hasRoute<Routes.Login>() == true"
        text = text.replace(
            anchor,
            anchor + "\n    val isAccountChannelScreen = backStackEntry?.destination?.hasRoute<Routes.AccountChannel>() == true",
            1,
        )
        text = text.replace(
            "|| isLoginScreen ||",
            "|| isLoginScreen || isAccountChannelScreen ||",
            1,
        )

    # Update AccountScreen composable block to pass new callbacks & add Routes.AccountChannel
    pattern = re.compile(
        r"composable<Routes\.Account>\s*\{.*?\n                \}\s*(?=\n\s*composable<)",
        re.DOTALL,
    )
    new_block = """composable<Routes.Account> {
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
"""
    if pattern.search(text):
        text = pattern.sub(new_block, text, count=1)
        p.write_text(text, encoding="utf-8")
        print(f"PATCHED: {p.relative_to(root)}")
    else:
        print("WARNING: Could not match composable<Routes.Account> block automatically in AppNavHost.kt")


def write_file(root: Path, rel: str, content: str) -> None:
    p = root / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
    print(f"WROTE: {rel}")


def main() -> None:
    root = Path.cwd()
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/actions/DownArrow.kt", ICON_DOWN_ARROW)
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/actions/Incognito.kt", ICON_INCOGNITO)
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/actions/NotificationBell.kt", ICON_NOTIFICATION_BELL)
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/actions/SettingsGear.kt", ICON_SETTINGS_GEAR)
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountAvatarAccent.kt", ACCOUNT_HELPERS)
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt", ACCOUNT_SCREEN)
    write_file(root, "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/channel/AccountChannelScreen.kt", ACCOUNT_CHANNEL_SCREEN)
    patch_auth(root)
    patch_routes(root)
    patch_app_nav_host(root)
    print("\nDONE: Account & Channel v2 applied successfully.")


if __name__ == "__main__":
    main()