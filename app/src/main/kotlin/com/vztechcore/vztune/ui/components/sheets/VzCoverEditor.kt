/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.sheets

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val COVER_SIZE = 1024
private const val MAX_ZOOM = 6f

/** Shared editor for creation and replacement of local playlist covers. */
@Composable
internal fun VzCoverEditor(source: Uri, onDismiss: () -> Unit, onConfirm: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var image by remember(source) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(source) { mutableStateOf(false) }
    var saving by remember(source) { mutableStateOf(false) }
    var saveFailed by remember(source) { mutableStateOf(false) }
    var zoom by remember(source) { mutableFloatStateOf(1f) }
    var center by remember(source) { mutableStateOf(Offset(.5f, .5f)) }
    LaunchedEffect(source) {
        try {
            val request = ImageRequest.Builder(context).data(source).size(2048, 2048)
                .scale(Scale.FIT).allowHardware(false).build()
            val result = context.imageLoader.execute(request)
            val bmp = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            image = bmp
            failed = bmp == null
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    val bmp = image
    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false, dismissOnBackPress = !saving,
    )) {
        Column(Modifier.fillMaxSize().background(Color(0xFF292929)).safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = !saving, onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = .75f))) { Text("Cancelar") }
                Text("Editar capa", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Button(enabled = !saving && bmp != null, colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF60A5FA), contentColor = Color(0xFF0A0F1E),
                    disabledContainerColor = Color.White.copy(alpha = .12f), disabledContentColor = Color.White.copy(alpha = .4f),
                ), onClick = {
                    val selected = bmp ?: return@Button
                    val crop = cropRect(selected, center, zoom)
                    saving = true
                    saveFailed = false
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { exportCrop(context, selected, crop) }
                        saving = false
                        if (saved != null) onConfirm(saved) else saveFailed = true
                    }
                }) { Text(if (saving) "Salvando…" else "Concluir", fontWeight = FontWeight.Bold) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                when {
                    failed -> Text("Não foi possível abrir esta imagem.", color = Color.White)
                    bmp == null -> CircularProgressIndicator()
                    else -> {
                        val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
                        Canvas(Modifier.fillMaxSize().pointerInput(bmp, saving) {
                            if (saving) return@pointerInput
                            detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                val side = min(size.width, size.height) * .88f
                                if (side > 0f && gestureZoom.isFinite()) {
                                    val previous = zoom
                                    val next = (previous * gestureZoom).coerceIn(1f, MAX_ZOOM)
                                    val shortEdge = min(bmp.width, bmp.height).toFloat()
                                    val anchor = centroid - Offset(size.width / 2f, size.height / 2f)
                                    val shift = (anchor * (next / previous - 1f) - pan) * (shortEdge / (side * next))
                                    val moved = center + Offset(shift.x / bmp.width, shift.y / bmp.height)
                                    center = constrainedCenter(bmp, moved, next)
                                    zoom = next
                                }
                            }
                        }) {
                            val side = size.minDimension * .88f
                            val left = (size.width - side) / 2f
                            val top = (size.height - side) / 2f
                            val crop = cropRect(bmp, center, zoom)
                            val scale = side / crop.width()
                            val imageLeft = left - crop.left * scale
                            val imageTop = top - crop.top * scale
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawBitmap(bmp, null,
                                    RectF(imageLeft, imageTop, imageLeft + bmp.width * scale, imageTop + bmp.height * scale), paint)
                            }
                            val shade = Color(0xFF292929).copy(alpha = .80f)
                            drawRect(shade, size = Size(size.width, top))
                            drawRect(shade, Offset(0f, top + side), Size(size.width, top))
                            drawRect(shade, Offset(0f, top), Size(left, side))
                            drawRect(shade, Offset(left + side, top), Size(left, side))
                            drawRect(Color.White, Offset(left, top), Size(side, side), style = Stroke(1.dp.toPx()))
                        }
                    }
                }
            }
            if (saveFailed) Text("Não foi possível gravar o recorte. Tente novamente.", color = Color(0xFFFFA3A3))
            if (bmp != null) {
                Text("Arraste a foto e use dois dedos para ajustar.", color = Color.White.copy(alpha = .72f),
                    style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Slider(value = zoom, onValueChange = { value ->
                        center = constrainedCenter(bmp, center, value)
                        zoom = value
                    }, modifier = Modifier.weight(1f), enabled = !saving, valueRange = 1f..MAX_ZOOM,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF60A5FA), activeTrackColor = Color(0xFF60A5FA)))
                    TextButton(enabled = !saving, onClick = { zoom = 1f; center = Offset(.5f, .5f) }) { Text("Restaurar") }
                }
            }
        }
    }
}

private fun constrainedCenter(bitmap: Bitmap, center: Offset, zoom: Float): Offset {
    val half = min(bitmap.width, bitmap.height) / (2f * zoom)
    val dx = (half / bitmap.width).coerceAtMost(.5f)
    val dy = (half / bitmap.height).coerceAtMost(.5f)
    return Offset(center.x.coerceIn(dx, 1f - dx), center.y.coerceIn(dy, 1f - dy))
}

private fun cropRect(bitmap: Bitmap, center: Offset, zoom: Float): RectF {
    val safe = constrainedCenter(bitmap, center, zoom)
    val side = min(bitmap.width, bitmap.height) / zoom
    val x = (safe.x * bitmap.width - side / 2f).coerceIn(0f, (bitmap.width - side).coerceAtLeast(0f))
    val y = (safe.y * bitmap.height - side / 2f).coerceIn(0f, (bitmap.height - side).coerceAtLeast(0f))
    return RectF(x, y, x + side, y + side)
}

private fun exportCrop(context: Context, bitmap: Bitmap, crop: RectF): Uri? {
    var output: File? = null
    return try {
        val dir = File(context.cacheDir, "cover_editor").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 86_400_000L
        dir.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
        val target = File.createTempFile("vz_crop_", ".jpg", dir)
        output = target
        val square = Bitmap.createBitmap(COVER_SIZE, COVER_SIZE, Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(square)
            val scale = COVER_SIZE / crop.width()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawColor(android.graphics.Color.BLACK)
            canvas.drawBitmap(bitmap, null, RectF(-crop.left * scale, -crop.top * scale,
                (bitmap.width - crop.left) * scale, (bitmap.height - crop.top) * scale), paint)
            target.outputStream().use { check(square.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
        } finally { square.recycle() }
        Uri.fromFile(target)
    } catch (_: Exception) {
        output?.delete()
        null
    }
}
