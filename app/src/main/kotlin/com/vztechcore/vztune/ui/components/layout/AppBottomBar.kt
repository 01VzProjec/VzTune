/*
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
