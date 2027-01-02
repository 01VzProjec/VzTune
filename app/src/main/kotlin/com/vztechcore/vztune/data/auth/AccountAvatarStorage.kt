/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object AccountAvatarStorage {
    private const val MAX_DIM = 512

    fun copyAvatarToInternal(context: Context, accountId: String, sourceUri: Uri): String? {
        return runCatching {
            val safeId = accountId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "local_default" }
            val dir = File(context.filesDir, "accounts/$safeId").apply { mkdirs() }
            val target = File(dir, "avatar_${System.currentTimeMillis()}.jpg")

            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val bitmap = input.use { BitmapFactory.decodeStream(it) } ?: return null
            val scaled = scaleDown(bitmap, MAX_DIM)
            try {
                FileOutputStream(target).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
            } finally {
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()
            }

            // Limpa avatares antigos da mesma conta
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("avatar_") && file != target) {
                    runCatching { file.delete() }
                }
            }

            Uri.fromFile(target).toString()
        }.getOrNull()
    }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }
}
