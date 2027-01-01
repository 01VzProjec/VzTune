/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Icon: Edit 2 by Vlad Cristea (SVG Repo, CC Attribution)
 * Source: https://www.svgrepo.com/svg/522525/edit-2/
 */

package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

val AppIcons.Edit2: ImageVector
    get() {
        val existing = cachedEdit2
        if (existing != null) return existing
        val built = ImageVector.Builder(
            name = "Edit2",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20.1497f, 7.93997f)
                lineTo(8.27971f, 19.81f)
                curveTo(7.21971f, 20.88f, 4.04971f, 21.3699f, 3.27971f, 20.6599f)
                curveTo(2.50971f, 19.9499f, 3.06969f, 16.78f, 4.12969f, 15.71f)
                lineTo(15.9997f, 3.84f)
                curveTo(16.5478f, 3.31801f, 17.2783f, 3.03097f, 18.0351f, 3.04019f)
                curveTo(18.7919f, 3.04942f, 19.5151f, 3.35418f, 20.0503f, 3.88938f)
                curveTo(20.5855f, 4.42457f, 20.8903f, 5.14781f, 20.8995f, 5.90463f)
                curveTo(20.9088f, 6.66146f, 20.6217f, 7.39189f, 20.0997f, 7.93997f)
                horizontalLineTo(20.1497f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(21f, 21f)
                horizontalLineTo(12f)
            }
        }.build()
        cachedEdit2 = built
        return built
    }

private var cachedEdit2: ImageVector? = null
