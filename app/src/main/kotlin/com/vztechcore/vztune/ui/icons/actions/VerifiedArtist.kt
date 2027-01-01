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

private val verifiedArtist by lazy {
    ImageVector.Builder("VerifiedArtist", 24.dp, 24.dp, 64f, 64f).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M32,2 A30,30 0 1,0 32,62 A30,30 0 1,0 32,2 Z"
            ).toNodes(),
            fill = SolidColor(Color(0xFFFFFFFF))
        )
        addPath(
            pathData = PathParser().parsePathString(
                "M38 14 V39.5 " +
                "C38 45 33.5 49 27.5 49 " +
                "C22.5 49 19 46.2 19 42.5 " +
                "C19 38.5 23 35.5 28 35.5 " +
                "C30 35.5 32 36 34 37 " +
                "V20 L45 17 V24 L38 26 Z"
            ).toNodes(),
            fill = SolidColor(Color(0xFF111827))
        )
    }.build()
}

val AppIcons.VerifiedArtist: ImageVector get() = verifiedArtist
