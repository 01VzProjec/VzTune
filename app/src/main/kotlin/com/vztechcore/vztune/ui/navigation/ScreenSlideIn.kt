/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

@Composable
fun ScreenSlideIn(
    fromLeft: Boolean = false,
    content: @Composable () -> Unit,
) {

    val offset = remember { Animatable(if (fromLeft) -1f else 1f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { offset.animateTo(0f, tween(300, easing = FastOutSlowInEasing)) }
        launch { alpha.animateTo(1f, tween(200)) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = offset.value * size.width
                this.alpha = alpha.value
            },
    ) {
        content()
    }
}
