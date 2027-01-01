#!/usr/bin/env python3
"""
VzTune — Part 6:
1. Remove text labels from bottom navigation bar (icons only).
2. Convert Microsoft Fluent Library SVG (outline + filled, 28x28) into Kotlin ImageVectors
   (LibraryMusicOutline.kt & LibraryMusicFilled.kt).
3. Convert new Search magnifying-glass SVG (1024x1024) into Search.kt (updates all screens).
4. Dynamic bottom bar when logged in (YouTube / YT Music via AccountRepo):
   - Logged out: single glass pill [Home, Feed, Library, Search]
   - Logged in:  glass pill [Home, Feed, Library, User Avatar] + detached circular [Search] button
5. Add Routes.Account, AppTab.ACCOUNT, NavExtensions mapping, and YouTube-style AccountScreen
   showing banner header, avatar, connection status, stats, subscribed channels, playlists,
   and published videos from AccountRepo.

Run from the VzTune repository root:
    python3 edit_part6_bottombar_and_account.py
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path.cwd()

LIBRARY_OUTLINE_KT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

// Source: Microsoft Fluent UI System Icons (ic_fluent_library_28_regular, MIT)
private var cachedLibraryMusicOutline: ImageVector? = null

val AppIcons.LibraryMusicOutline: ImageVector
    get() {
        cachedLibraryMusicOutline?.let { return it }
        return ImageVector.Builder(
            name = "LibraryMusicOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 28f,
            viewportHeight = 28f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M3.9997,3 L5.9897,3 C7.04351818,3 7.9078157,3.81639669 7.98421089,4.85080841 L7.9897,5 L7.9897,23 C7.9897,24.0538182 7.17330331,24.9181157 6.13889159,24.9945109 L5.9897,25 L3.9997,25 C2.94588182,25 2.0815843,24.1836033 2.00518911,23.1491916 L1.9997,23 L1.9997,5 C1.9997,3.94618182 2.81609669,3.0818843 3.85050841,3.00548911 L3.9997,3 L5.9897,3 L3.9997,3 Z M10.9947,3 L12.9897,3 C14.0435182,3 14.9078157,3.81639669 14.9842109,4.85080841 L14.9897,5 L14.9897,23 C14.9897,24.0538182 14.1733033,24.9181157 13.1388916,24.9945109 L12.9897,25 L10.9947,25 C9.93992727,25 9.07649752,24.1836033 9.00018319,23.1491916 L8.9947,23 L8.9947,5 C8.9947,3.94618182 9.81018554,3.0818843 10.8453842,3.00548911 L10.9947,3 L12.9897,3 L10.9947,3 Z M20.1303,5.0264 C20.9735941,5.0264 21.7460232,5.56408858 22.0232306,6.38601897 L22.0693,6.5434 L25.9293,22.0264 C26.1851182,23.0487182 25.6026719,24.0847037 24.6168316,24.4098625 L24.4733,24.4514 L22.5103,24.9404 C22.3483,24.9804 22.1853,25.0004 22.0253,25.0004 C21.1810647,25.0004 20.4094661,24.4618256 20.1323596,23.6406247 L20.0863,23.4834 L16.2253,8.0004 C15.9704364,6.97617273 16.552926,5.94101157 17.5387684,5.61680139 L17.6823,5.5754 L19.6453,5.0864 C19.8073,5.0464 19.9703,5.0264 20.1303,5.0264 Z M5.9897,4.5 L3.9997,4.5 C3.75525556,4.5 3.55031728,4.67777778 3.50779328,4.91042524 L3.4997,5 L3.4997,23 C3.4997,23.2444444 3.67747778,23.4493827 3.91012524,23.4919067 L3.9997,23.5 L5.9897,23.5 C6.23503333,23.5 6.43928025,23.3222222 6.48163964,23.0895748 L6.4897,23 L6.4897,5 C6.4897,4.75555556 6.31271235,4.55061728 6.07953813,4.50809328 L5.9897,4.5 Z M12.9897,4.5 L10.9947,4.5 C10.7493667,4.5 10.5451198,4.67777778 10.5027604,4.91042524 L10.4947,5 L10.4947,23 C10.4947,23.2444444 10.6716877,23.4493827 10.9048619,23.4919067 L10.9947,23.5 L12.9897,23.5 C13.2350333,23.5 13.4392802,23.3222222 13.4816396,23.0895748 L13.4897,23 L13.4897,5 C13.4897,4.75555556 13.3127123,4.55061728 13.0795381,4.50809328 L12.9897,4.5 Z M20.1303,6.5264 L20.0688,6.53015 L20.0688,6.53015 L20.0073,6.5414 L18.0453,7.0304 C17.8070778,7.08995556 17.6518185,7.31148642 17.6673137,7.54750288 L17.6813,7.6364 L21.5413,23.1204 C21.6063,23.3804 21.8383,23.5004 22.0253,23.5004 L22.086675,23.496525 L22.086675,23.496525 L22.1473,23.4844 L24.1103,22.9954 C24.3485222,22.9358444 24.5037815,22.7151037 24.4882863,22.4785605 L24.4743,22.3894 L20.6133,6.9054 C20.5483,6.6444 20.3173,6.5264 20.1303,6.5264 Z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedLibraryMusicOutline = it }
    }
'''

LIBRARY_FILLED_KT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

// Source: Microsoft Fluent UI System Icons (ic_fluent_library_28_filled, MIT)
private var cachedLibraryMusicFilled: ImageVector? = null

val AppIcons.LibraryMusicFilled: ImageVector
    get() {
        cachedLibraryMusicFilled?.let { return it }
        return ImageVector.Builder(
            name = "LibraryMusicFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 28f,
            viewportHeight = 28f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M5.9897,3 C7.0937,3 7.9897,3.896 7.9897,5 L7.9897,23 C7.9897,24.104 7.0937,25 5.9897,25 L4.0007,25 C2.8957,25 2.0007,24.104 2.0007,23 L2.0007,5 C2.0007,3.896 2.8957,3 4.0007,3 L5.9897,3 Z M12.9897,3 C14.0937,3 14.9897,3.896 14.9897,5 L14.9897,23 C14.9897,24.104 14.0937,25 12.9897,25 L10.9947,25 C9.8897,25 8.9947,24.104 8.9947,23 L8.9947,5 C8.9947,3.896 9.8897,3 10.9947,3 L12.9897,3 Z M22.0701,6.5432 L25.9301,22.0262 C26.1971,23.0972 25.5441,24.1832 24.4731,24.4512 L22.5101,24.9402 C21.4391,25.2072 20.3531,24.5552 20.0861,23.4832 L16.2261,8.0002 C15.9581,6.9282 16.6111,5.8432 17.6821,5.5752 L19.6451,5.0862 C20.7161,4.8182 21.8021,5.4712 22.0701,6.5432 Z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedLibraryMusicFilled = it }
    }
'''

SEARCH_KT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

// Source: SVG Repo 547380 (search)
private var cachedSearch: ImageVector? = null

val AppIcons.Search: ImageVector
    get() {
        cachedSearch?.let { return it }
        return ImageVector.Builder(
            name = "Search",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 1024f,
            viewportHeight = 1024f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M480 113.066667a366.933333 366.933333 0 1 0 232.533333 650.794666L849.066667 900.266667A36.266667 36.266667 0 0 0 900.266667 849.066667l-136.490667-136.448A366.933333 366.933333 0 0 0 480 113.066667z m-294.4 366.933333a294.4 294.4 0 1 1 588.8 0 294.4 294.4 0 0 1-588.8 0z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build().also { cachedSearch = it }
    }
'''

APP_TAB_KT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.navigation.FeedFilled
import com.vztechcore.vztune.ui.icons.navigation.FeedOutline
import com.vztechcore.vztune.ui.icons.navigation.HomeFilled
import com.vztechcore.vztune.ui.icons.navigation.HomeOutline
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicFilled
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicOutline
import com.vztechcore.vztune.ui.icons.navigation.Search

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("Home", AppIcons.HomeFilled, AppIcons.HomeOutline),
    FEED("Feed", AppIcons.FeedFilled, AppIcons.FeedOutline),
    LIBRARY("Library", AppIcons.LibraryMusicFilled, AppIcons.LibraryMusicOutline),
    ACCOUNT("Account", AppIcons.Person, AppIcons.Person),
    SEARCH("Search", AppIcons.Search, AppIcons.Search),
}
'''

APP_BOTTOM_BAR_KT = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.layout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.navigation.AppTab

private val BarFill = Color.Black.copy(alpha = 0.75f) // Same as MiniPlayerBar
private val BarBorder = Color.White.copy(alpha = 0.15f) // Same as MiniPlayerBar
private val SelectedFill = Color.White.copy(alpha = 0.15f)

@Composable
fun AppBottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    docked: Boolean = false,
    isLoggedIn: Boolean = false,
    avatarUrl: String? = null,
) {
    val barSpring = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val floatSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val horizontalPad by animateDpAsState(if (docked) 0.dp else 20.dp, barSpring, label = "barPadH")
    val topPad by animateDpAsState(if (docked) 0.dp else 4.dp, barSpring, label = "barPadTop")
    val bottomPad by animateDpAsState(if (docked) 0.dp else 16.dp, barSpring, label = "barPadBottom")
    val barHeight by animateDpAsState(if (docked) 56.dp else 60.dp, barSpring, label = "barHeight")
    val cornerRadius by animateDpAsState(if (docked) 0.dp else 30.dp, barSpring, label = "barCorner")
    val bgColor by animateColorAsState(
        targetValue = if (docked) Color.Black.copy(alpha = 0.96f) else BarFill,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "barBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (docked) Color.White.copy(alpha = 0.0f) else BarBorder,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "barBorder",
    )
    val iconDropY by animateFloatAsState(if (docked) 2f else 0f, floatSpring, label = "iconDropY")
    val barShape = RoundedCornerShape(cornerRadius)
    val pillShape = RoundedCornerShape(50)

    val tabs = remember(isLoggedIn) {
        if (isLoggedIn) {
            listOf(AppTab.HOME, AppTab.FEED, AppTab.LIBRARY, AppTab.ACCOUNT)
        } else {
            listOf(AppTab.HOME, AppTab.FEED, AppTab.LIBRARY, AppTab.SEARCH)
        }
    }
    val currentOnSelect by rememberUpdatedState(onSelect)

    var hoveredTab by remember { mutableStateOf<AppTab?>(null) }
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad)
            .padding(top = topPad, bottom = bottomPad)
            .height(barHeight),
    ) {
        if (docked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.12f)),
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = if (docked) 8.dp else 0.dp),
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(barShape)
                        .background(if (docked) Color.Transparent else bgColor)
                        .border(
                            BorderStroke(if (docked) 0.dp else 1.dp, borderColor),
                            barShape,
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(tabs) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                isPressed = true

                                val tabWidth = size.width.toFloat() / tabs.size
                                fun tabAt(x: Float) =
                                    tabs[(x / tabWidth).toInt().coerceIn(0, tabs.size - 1)]

                                var finalTab = tabAt(down.position.x)
                                hoveredTab = finalTab
                                down.consume()

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.changedToUpIgnoreConsumed()) break
                                    finalTab = tabAt(change.position.x)
                                    hoveredTab = finalTab
                                    change.consume()
                                }

                                isPressed = false
                                hoveredTab = null
                                currentOnSelect(finalTab)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val isHighlighted = if (hoveredTab != null) hoveredTab == tab else tab == selected
                        val isBeingPressed = hoveredTab == tab && isPressed

                        val iconScale by animateFloatAsState(
                            targetValue = if (isBeingPressed) 1.2f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            label = "iconScale-${tab.name}",
                        )

                        val contentColor =
                            if (isHighlighted) Color.White else Color.White.copy(alpha = 0.55f)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isHighlighted && !docked) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(pillShape)
                                        .background(SelectedFill),
                                )
                            }

                            val iconModifier = Modifier
                                .graphicsLayer {
                                    translationY = iconDropY * density
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }

                            if (tab == AppTab.ACCOUNT && !avatarUrl.isNullOrBlank()) {
                                val ringColor = if (isHighlighted) Color.White else Color.White.copy(alpha = 0.3f)
                                Box(
                                    modifier = iconModifier
                                        .size(if (docked) 26.dp else 28.dp)
                                        .clip(CircleShape)
                                        .border(
                                            BorderStroke(if (isHighlighted) 2.dp else 1.dp, ringColor),
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        model = avatarUrl,
                                        contentDescription = tab.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape),
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (isHighlighted) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = iconModifier.size(if (docked) 23.dp else 25.dp),
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isLoggedIn,
                enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
                exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
            ) {
                val searchSelected = selected == AppTab.SEARCH
                val searchTint = if (searchSelected) Color.White else Color.White.copy(alpha = 0.72f)
                val searchBg = when {
                    docked && searchSelected -> SelectedFill
                    docked -> Color.White.copy(alpha = 0.08f)
                    searchSelected -> Color.White.copy(alpha = 0.22f)
                    else -> bgColor
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(if (docked) 6.dp else 10.dp))
                    Box(
                        modifier = Modifier
                            .padding(end = if (docked) 12.dp else 0.dp)
                            .size(if (docked) 42.dp else barHeight)
                            .clip(CircleShape)
                            .background(searchBg)
                            .border(
                                BorderStroke(if (docked) 0.dp else 1.dp, borderColor),
                                CircleShape,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { currentOnSelect(AppTab.SEARCH) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = AppTab.SEARCH.label,
                            tint = searchTint,
                            modifier = Modifier.size(if (docked) 20.dp else 23.dp),
                        )
                    }
                }
            }
        }
    }
}
'''

ACCOUNT_SCREEN_KT = '''/*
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.vztechcore.vztune.ui.components.feedback.Loading
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ChevronRight
import com.vztechcore.vztune.ui.icons.actions.OpenInNew
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.Sync
import kotlinx.coroutines.launch

private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.10f)
private val MutedText = Color.White.copy(alpha = 0.62f)
private val SubtleText = Color.White.copy(alpha = 0.42f)

@Composable
fun AccountScreen(
    onOpenChannel: (channelId: String, name: String, avatarUrl: String?) -> Unit,
    onOpenPlaylist: (PlaylistInfo) -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        AccountRepo.onEnterPage()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding(),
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
                    fontSize = 20.sp,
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

        // YouTube-style banner + avatar header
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
            )
        }

        // Quick account & VzTube stats grid
        item {
            Spacer(Modifier.height(16.dp))
            AccountStatsRow(account = account)
        }

        // Subscribed channels carousel
        if (account.subscribedChannels.isNotEmpty()) {
            item {
                Spacer(Modifier.height(24.dp))
                SectionHeader(
                    title = "Inscrições",
                    subtitle = "${account.subscribedChannels.size}",
                )
                Spacer(Modifier.height(10.dp))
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
                Spacer(Modifier.height(24.dp))
                SectionHeader(
                    title = "Suas playlists",
                    subtitle = "${account.myPlaylists.size}",
                )
                Spacer(Modifier.height(10.dp))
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
                Spacer(Modifier.height(24.dp))
                SectionHeader(
                    title = "Seus vídeos",
                    subtitle = "${account.myPublishedVideos.size}",
                )
                Spacer(Modifier.height(10.dp))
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

        // Future VzTube stats placeholder card
        item {
            Spacer(Modifier.height(24.dp))
            VzStatsPlaceholderCard(account = account)
        }
    }
}

@Composable
private fun AccountProfileHeader(
    account: AccountState,
    onOpenChannel: () -> Unit,
) {
    val bannerShape = RoundedCornerShape(14.dp)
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
        // Banner placeholder styled after ArtistScreen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1707f / 283f)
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
                .border(BorderStroke(1.dp, CardBorder), bannerShape),
        )

        Spacer(Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !account.channelId.isNullOrBlank(), onClick = onOpenChannel),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(CardSurface)
                    .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.22f)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (!account.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = account.avatarUrl,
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
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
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

            if (!account.channelId.isNullOrBlank()) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = "Ver canal",
                    tint = SubtleText,
                    modifier = Modifier.size(20.dp),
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSurface)
                    .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(12.dp))
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = value,
                    color = Color.White,
                    fontSize = 16.sp,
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
private fun SectionHeader(title: String, subtitle: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = SubtleText,
                fontSize = 12.sp,
            )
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
            .width(68.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(CardSurface),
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
            .width(148.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(CardSurface),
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
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(CardSurface),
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
            .clip(RoundedCornerShape(14.dp))
            .background(CardSurface)
            .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Text(
            text = "Estatísticas do app",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Comentários feitos: ${account.myComments.size} • Vídeos publicados: ${account.myPublishedVideos.size}. Mais estatísticas locais serão adicionadas nas próximas atualizações.",
            color = MutedText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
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


def write_file(rel: str, content: str, label: str) -> None:
    p = ROOT / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    if p.exists() and p.read_text(encoding="utf-8") == content:
        print(f"SKIP (já atualizado): {label}")
        return
    p.write_text(content, encoding="utf-8")
    print(f"OK: {label}")


def patch_once(rel: str, old: str, new: str, marker: str, label: str) -> None:
    p = ROOT / rel
    if not p.exists():
        raise FileNotFoundError(f"Arquivo não encontrado: {rel}")
    txt = p.read_text(encoding="utf-8")
    if marker in txt:
        print(f"SKIP (já aplicado): {label}")
        return
    cnt = txt.count(old)
    if cnt != 1:
        raise RuntimeError(f"ERRO em {rel} ({label}): esperado 1 match para âncora, encontrado {cnt}.")
    p.write_text(txt.replace(old, new, 1), encoding="utf-8")
    print(f"OK: {label}")


def main() -> int:
    if not (ROOT / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppTab.kt").exists():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    # 1. Icons (Library outline/filled 28x28 + Search 1024x1024)
    write_file(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/navigation/LibraryMusicOutline.kt",
        LIBRARY_OUTLINE_KT,
        "LibraryMusicOutline.kt (Fluent Library regular 28x28)",
    )
    write_file(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/navigation/LibraryMusicFilled.kt",
        LIBRARY_FILLED_KT,
        "LibraryMusicFilled.kt (Fluent Library filled 28x28)",
    )
    write_file(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/navigation/Search.kt",
        SEARCH_KT,
        "Search.kt (nova lupa 1024x1024)",
    )

    # 2. Routes.kt
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/Routes.kt",
        "    @Serializable data object Library\n",
        "    @Serializable data object Library\n    @Serializable data object Account\n",
        "@Serializable data object Account",
        "Routes.Account",
    )

    # 3. AppTab.kt
    write_file(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppTab.kt",
        APP_TAB_KT,
        "AppTab.kt (+ACCOUNT)",
    )

    # 4. NavExtensions.kt
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/NavExtensions.kt",
        "        AppTab.LIBRARY -> Routes.Library\n",
        "        AppTab.LIBRARY -> Routes.Library\n        AppTab.ACCOUNT -> Routes.Account\n",
        "AppTab.ACCOUNT -> Routes.Account",
        "NavExtensions.navigateToTab (ACCOUNT)",
    )

    # 5. AppBottomBar.kt (no labels + dynamic logged-in layout with circular Search + user avatar)
    write_file(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/layout/AppBottomBar.kt",
        APP_BOTTOM_BAR_KT,
        "AppBottomBar.kt (sem labels + Search circular + avatar)",
    )

    # 6. PlaybackChrome.kt (observe AccountRepo.account)
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt",
        "import androidx.compose.runtime.Composable\n",
        "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.getValue\nimport androidx.lifecycle.compose.collectAsStateWithLifecycle\nimport com.vztechcore.vztune.data.auth.AccountRepo\n",
        "AccountRepo",
        "PlaybackChrome imports",
    )
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt",
        "    if (isShortsScreen || isInPiP) return\n",
        "    if (isShortsScreen || isInPiP) return\n    val accountState by AccountRepo.account.collectAsStateWithLifecycle()\n",
        "val accountState by AccountRepo.account",
        "PlaybackChrome accountState",
    )
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt",
        "        if (isFeedScreen) {\n            AppBottomBar(\n                selected = currentTab,\n                onSelect = { navController.navigateToTab(it) },\n                docked = true,\n            )\n",
        "        if (isFeedScreen) {\n            AppBottomBar(\n                selected = currentTab,\n                onSelect = { navController.navigateToTab(it) },\n                docked = true,\n                isLoggedIn = accountState.isLoggedIn,\n                avatarUrl = accountState.avatarUrl,\n            )\n",
        "docked = true,\n                isLoggedIn = accountState.isLoggedIn",
        "PlaybackChrome Feed AppBottomBar",
    )
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt",
        "                            AppBottomBar(\n                                selected = currentTab,\n                                onSelect = { navController.navigateToTab(it) },\n                            )\n",
        "                            AppBottomBar(\n                                selected = currentTab,\n                                onSelect = { navController.navigateToTab(it) },\n                                isLoggedIn = accountState.isLoggedIn,\n                                avatarUrl = accountState.avatarUrl,\n                            )\n",
        "\n                                isLoggedIn = accountState.isLoggedIn,",
        "PlaybackChrome MiniPlayer AppBottomBar",
    )
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt",
        "                !isDetailScreen -> {\n                    AppBottomBar(\n                        selected = currentTab,\n                        onSelect = { navController.navigateToTab(it) },\n                    )\n",
        "                !isDetailScreen -> {\n                    AppBottomBar(\n                        selected = currentTab,\n                        onSelect = { navController.navigateToTab(it) },\n                        isLoggedIn = accountState.isLoggedIn,\n                        avatarUrl = accountState.avatarUrl,\n                    )\n",
        "\n                        isLoggedIn = accountState.isLoggedIn,",
        "PlaybackChrome default AppBottomBar",
    )

    # 7. AccountScreen.kt
    write_file(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt",
        ACCOUNT_SCREEN_KT,
        "AccountScreen.kt (nova tela de conta estilo YouTube)",
    )

    # 8. AppNavHost.kt (import + tab detection + route registration)
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt",
        "import com.vztechcore.vztune.ui.screens.artist.ArtistViewModel\n",
        "import com.vztechcore.vztune.ui.screens.account.AccountScreen\nimport com.vztechcore.vztune.ui.screens.artist.ArtistViewModel\n",
        "import com.vztechcore.vztune.ui.screens.account.AccountScreen",
        "AppNavHost import AccountScreen",
    )
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt",
        "        backStackEntry?.destination?.hasRoute<Routes.Library>() == true -> AppTab.LIBRARY\n        else -> AppTab.HOME\n",
        "        backStackEntry?.destination?.hasRoute<Routes.Library>() == true -> AppTab.LIBRARY\n        backStackEntry?.destination?.hasRoute<Routes.Account>() == true -> AppTab.ACCOUNT\n        else -> AppTab.HOME\n",
        "\n        backStackEntry?.destination?.hasRoute<Routes.Account>() == true -> AppTab.ACCOUNT",
        "AppNavHost currentTab (ACCOUNT)",
    )
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt",
        "            backStackEntry?.destination?.hasRoute<Routes.Library>() == true -> AppTab.LIBRARY\n            backStackEntry?.destination?.hasRoute<Routes.Home>() == true -> AppTab.HOME\n",
        "            backStackEntry?.destination?.hasRoute<Routes.Library>() == true -> AppTab.LIBRARY\n            backStackEntry?.destination?.hasRoute<Routes.Account>() == true -> AppTab.ACCOUNT\n            backStackEntry?.destination?.hasRoute<Routes.Home>() == true -> AppTab.HOME\n",
        "\n            backStackEntry?.destination?.hasRoute<Routes.Account>() == true -> AppTab.ACCOUNT",
        "AppNavHost LaunchedEffect lastTab (ACCOUNT)",
    )
    account_composable = """                composable<Routes.Account> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.ACCOUNT)) {
                        AccountScreen(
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
                            onOpenLogin = { navController.navigate(Routes.Login) },
                        )
                    }
                }

                composable<Routes.Search> {"""
    patch_once(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt",
        "                composable<Routes.Search> {",
        account_composable,
        "composable<Routes.Account>",
        "AppNavHost composable<Routes.Account>",
    )

    print("\nConcluído! Todas as alterações foram aplicadas.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())