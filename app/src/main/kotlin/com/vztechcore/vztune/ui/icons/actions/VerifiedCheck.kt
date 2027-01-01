/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

private val verifiedCheck by lazy {
    ImageVector.Builder("VerifiedCheck", 24.dp, 24.dp, 64f, 64f).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M32,2 A30,30 0 1,0 32,62 A30,30 0 1,0 32,2 Z"
            ).toNodes(),
            fill = SolidColor(Color(0xFFFFFFFF))
        )
        addPath(
            pathData = PathParser().parsePathString(
                "M18 32.5 L27.5 42 L47 22"
            ).toNodes(),
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color(0xFF111827)),
            strokeLineWidth = 6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }.build()
}

val AppIcons.VerifiedCheck: ImageVector get() = verifiedCheck
