/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.random.Random
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistCoverStorage @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val lock = Mutex()

    suspend fun save(playlistId: String, source: Uri): String? = writeSafely {
        val target = File(directory(), "${clean(playlistId)}_${UUID.randomUUID()}.jpg")
        val input = context.contentResolver.openInputStream(source) ?: return@writeSafely null
        input.use { stream ->
            writeImage(target) { output -> stream.copyTo(output) > 0L }
        }
        Uri.fromFile(target).toString()
    }

    /** Persist one square image so all consumers see the same automatic cover. */
    suspend fun saveDefault(playlistId: String, logoRes: Int): String? = writeSafely {
        val dir = directory()
        val owner = "_${clean(playlistId)}_${playlistId.hashCode().toUInt().toString(16)}.jpg"
        val generated = dir.listFiles()?.filter { it.isFile && it.length() > 0L && it.name.startsWith("vzauto_") }.orEmpty()
        generated.firstOrNull { it.name.endsWith(owner) }?.let { return@writeSafely Uri.fromFile(it).toString() }
        val used = generated.mapNotNull { it.name.removePrefix("vzauto_").substringBefore('_').toIntOrNull() }.toHashSet()
        val available = (0 until COMBINATIONS).filterNot { it in used }
        val slot = available.randomOrNull() ?: generateSequence(COMBINATIONS) { it + 1 }.first { it !in used }
        val target = File(dir, "vzauto_${slot}$owner")
        val side = 1024
        val edge = side.toFloat()
        val style = slot % STYLES
        val pair = (slot / STYLES) % (HUES * (HUES - 1))
        val first = pair / (HUES - 1)
        val second = (pair % (HUES - 1)).let { if (it >= first) it + 1 else it }
        val tier = slot / COMBINATIONS
        val shadeShift = if (tier == 0) 0f else Random(slot).nextFloat() * .12f
        val dark = Color.HSVToColor(floatArrayOf(first * 15f, .78f, .29f + shadeShift))
        val glow = Color.HSVToColor(floatArrayOf(second * 15f, .72f, .93f))
        val logo = context.getDrawable(logoRes)?.mutate() ?: return@writeSafely null
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            drawDesign(canvas, paint, edge, style, dark, glow, slot)
            paint.shader = null
            paint.color = Color.WHITE
            val badge = 136
            val inset = 54
            val cx = edge - inset - badge / 2f
            val cy = inset + badge / 2f
            val radius = badge / 2f
            canvas.drawCircle(cx, cy, radius, paint)
            val iw = logo.intrinsicWidth.coerceAtLeast(1)
            val ih = logo.intrinsicHeight.coerceAtLeast(1)
            val scale = (badge * .82f) / maxOf(iw, ih)
            val width = (iw * scale).toInt().coerceAtLeast(1)
            val height = (ih * scale).toInt().coerceAtLeast(1)
            val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            val left = (cx - width / 2f).toInt()
            val top = (cy - height / 2f).toInt()
            logo.setBounds(left, top, left + width, top + height)
            logo.draw(canvas)
            canvas.restore()
            writeImage(target) { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        } finally {
            bitmap.recycle()
        }
        Uri.fromFile(target).toString()
    }

    private suspend fun writeSafely(block: () -> String?): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }

    private fun directory() = File(context.filesDir, "playlist_covers").apply { mkdirs() }
    private fun clean(id: String) = id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(72)

    private fun writeImage(target: File, write: (FileOutputStream) -> Boolean) {
        val file = AtomicFile(target)
        val output = file.startWrite()
        try {
            check(write(output)) { "Capa vazia" }
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
    }

    private fun drawDesign(canvas: Canvas, paint: Paint, e: Float, style: Int, dark: Int, glow: Int, slot: Int) {
        val rng = Random(slot)
        val jitter = rng.nextFloat() * .22f
        paint.shader = if (style == 1 || style == 3) RadialGradient(e * (.22f + jitter), e * .72f, e * .94f,
            glow, dark, Shader.TileMode.CLAMP)
        else LinearGradient(0f, e * jitter, e, e, dark, glow, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, e, e, paint)
        paint.shader = null
        when (style) {
            1 -> {
                paint.shader = RadialGradient(e * (.13f + jitter), e * .34f, e * .61f,
                    intArrayOf(dark, dark, glow, Color.TRANSPARENT), floatArrayOf(0f, .72f, .84f, 1f), Shader.TileMode.CLAMP)
                canvas.drawCircle(e * (.13f + jitter), e * .34f, e * .61f, paint)
            }
            2 -> repeat(9) { i ->
                paint.color = if (i % 2 == 0) dark else glow
                paint.alpha = 92 + i * 10
                canvas.drawCircle(e * rng.nextFloat(), e * (.18f + rng.nextFloat() * .86f), e * (.10f + rng.nextFloat() * .25f), paint)
            }
            4 -> repeat(5) { i ->
                paint.color = if (i % 2 == 0) dark else glow
                paint.alpha = 125
                val y = e * (.25f + i * .16f)
                val wave = Path().apply {
                    moveTo(0f, y)
                    cubicTo(e * (.28f + jitter), y - e * .38f, e * .66f, y + e * .35f, e, y - e * .12f)
                    lineTo(e, e); lineTo(0f, e); close()
                }
                canvas.drawPath(wave, paint)
            }
            5 -> repeat(6) { i ->
                paint.color = if (i % 2 == 0) dark else glow
                paint.alpha = 135
                val x = e * (i * .23f - .35f + jitter)
                val shape = Path().apply {
                    moveTo(x, 0f); lineTo(x + e * .25f, 0f); lineTo(x + e * .73f, e); lineTo(x + e * .48f, e); close()
                }
                canvas.drawPath(shape, paint)
            }
        }
        paint.shader = null
        paint.alpha = 255
    }

    private companion object {
        const val STYLES = 6
        const val HUES = 24
        const val COMBINATIONS = STYLES * HUES * (HUES - 1)
    }
}
