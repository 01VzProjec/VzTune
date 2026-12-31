/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private var cachedFeedFilled: ImageVector? = null

val AppIcons.FeedFilled: ImageVector
    get() {
        cachedFeedFilled?.let { return it }
        return ImageVector.Builder(
            name = "FeedFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 48f,
            viewportHeight = 48f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M17.5 7 H22.5 Q24 7 24 8.5 V9.5 Q24 11 25.5 11 H30.5 Q37 11 37 17.5 V38.5 Q37 45 30.5 45 H25.5 Q24 45 24 43.5 V42.5 Q24 41 22.5 41 H17.5 Q11 41 11 34.5 V13.5 Q11 7 17.5 7 Z M22 21.5 L29 26 L22 30.5 Z"
                ).toNodes(),
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd,
            )
        }.build().also { cachedFeedFilled = it }
    }
