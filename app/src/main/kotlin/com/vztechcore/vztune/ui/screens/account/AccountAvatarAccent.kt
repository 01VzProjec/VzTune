/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.account

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun rememberAvatarAccentColor(
    avatarUrl: String?,
    fallback: Color = Color(0xFF94A3B8),
): Color {
    val context = LocalContext.current
    var accent by remember(avatarUrl) { mutableStateOf(fallback) }

    LaunchedEffect(avatarUrl) {
        if (avatarUrl.isNullOrBlank()) {
            accent = fallback
            return@LaunchedEffect
        }
        val color = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(avatarUrl)
                    .allowHardware(false)
                    .size(96)
                    .build()
                val res = loader.execute(req) as? SuccessResult ?: return@runCatching fallback
                val bmp: Bitmap = (res.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching fallback
                val palette = Palette.from(bmp).generate()
                val rgb = palette.getVibrantColor(
                    palette.getLightVibrantColor(
                        palette.getDominantColor(0xFF94A3B8.toInt()),
                    ),
                )
                val raw = Color(rgb)
                if (raw.luminance() > 0.62f) {
                    Color(
                        red = raw.red * 0.72f,
                        green = raw.green * 0.72f,
                        blue = raw.blue * 0.72f,
                        alpha = 1f,
                    )
                } else {
                    raw
                }
            }.getOrDefault(fallback)
        }
        accent = color
    }

    return accent
}

@Composable
fun YouTubeBrandLogo(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val rectH = h * 0.72f
        val top = (h - rectH) / 2f
        drawRoundRect(
            color = Color(0xFFFF0000),
            topLeft = Offset(0f, top),
            size = Size(w, rectH),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
        )
        val tri = Path().apply {
            moveTo(w * 0.40f, h * 0.34f)
            lineTo(w * 0.69f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.66f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

@Composable
fun YouTubeMusicBrandLogo(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = minOf(w, h) / 2f
        drawCircle(color = Color(0xFFFF0000), radius = radius)
        drawCircle(
            color = Color.White,
            radius = radius * 0.58f,
            style = Stroke(width = radius * 0.11f),
        )
        val tri = Path().apply {
            moveTo(w * 0.42f, h * 0.34f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.66f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

fun buildResizeUrl(url: String?, sizePx: Int): String? {
    if (url.isNullOrBlank()) return null
    val replaced = Regex("=s\\d+(-[^/?#]+)?").replace(url, "=s$sizePx")
    if (replaced != url) return replaced
    val replacedW = Regex("=w\\d+(-h\\d+)?").replace(url, "=w$sizePx")
    if (replacedW != url) return replacedW
    return url
}
