/*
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
