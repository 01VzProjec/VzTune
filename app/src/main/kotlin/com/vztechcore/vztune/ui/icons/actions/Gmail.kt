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

private val GmailVector by lazy {
    ImageVector.Builder("Gmail", 24.dp, 24.dp, 24f, 24f).apply {
        fun part(path: String, color: Long) = addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color(color)))
        part("M3 20Q1 20 1 18V8L5.5 11.5V20Z", 0xFF4285F4)
        part("M18.5 20V11.5L23 8V18Q23 20 21 20Z", 0xFF34A853)
        part("M5.5 5.1L12 10L18.5 5.1V11.5L12 16.4L5.5 11.5Z", 0xFFEA4335)
        part("M1 8V6.8C1 4.4 3.6 3.65 5.5 5.1V11.5Z", 0xFFC5221F)
        part("M18.5 5.1C20.4 3.65 23 4.4 23 6.8V8L18.5 11.5Z", 0xFFFBBC04)
    }.build()
}
val AppIcons.Gmail: ImageVector get() = GmailVector
