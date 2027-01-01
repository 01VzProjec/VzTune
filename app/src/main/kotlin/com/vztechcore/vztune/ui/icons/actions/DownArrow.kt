/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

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
