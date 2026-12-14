package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
        val target = File(directory(), "eclipse_${clean(playlistId)}_${playlistId.hashCode().toUInt().toString(16)}.jpg")
        if (target.isFile && target.length() > 0L) return@writeSafely Uri.fromFile(target).toString()
        val side = 1024
        val edge = side.toFloat()
        val (dark, glow) = PALETTES[(playlistId.hashCode() and Int.MAX_VALUE) % PALETTES.size]
        val logo = context.getDrawable(logoRes)?.mutate() ?: return@writeSafely null
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = RadialGradient(edge * .35f, edge * .83f, edge,
                intArrayOf(glow, dark), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, edge, edge, paint)
            paint.shader = RadialGradient(edge * .14f, edge * .38f, edge * .61f,
                intArrayOf(dark, dark, glow, Color.TRANSPARENT),
                floatArrayOf(0f, .73f, .85f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(edge * .14f, edge * .38f, edge * .61f, paint)
            val badge = 152
            val inset = 64
            val iw = logo.intrinsicWidth.coerceAtLeast(1)
            val ih = logo.intrinsicHeight.coerceAtLeast(1)
            val scale = badge.toFloat() / maxOf(iw, ih)
            val width = (iw * scale).toInt().coerceAtLeast(1)
            val height = (ih * scale).toInt().coerceAtLeast(1)
            val right = side - inset
            logo.setBounds(right - width, inset, right, inset + height)
            logo.draw(canvas)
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

    private companion object {
        val PALETTES = listOf(
            0xFF100B2C.toInt() to 0xFF7060FF.toInt(),
            0xFF0A132B.toInt() to 0xFF23A6F8.toInt(),
            0xFF071B20.toInt() to 0xFF1DD8BC.toInt(),
            0xFF2C1027.toInt() to 0xFFF15C9E.toInt(),
            0xFF281329.toInt() to 0xFFFF8754.toInt(),
            0xFF0D201E.toInt() to 0xFF8DCF7A.toInt(),
            0xFF251344.toInt() to 0xFFDF73E8.toInt(),
            0xFF081A35.toInt() to 0xFF5A75FF.toInt(),
        )
    }
}
