/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vztechcore.vztune.ui.components.search

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import com.vztechcore.vztune.R
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.ui.icons.AppIcons

// Microphone by Yandex, MLP; see README for source and license.
internal val SearchMicrophone by lazy {
    ImageVector.Builder("SearchMicrophone", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = PathParser().parsePathString("M12 2a3 3 0 0 0-3 3v7a3 3 0 1 0 6 0V5a3 3 0 0 0-3-3zM5 12a1 1 0 1 1 2 0 5 5 0 0 0 10 0 1 1 0 1 1 2 0 7.001 7.001 0 0 1-6 6.93V21a1 1 0 1 1-2 0v-2.07A7.001 7.001 0 0 1 5 12z").toNodes(), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black))
    }.build()
}
internal val SearchWaveform by lazy {
    AppIcons.icon("SearchWaveform", "M5 8.75A1.25 1.25 0 0 1 6.25 10v4a1.25 1.25 0 0 1-2.5 0v-4A1.25 1.25 0 0 1 5 8.75Zm4.5-3A1.25 1.25 0 0 1 10.75 7v10a1.25 1.25 0 0 1-2.5 0V7A1.25 1.25 0 0 1 9.5 5.75Zm5-3A1.25 1.25 0 0 1 15.75 4v16a1.25 1.25 0 0 1-2.5 0V4A1.25 1.25 0 0 1 14.5 2.75Zm4.5 6A1.25 1.25 0 0 1 20.25 10v4a1.25 1.25 0 0 1-2.5 0v-4A1.25 1.25 0 0 1 19 8.75Z")
}

@Composable internal fun SearchSourceMark(source: Source) {
    val video = source == Source.YOUTUBE
    Image(painterResource(if (video) R.drawable.vz_library_youtube else R.drawable.vz_library_youtube_music),
        if (video) "YouTube" else "YT Music", Modifier.size(20.dp))
}

// YouTube by wangwenwang3 (MIT); original coordinate space preserved.
internal val SearchSubscribe by lazy {
    val path = "M960 509.2c0-2.2 0-4.7-0.1-7.6-0.1-8.1-0.3-17.2-0.5-26.9-0.8-27.9-2.2-55.7-4.4-81.9-3-36.1-7.4-66.2-13.4-88.8a139.52 139.52 0 0 0-98.3-98.5c-28.3-7.6-83.7-12.3-161.7-15.2-37.1-1.4-76.8-2.3-116.5-2.8-13.9-0.2-26.8-0.3-38.4-0.4h-29.4c-11.6 0.1-24.5 0.2-38.4 0.4-39.7 0.5-79.4 1.4-116.5 2.8-78 3-133.5 7.7-161.7 15.2A139.35 139.35 0 0 0 82.4 304C76.3 326.6 72 356.7 69 392.8c-2.2 26.2-3.6 54-4.4 81.9-0.3 9.7-0.4 18.8-0.5 26.9 0 2.9-0.1 5.4-0.1 7.6v5.6c0 2.2 0 4.7 0.1 7.6 0.1 8.1 0.3 17.2 0.5 26.9 0.8 27.9 2.2 55.7 4.4 81.9 3 36.1 7.4 66.2 13.4 88.8 12.8 47.9 50.4 85.7 98.3 98.5 28.2 7.6 83.7 12.3 161.7 15.2 37.1 1.4 76.8 2.3 116.5 2.8 13.9 0.2 26.8 0.3 38.4 0.4h29.4c11.6-0.1 24.5-0.2 38.4-0.4 39.7-0.5 79.4-1.4 116.5-2.8 78-3 133.5-7.7 161.7-15.2 47.9-12.8 85.5-50.5 98.3-98.5 6.1-22.6 10.4-52.7 13.4-88.8 2.2-26.2 3.6-54 4.4-81.9 0.3-9.7 0.4-18.8 0.5-26.9 0-2.9 0.1-5.4 0.1-7.6v-5.6z m-72 5.2c0 2.1 0 4.4-0.1 6.9-0.1 7.7-0.3 16.2-0.5 25.4-0.7 26.4-2.1 52.8-4.2 77.5-2.7 32.2-6.5 58.6-11.2 76.3-6.2 23.1-24.4 41.2-47.3 47.4-21.1 5.7-73.9 10.2-145.9 12.8-36.4 1.4-75.6 2.3-114.6 2.8-13.6 0.2-26.4 0.3-37.8 0.3h-28.8l-37.8-0.3c-39-0.5-78.1-1.4-114.6-2.8-72-2.7-124.9-7.2-145.9-12.8-23-6.2-41.2-24.3-47.3-47.4-4.7-17.7-8.5-44.1-11.2-76.3-2.1-24.7-3.4-51.1-4.2-77.5-0.3-9.2-0.4-17.8-0.5-25.4 0-2.5-0.1-4.8-0.1-6.9v-4.8c0-2.1 0-4.4 0.1-6.9 0.1-7.7 0.3-16.2 0.5-25.4 0.7-26.4 2.1-52.8 4.2-77.5 2.7-32.2 6.5-58.6 11.2-76.3 6.2-23.1 24.4-41.2 47.3-47.4 21.1-5.7 73.9-10.2 145.9-12.8 36.4-1.4 75.6-2.3 114.6-2.8 13.6-0.2 26.4-0.3 37.8-0.3h28.8l37.8 0.3c39 0.5 78.1 1.4 114.6 2.8 72 2.7 124.9 7.2 145.9 12.8 23 6.2 41.2 24.3 47.3 47.4 4.7 17.7 8.5 44.1 11.2 76.3 2.1 24.7 3.4 51.1 4.2 77.5 0.3 9.2 0.4 17.8 0.5 25.4 0 2.5 0.1 4.8 0.1 6.9v4.8zM423 646l232-135-232-133z"
    ImageVector.Builder("SearchSubscribe", 24.dp, 24.dp, 1024f, 1024f).apply {
        addPath(pathData = PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black))
    }.build()
}

// User delete by Ananthanath A X Kalaiism, public domain.
internal val SearchUnsubscribe by lazy {
    ImageVector.Builder("SearchUnsubscribe", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = PathParser().parsePathString("M4 20V19C4 16.2386 6.23858 14 9 14H12.75M16 15L18.5 17.5M18.5 17.5L21 20M18.5 17.5L21 15M18.5 17.5L16 20M15 7C15 9.20914 13.2091 11 11 11C8.79086 11 7 9.20914 7 7C7 4.79086 8.79086 3 11 3C13.2091 3 15 4.79086 15 7Z").toNodes(),
            stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round, strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round)
    }.build()
}
