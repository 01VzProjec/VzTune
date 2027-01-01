// TEMPORARY FILE - Remove after debugging account/banner flow.
package com.vztechcore.vztune.ui.screens.debuglog

import androidx.compose.runtime.mutableStateListOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DebugLevel {
    ERROR,   // Vermelho
    SUCCESS, // Verde
    WARN,    // Laranja
    INFO,    // Branco
}

data class DebugEntry(
    val id: Long,
    val time: String,
    val level: DebugLevel,
    val tag: String,
    val message: String,
)

object VzDebugLog {
    private const val MAX_LINES = 800
    private val lock = Any()
    private var nextId = 1L
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    val entries = mutableStateListOf<DebugEntry>()

    fun info(tag: String, message: String) = add(DebugLevel.INFO, tag, message)
    fun ok(tag: String, message: String) = add(DebugLevel.SUCCESS, tag, message)
    fun warn(tag: String, message: String) = add(DebugLevel.WARN, tag, message)
    fun error(tag: String, message: String) = add(DebugLevel.ERROR, tag, message)

    private fun add(level: DebugLevel, tag: String, message: String) {
        val entry = synchronized(lock) {
            DebugEntry(
                id = nextId++,
                time = timeFmt.format(Date()),
                level = level,
                tag = tag,
                message = message,
            )
        }
        // Append on the main thread when possible to keep Compose SnapshotStateList happy
        try {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                entries.add(entry)
                if (entries.size > MAX_LINES) {
                    val overflow = entries.size - MAX_LINES
                    entries.removeRange(0, overflow)
                }
            }
        } catch (_: Exception) {
            // Ignore in unit tests without Looper
        }
    }

    fun clear() {
        entries.clear()
    }

    fun asPlainText(): String =
        entries.joinToString("\n") { "[${it.time}] [${it.level.name}] [${it.tag}] ${it.message}" }
}
