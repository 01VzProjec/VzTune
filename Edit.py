#!/usr/bin/env python3
"""
Idempotent patch script for VzTune YT Music stability & diagnostics.
Run from the VzTune project root: python3 edit.py
Uses only the Python standard library. Does not create temp files or delete files.
"""

from pathlib import Path
import sys


ROOT = Path.cwd()


def read_text(rel_path: str) -> str:
    path = ROOT / rel_path
    if not path.is_file():
        raise FileNotFoundError(f"Missing target file: {rel_path}")
    return path.read_text(encoding="utf-8")


def write_text(rel_path: str, content: str) -> None:
    path = ROOT / rel_path
    path.write_text(content, encoding="utf-8")


def replace_once(content: str, old: str, new: str, label: str, rel_path: str) -> str:
    count = content.count(old)
    if count == 0:
        raise ValueError(f"[{rel_path}] Expected snippet not found for: {label}")
    if count > 1:
        raise ValueError(f"[{rel_path}] Expected snippet matched {count} times for: {label}")
    return content.replace(old, new, 1)


def patch_innertube() -> str:
    rel = "data/src/main/kotlin/com/vztechcore/vztune/data/innertube/Innertube.kt"
    content = read_text(rel)
    if "enum class InnerTubeErrorKind" in content and "fun formatDiagnostics(" in content:
        return "ALREADY_APPLIED"

    new_content = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.innertube

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

enum class InnerTubeErrorKind {
    RATE_LIMIT,
    FORBIDDEN,
    UNAUTHORIZED,
    SERVER,
    HTTP,
    TIMEOUT,
    NETWORK,
    DNS,
    SSL,
    EMPTY,
    INVALID_RESPONSE,
    NOT_PLAYABLE,
    UNKNOWN,
}

class InnerTubeException(
    val kind: InnerTubeErrorKind,
    val httpCode: Int? = null,
    val endpoint: String = "",
    override val message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

object InnerTube {

    private const val API = "https://music.youtube.com/youtubei/v1"
    private const val MAX_RETRIES = 1
    private const val RETRY_BACKOFF_MS = 400L
    private const val RATE_LIMIT_BASE_COOLDOWN_MS = 15_000L
    private const val RATE_LIMIT_MAX_COOLDOWN_MS = 60_000L
    private const val DIAGNOSTIC_BUFFER_SIZE = 20
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var visitorData: String? = null

    @Volatile
    private var rateLimitUntilMs: Long = 0L

    @Volatile
    private var consecutiveRateLimits: Int = 0

    private val diagnosticLock = Any()
    private val diagnosticEntries = ArrayDeque<String>(DIAGNOSTIC_BUFFER_SIZE)

    private data class Client(
        val name: String,
        val clientNameId: String,
        val version: String,
        val apiKey: String,
        val userAgent: String,
        val origin: String? = null,
        val referer: String? = null,
    )

    // Used for search, browse, album, playlist, and artist endpoints.
    private val WEB_REMIX = Client(
        name = "WEB_REMIX",
        clientNameId = "67",
        version = "1.20261120.01.00",
        apiKey = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        origin = "https://music.youtube.com",
        referer = "https://music.youtube.com/",
    )

    // Used for the player endpoint (streaming / technical metadata).
    private val ANDROID_MUSIC = Client(
        name = "ANDROID_MUSIC",
        clientNameId = "21",
        version = "5.01",
        apiKey = "AIzaSyAOghZGza2MQSZkY_zfZ370N-PUdXEo8AI",
        userAgent = "Mozilla/5.0 (Linux; Android 6.0; Nexus 5 Build/MRA58N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/65.0.3325.181 Mobile Safari/537.36",
        origin = "https://music.youtube.com",
    )

    // ================= BODY BUILDERS =================

    private fun buildBody(client: Client): JSONObject = JSONObject().apply {
        put("context", JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", client.name)
                put("clientVersion", client.version)
                put("hl", "pt-BR")
                put("gl", "BR")
                visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
            })
        })
    }

    // ================= ENDPOINTS =================

    fun search(query: String, params: String? = null): JSONObject =
        post("search", WEB_REMIX, buildBody(WEB_REMIX).apply {
            put("query", query)
            if (params != null) put("params", params)
        })

    fun searchContinuation(token: String): JSONObject =
        post("search", WEB_REMIX, buildBody(WEB_REMIX).apply {
            put("continuation", token)
        })

    fun browse(browseId: String, params: String? = null): JSONObject =
        post("browse", WEB_REMIX, buildBody(WEB_REMIX).apply {
            put("browseId", browseId)
            if (!params.isNullOrBlank()) put("params", params)
        })

    fun browseContinuation(token: String): JSONObject =
        post("browse", WEB_REMIX, buildBody(WEB_REMIX).apply {
            put("continuation", token)
        })

    fun searchSuggestions(input: String): JSONObject =
        post("music/get_search_suggestions", WEB_REMIX, buildBody(WEB_REMIX).apply {
            put("input", input)
        })

    /**
     * Player endpoint using ANDROID_MUSIC.
     * Returns streamingData with actual bitrate when playable.
     */
    suspend fun player(videoId: String): JSONObject = coroutineScope {
        val json = post("player", ANDROID_MUSIC, buildBody(ANDROID_MUSIC).apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("params", "CgIQBg")
        })
        if (isPlayable(json)) {
            json
        } else {
            val status = json.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            recordDiagnostic("player", "NOT_PLAYABLE", 0L, status.ifBlank { "unknown" })
            throw InnerTubeException(
                kind = InnerTubeErrorKind.NOT_PLAYABLE,
                httpCode = null,
                endpoint = "player",
                message = "Not playable",
            )
        }
    }

    internal suspend fun searchCancellable(query: String, params: String?, token: String?): JSONObject =
        suspendCancellableCoroutine { continuation ->
            val cooldownError = checkRateLimitCooldown("search")
            if (cooldownError != null) {
                continuation.resumeWithException(cooldownError)
                return@suspendCancellableCoroutine
            }

            val body = buildBody(WEB_REMIX).apply {
                if (token != null) put("continuation", token)
                else {
                    put("query", query)
                    if (params != null) put("params", params)
                }
            }
            val startMs = System.currentTimeMillis()
            val call = http.newCall(buildRequest("search", WEB_REMIX, body))
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    val elapsed = System.currentTimeMillis() - startMs
                    val mapped = classifyIoException("search", e)
                    recordDiagnostic("search", mapped.kind.name, elapsed, mapped.message)
                    continuation.resumeWithException(mapped)
                }

                override fun onResponse(call: Call, response: Response) {
                    val elapsed = System.currentTimeMillis() - startMs
                    val result = runCatching {
                        response.use { readResponse("search", it, elapsed) }
                    }
                    continuation.resumeWith(result)
                }
            })
        }

    private fun buildRequest(endpoint: String, client: Client, body: JSONObject): Request =
        Request.Builder()
            .url("$API/$endpoint?prettyPrint=false&key=${client.apiKey}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept-Language", "pt-BR,pt;q=0.9")
            .addHeader("User-Agent", client.userAgent)
            .addHeader("X-Goog-Api-Format-Version", "1")
            .addHeader("X-YouTube-Client-Name", client.clientNameId)
            .addHeader("X-YouTube-Client-Version", client.version)
            .addHeader("x-origin", "https://music.youtube.com")
            .apply {
                client.origin?.let { addHeader("Origin", it) }
                client.referer?.let { addHeader("Referer", it) }
                visitorData?.takeIf { it.isNotBlank() }?.let { addHeader("X-Goog-Visitor-Id", it) }
            }
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

    private fun post(endpoint: String, client: Client, body: JSONObject): JSONObject {
        checkRateLimitCooldown(endpoint)?.let { throw it }

        var lastError: InnerTubeException? = null
        for (attempt in 0..MAX_RETRIES) {
            if (attempt > 0) {
                try {
                    Thread.sleep(RETRY_BACKOFF_MS)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw lastError ?: InnerTubeException(
                        kind = InnerTubeErrorKind.NETWORK,
                        endpoint = endpoint,
                        message = "Request interrupted",
                        cause = interrupted,
                    )
                }
                checkRateLimitCooldown(endpoint)?.let { throw it }
            }

            val startMs = System.currentTimeMillis()
            try {
                return http.newCall(buildRequest(endpoint, client, body)).execute().use { response ->
                    val elapsed = System.currentTimeMillis() - startMs
                    readResponse(endpoint, response, elapsed)
                }
            } catch (error: InnerTubeException) {
                lastError = error
                if (!shouldRetry(error) || attempt >= MAX_RETRIES) throw error
            } catch (error: IOException) {
                val elapsed = System.currentTimeMillis() - startMs
                val mapped = classifyIoException(endpoint, error)
                recordDiagnostic(endpoint, mapped.kind.name, elapsed, mapped.message)
                lastError = mapped
                if (!shouldRetry(mapped) || attempt >= MAX_RETRIES) throw mapped
            }
        }
        throw lastError ?: InnerTubeException(
            kind = InnerTubeErrorKind.UNKNOWN,
            endpoint = endpoint,
            message = "Unknown InnerTube error",
        )
    }

    private fun readResponse(endpoint: String, response: Response, elapsedMs: Long): JSONObject {
        val code = response.code
        if (!response.isSuccessful) {
            val mapped = classifyHttpCode(endpoint, code)
            if (code == 429) registerRateLimit()
            recordDiagnostic(endpoint, "HTTP $code", elapsedMs, mapped.kind.name)
            throw mapped
        }

        resetRateLimit()
        val text = response.body?.string()
        if (text.isNullOrBlank()) {
            recordDiagnostic(endpoint, "EMPTY", elapsedMs, "HTTP $code empty body")
            throw InnerTubeException(
                kind = InnerTubeErrorKind.EMPTY,
                httpCode = code,
                endpoint = endpoint,
                message = "InnerTube empty",
            )
        }

        val json = try {
            JSONObject(text)
        } catch (error: Exception) {
            recordDiagnostic(endpoint, "INVALID_RESPONSE", elapsedMs, "Invalid JSON")
            throw InnerTubeException(
                kind = InnerTubeErrorKind.INVALID_RESPONSE,
                httpCode = code,
                endpoint = endpoint,
                message = "InnerTube invalid JSON",
                cause = error,
            )
        }

        json.optJSONObject("responseContext")
            ?.optString("visitorData")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?.let { visitorData = it }

        recordDiagnostic(endpoint, "OK $code", elapsedMs, "")
        return json
    }

    private fun shouldRetry(error: InnerTubeException): Boolean = when (error.kind) {
        InnerTubeErrorKind.TIMEOUT,
        InnerTubeErrorKind.NETWORK,
        -> true
        InnerTubeErrorKind.SERVER -> error.httpCode == 502 || error.httpCode == 503 || error.httpCode == 504
        else -> false
    }

    private fun checkRateLimitCooldown(endpoint: String): InnerTubeException? {
        val remainingMs = rateLimitUntilMs - System.currentTimeMillis()
        if (remainingMs <= 0L) return null
        val seconds = (remainingMs + 999L) / 1000L
        recordDiagnostic(endpoint, "COOLDOWN 429", 0L, "${seconds}s left")
        return InnerTubeException(
            kind = InnerTubeErrorKind.RATE_LIMIT,
            httpCode = 429,
            endpoint = endpoint,
            message = "InnerTube HTTP 429 (cooldown ${seconds}s)",
        )
    }

    private fun registerRateLimit() {
        val count = consecutiveRateLimits + 1
        consecutiveRateLimits = count
        val cooldown = minOf(RATE_LIMIT_MAX_COOLDOWN_MS, RATE_LIMIT_BASE_COOLDOWN_MS * count)
        rateLimitUntilMs = System.currentTimeMillis() + cooldown
    }

    private fun resetRateLimit() {
        if (consecutiveRateLimits != 0 || rateLimitUntilMs != 0L) {
            consecutiveRateLimits = 0
            rateLimitUntilMs = 0L
        }
    }

    private fun classifyHttpCode(endpoint: String, code: Int): InnerTubeException {
        val kind = when (code) {
            429 -> InnerTubeErrorKind.RATE_LIMIT
            403 -> InnerTubeErrorKind.FORBIDDEN
            401 -> InnerTubeErrorKind.UNAUTHORIZED
            in 500..599 -> InnerTubeErrorKind.SERVER
            else -> InnerTubeErrorKind.HTTP
        }
        return InnerTubeException(
            kind = kind,
            httpCode = code,
            endpoint = endpoint,
            message = "InnerTube HTTP $code",
        )
    }

    private fun classifyIoException(endpoint: String, error: IOException): InnerTubeException {
        val kind = when (error) {
            is SocketTimeoutException -> InnerTubeErrorKind.TIMEOUT
            is UnknownHostException -> InnerTubeErrorKind.DNS
            is SSLException -> InnerTubeErrorKind.SSL
            is ConnectException -> InnerTubeErrorKind.NETWORK
            else -> InnerTubeErrorKind.NETWORK
        }
        return InnerTubeException(
            kind = kind,
            httpCode = null,
            endpoint = endpoint,
            message = "InnerTube ${kind.name}: ${error.javaClass.simpleName}",
            cause = error,
        )
    }

    private fun recordDiagnostic(endpoint: String, status: String, elapsedMs: Long, note: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val suffix = if (note.isNotBlank()) " | $note" else ""
        val line = "[$time] $endpoint -> $status (${elapsedMs}ms)$suffix"
        synchronized(diagnosticLock) {
            while (diagnosticEntries.size >= DIAGNOSTIC_BUFFER_SIZE) {
                diagnosticEntries.removeFirst()
            }
            diagnosticEntries.addLast(line)
        }
    }

    fun formatDiagnostics(lastError: InnerTubeException? = null): String {
        val sb = StringBuilder()
        sb.appendLine("client=${WEB_REMIX.name}/${WEB_REMIX.version} (id=${WEB_REMIX.clientNameId})")
        sb.appendLine("visitorData=${if (!visitorData.isNullOrBlank()) "present" else "missing"}")
        val remainingMs = rateLimitUntilMs - System.currentTimeMillis()
        if (remainingMs > 0L) {
            sb.appendLine("cooldown429=${(remainingMs + 999L) / 1000L}s (hits=$consecutiveRateLimits)")
        }
        if (lastError != null) {
            sb.appendLine("lastError=${lastError.kind.name} code=${lastError.httpCode ?: "-"} ep=${lastError.endpoint}")
            sb.appendLine("detail=${lastError.message}")
        }
        sb.appendLine("--- recent requests ---")
        synchronized(diagnosticLock) {
            if (diagnosticEntries.isEmpty()) {
                sb.appendLine("(empty)")
            } else {
                diagnosticEntries.forEach { sb.appendLine(it) }
            }
        }
        return sb.toString().trimEnd()
    }

    // ================= HELPERS =================

    fun isPlayable(playerJson: JSONObject): Boolean =
        playerJson.optJSONObject("playabilityStatus")?.optString("status") == "OK"

    fun findContinuationToken(node: Any?): String? {
        // Collect all continuation tokens and return the last one (main grid usually comes last).
        val tokens = mutableListOf<String>()
        fun walk(n: Any?) {
            when (n) {
                is JSONObject -> {
                    n.optJSONObject("continuationCommand")?.optString("token")
                        ?.takeIf { it.isNotBlank() && it != "null" && it.length > 10 }
                        ?.let { tokens += it }
                    n.optJSONObject("nextContinuationData")?.optString("continuation")
                        ?.takeIf { it.isNotBlank() && it != "null" && it.length > 10 }
                        ?.let { tokens += it }
                    n.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")
                        ?.optString("token")
                        ?.takeIf { it.isNotBlank() && it != "null" && it.length > 10 }
                        ?.let { tokens += it }
                    val keys = n.keys()
                    while (keys.hasNext()) walk(n.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until n.length()) walk(n.opt(i))
            }
        }
        walk(node)
        return tokens.lastOrNull()
    }
}
'''
    write_text(rel, new_content)
    return "UPDATED"


def patch_authenticated_innertube() -> str:
    rel = "data/src/main/kotlin/com/vztechcore/vztune/data/auth/AuthenticatedInnerTube.kt"
    content = read_text(rel)
    target_new = 'const val MUSIC_CLIENT_VERSION = "1.20261120.01.00"'
    target_old = 'const val MUSIC_CLIENT_VERSION = "1.20250616.01.00"'
    if target_new in content:
        return "ALREADY_APPLIED"
    content = replace_once(content, target_old, target_new, "MUSIC_CLIENT_VERSION", rel)
    write_text(rel, content)
    return "UPDATED"


def patch_ytmusic_caches() -> str:
    rel = "data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicCaches.kt"
    content = read_text(rel)
    if "class TtlCache" in content and "val searchCache =" in content:
        return "ALREADY_APPLIED"

    new_content = '''/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.ytmusic

import com.vztechcore.vztune.core.domain.music.Source
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared in-memory caches across the whole YT Music pipeline.
 * Same lifetime as the app process — keyed by videoId or browse/query key.
 */
internal object YTMusicCaches {

    /** Which source each video belongs to (YT_MUSIC vs YOUTUBE). */
    val sourceCache = ConcurrentHashMap<String, Source>()

    /** Resolved artist name per video (avoids repeated player calls). */
    val authorCache = ConcurrentHashMap<String, String>()

    /** Resolved thumbnail URL per video. */
    val thumbnailCache = ConcurrentHashMap<String, String?>()

    /** Video IDs whose source is still uncertain. */
    val uncertainIds = ConcurrentHashMap.newKeySet<String>()

    /** Raw JSON TTL caches to reduce burst traffic against music.youtube.com. */
    val searchCache = TtlCache<String, JSONObject>(maxEntries = 60, ttlMs = 3 * 60 * 1000L)
    val artistCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 5 * 60 * 1000L)
    val albumCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 5 * 60 * 1000L)
    val playlistCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 3 * 60 * 1000L)

    class TtlCache<K, V>(
        private val maxEntries: Int,
        private val ttlMs: Long,
    ) {
        private data class Entry<V>(val value: V, val expiresAtMs: Long)

        private val map = object : LinkedHashMap<K, Entry<V>>(maxEntries, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean =
                size > maxEntries
        }

        fun get(key: K): V? = synchronized(this) {
            val entry = map[key] ?: return null
            if (System.currentTimeMillis() >= entry.expiresAtMs) {
                map.remove(key)
                return null
            }
            entry.value
        }

        fun put(key: K, value: V) = synchronized(this) {
            map[key] = Entry(value, System.currentTimeMillis() + ttlMs)
        }
    }
}
'''
    write_text(rel, new_content)
    return "UPDATED"


def patch_ytmusic_repository() -> str:
    rel = "data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicRepository.kt"
    content = read_text(rel)
    if "data class YtMusicErrorEvent" in content and "private fun reportError(" in content:
        return "ALREADY_APPLIED"

    # 1. Imports
    content = replace_once(
        content,
        "import com.vztechcore.vztune.data.innertube.InnerTube\n",
        (
            "import com.vztechcore.vztune.data.innertube.InnerTube\n"
            "import com.vztechcore.vztune.data.innertube.InnerTubeErrorKind\n"
            "import com.vztechcore.vztune.data.innertube.InnerTubeException\n"
            "import java.util.concurrent.ConcurrentHashMap\n"
            "import java.util.concurrent.atomic.AtomicLong\n"
            "import kotlinx.coroutines.flow.MutableSharedFlow\n"
            "import kotlinx.coroutines.flow.SharedFlow\n"
            "import kotlinx.coroutines.flow.asSharedFlow\n"
        ),
        "imports",
        rel,
    )

    # 2. Error event model + flow + throttle
    content = replace_once(
        content,
        "    sealed interface SearchNetworkEvent {",
        (
            "    data class YtMusicErrorEvent(\n"
            "        val id: Long,\n"
            "        val userMessage: String,\n"
            "        val httpCode: String?,\n"
            "        val logText: String,\n"
            "        val timestampMs: Long,\n"
            "    )\n\n"
            "    private val errorEventCounter = AtomicLong(0L)\n"
            "    private val lastErrorEmitMs = ConcurrentHashMap<String, Long>()\n"
            "    private val _errorEvents = MutableSharedFlow<YtMusicErrorEvent>(extraBufferCapacity = 8)\n"
            "    val errorEvents: SharedFlow<YtMusicErrorEvent> = _errorEvents.asSharedFlow()\n\n"
            "    private fun reportError(endpoint: String, failure: Throwable) {\n"
            "        if (failure is CancellationException) return\n"
            "        val inner = failure as? InnerTubeException\n"
            "        val httpCode = inner?.httpCode?.toString()\n"
            "        val throttleKey = \"$endpoint:${httpCode ?: inner?.kind?.name ?: failure.javaClass.simpleName}\"\n"
            "        val now = System.currentTimeMillis()\n"
            "        val previous = lastErrorEmitMs[throttleKey] ?: 0L\n"
            "        if (now - previous < 4_000L) return\n"
            "        lastErrorEmitMs[throttleKey] = now\n\n"
            "        val userMessage = when (inner?.kind) {\n"
            "            InnerTubeErrorKind.RATE_LIMIT -> \"YT Music temporariamente limitado (HTTP 429).\"\n"
            "            InnerTubeErrorKind.FORBIDDEN -> \"YT Music recusou o acesso (HTTP 403).\"\n"
            "            InnerTubeErrorKind.UNAUTHORIZED -> \"Sessão não autorizada no YT Music (HTTP 401).\"\n"
            "            InnerTubeErrorKind.SERVER -> \"YT Music instável no momento (HTTP ${httpCode ?: \"5xx\"}).\"\n"
            "            InnerTubeErrorKind.TIMEOUT -> \"YT Music demorou demais para responder.\"\n"
            "            InnerTubeErrorKind.DNS -> \"Falha ao encontrar o servidor do YT Music.\"\n"
            "            InnerTubeErrorKind.SSL -> \"Falha de segurança na conexão com o YT Music.\"\n"
            "            InnerTubeErrorKind.NETWORK -> \"Sem resposta da rede ao acessar o YT Music.\"\n"
            "            InnerTubeErrorKind.EMPTY,\n"
            "            InnerTubeErrorKind.INVALID_RESPONSE,\n"
            "            -> \"YT Music enviou uma resposta inválida.\"\n"
            "            InnerTubeErrorKind.HTTP -> \"Erro no YT Music (HTTP ${httpCode ?: \"?\"}).\"\n"
            "            else -> \"Não foi possível carregar o YT Music.\"\n"
            "        }\n\n"
            "        val baseLog = InnerTube.formatDiagnostics(inner)\n"
            "        val logText = if (inner != null) {\n"
            "            baseLog\n"
            "        } else {\n"
            "            \"$baseLog\\nexception=${failure.javaClass.simpleName}: ${failure.message.orEmpty()}\"\n"
            "        }\n"
            "        Log.w(\"VzTuneYTMusic\", \"$endpoint failed: code=${httpCode ?: inner?.kind?.name ?: failure.javaClass.simpleName}\")\n"
            "        _errorEvents.tryEmit(\n"
            "            YtMusicErrorEvent(\n"
            "                id = errorEventCounter.incrementAndGet(),\n"
            "                userMessage = userMessage,\n"
            "                httpCode = httpCode,\n"
            "                logText = logText,\n"
            "                timestampMs = now,\n"
            "            )\n"
            "        )\n"
            "    }\n\n"
            "    sealed interface SearchNetworkEvent {"
        ),
        "errorEvents",
        rel,
    )

    # 3. Search caching & error emission
    old_search = (
        "        val (hits, next) = try {\n"
        "            val json = if (onNetworkEvent != null) {\n"
        "                searchWithNetworkFeedback(query, filter.params, continuation, onNetworkEvent)\n"
        "            } else if (continuation == null) InnerTube.search(query, filter.params)\n"
        "            else InnerTube.searchContinuation(continuation)\n"
        "            check(json.optJSONObject(\"error\") == null) { \"InnerTube returned an error payload\" }\n"
        "            val parsed = YTMusicSearchParser.parseSearchResults(json)\n"
        "            parsed.mapNotNull { YTMusicSearchParser.toHit(it, filter) } to InnerTube.findContinuationToken(json)\n"
        "        } catch (cancelled: CancellationException) {\n"
        "            throw cancelled\n"
        "        } catch (failure: Exception) {\n"
        "            val status = failure.message?.let { Regex(\"^InnerTube HTTP ([0-9]{3})$\").matchEntire(it) }\n"
        "                ?.groupValues?.get(1)\n"
        "            val reason = status?.let { \"HTTP $it\" } ?: failure.javaClass.simpleName\n"
        "            Log.w(\"VzTuneYTMusic\", \"Search failed: filter=$filter, continuation=${continuation != null}, reason=$reason\")\n"
        "            return@withContext SearchPage(emptyList(), null, failed = true)\n"
        "        }"
    )
    new_search = (
        "        val cacheKey = if (continuation == null) \"${filter.name}|${query.trim().lowercase()}\" else null\n"
        "        val (hits, next) = try {\n"
        "            val cached = cacheKey?.let { YTMusicCaches.searchCache.get(it) }\n"
        "            val json = cached ?: run {\n"
        "                val fetched = if (onNetworkEvent != null) {\n"
        "                    searchWithNetworkFeedback(query, filter.params, continuation, onNetworkEvent)\n"
        "                } else if (continuation == null) InnerTube.search(query, filter.params)\n"
        "                else InnerTube.searchContinuation(continuation)\n"
        "                check(fetched.optJSONObject(\"error\") == null) { \"InnerTube returned an error payload\" }\n"
        "                if (cacheKey != null) YTMusicCaches.searchCache.put(cacheKey, fetched)\n"
        "                fetched\n"
        "            }\n"
        "            val parsed = YTMusicSearchParser.parseSearchResults(json)\n"
        "            parsed.mapNotNull { YTMusicSearchParser.toHit(it, filter) } to InnerTube.findContinuationToken(json)\n"
        "        } catch (cancelled: CancellationException) {\n"
        "            throw cancelled\n"
        "        } catch (failure: Exception) {\n"
        "            reportError(\"search\", failure)\n"
        "            return@withContext SearchPage(emptyList(), null, failed = true)\n"
        "        }"
    )
    content = replace_once(content, old_search, new_search, "search caching and error reporting", rel)

    # 4. browseAlbum caching & error emission
    old_album = (
        "        val json = runCatching { InnerTube.browse(browseId) }.getOrNull()\n"
        "            ?: return@withContext AlbumResult(null, null, null, null, null, emptyList())"
    )
    new_album = (
        "        val json = YTMusicCaches.albumCache.get(browseId) ?: try {\n"
        "            InnerTube.browse(browseId).also { payload ->\n"
        "                if (payload.optJSONObject(\"error\") == null) YTMusicCaches.albumCache.put(browseId, payload)\n"
        "            }\n"
        "        } catch (cancelled: CancellationException) {\n"
        "            throw cancelled\n"
        "        } catch (failure: Exception) {\n"
        "            reportError(\"browseAlbum\", failure)\n"
        "            return@withContext AlbumResult(null, null, null, null, null, emptyList())\n"
        "        }"
    )
    content = replace_once(content, old_album, new_album, "browseAlbum caching and error reporting", rel)

    # 5. browsePlaylist caching & error emission
    old_playlist = (
        "        val json = runCatching { InnerTube.browse(cleanId) }.getOrNull()\n"
        "            ?: return@withContext PlaylistResult(null, null, null, null, null, 0, null, null, emptyList(), null)"
    )
    new_playlist = (
        "        val json = YTMusicCaches.playlistCache.get(cleanId) ?: try {\n"
        "            InnerTube.browse(cleanId).also { payload ->\n"
        "                if (payload.optJSONObject(\"error\") == null) YTMusicCaches.playlistCache.put(cleanId, payload)\n"
        "            }\n"
        "        } catch (cancelled: CancellationException) {\n"
        "            throw cancelled\n"
        "        } catch (failure: Exception) {\n"
        "            reportError(\"browsePlaylist\", failure)\n"
        "            return@withContext PlaylistResult(null, null, null, null, null, 0, null, null, emptyList(), null)\n"
        "        }"
    )
    content = replace_once(content, old_playlist, new_playlist, "browsePlaylist caching and error reporting", rel)

    # 6. browseArtist caching & error emission
    old_artist = (
        "            val json = runCatching { InnerTube.browse(browseId) }.getOrNull()\n"
        "                ?: return@withContext ArtistResult("
    )
    new_artist = (
        "            val json = YTMusicCaches.artistCache.get(browseId) ?: try {\n"
        "                InnerTube.browse(browseId).also { payload ->\n"
        "                    if (payload.optJSONObject(\"error\") == null) YTMusicCaches.artistCache.put(browseId, payload)\n"
        "                }\n"
        "            } catch (cancelled: CancellationException) {\n"
        "                throw cancelled\n"
        "            } catch (failure: Exception) {\n"
        "                reportError(\"browseArtist\", failure)\n"
        "                return@withContext ArtistResult("
    )
    content = replace_once(content, old_artist, new_artist, "browseArtist caching and error reporting", rel)

    # Fix closing paren of ArtistResult fallback block inside catch
    old_artist_end = (
        "                    relatedArtists = emptyList()\n"
        "                )\n\n"
        "            val parsed = YTMusicArtistParser.parseArtistPage(browseId, json)"
    )
    new_artist_end = (
        "                    relatedArtists = emptyList()\n"
        "                )\n"
        "            }\n\n"
        "            val parsed = YTMusicArtistParser.parseArtistPage(browseId, json)"
    )
    content = replace_once(content, old_artist_end, new_artist_end, "browseArtist catch closing brace", rel)

    write_text(rel, content)
    return "UPDATED"


def patch_vz_info_bar() -> str:
    rel = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzInfoBar.kt"
    content = read_text(rel)
    if "val detailsLog: String? = null" in content and "YTMUSIC" in content:
        return "ALREADY_APPLIED"

    content = replace_once(
        content,
        "enum class VzInfoAction { COMMENT, LIKE_COMMENT, LIKE, SUBSCRIBE, PLAYLIST, GENERIC }",
        "enum class VzInfoAction { COMMENT, LIKE_COMMENT, LIKE, SUBSCRIBE, PLAYLIST, YTMUSIC, GENERIC }",
        "VzInfoAction.YTMUSIC",
        rel,
    )
    content = replace_once(
        content,
        (
            "data class VzInfoMessage(\n"
            "    val id: Long,\n"
            "    val type: VzInfoType,\n"
            "    val text: String,\n"
            "    val action: VzInfoAction = VzInfoAction.GENERIC,\n"
            "    val errorCode: String? = null,\n"
            "    val persistent: Boolean = false,\n"
            ")"
        ),
        (
            "data class VzInfoMessage(\n"
            "    val id: Long,\n"
            "    val type: VzInfoType,\n"
            "    val text: String,\n"
            "    val action: VzInfoAction = VzInfoAction.GENERIC,\n"
            "    val errorCode: String? = null,\n"
            "    val persistent: Boolean = false,\n"
            "    val detailsLog: String? = null,\n"
            ")"
        ),
        "VzInfoMessage.detailsLog",
        rel,
    )
    content = replace_once(
        content,
        (
            "    fun show(channel: String, type: VzInfoType, text: String, action: VzInfoAction = VzInfoAction.GENERIC, errorCode: String? = null) {\n"
            "        val msg = VzInfoMessage(counter.incrementAndGet(), type, text, action, errorCode)\n"
            "        if (channel == COMMENTS) _comments.value = msg else _global.value = msg\n"
            "    }"
        ),
        (
            "    fun show(\n"
            "        channel: String,\n"
            "        type: VzInfoType,\n"
            "        text: String,\n"
            "        action: VzInfoAction = VzInfoAction.GENERIC,\n"
            "        errorCode: String? = null,\n"
            "        detailsLog: String? = null,\n"
            "    ) {\n"
            "        val msg = VzInfoMessage(counter.incrementAndGet(), type, text, action, errorCode, detailsLog = detailsLog)\n"
            "        if (channel == COMMENTS) _comments.value = msg else _global.value = msg\n"
            "    }"
        ),
        "VzInfoCenter.show",
        rel,
    )
    content = replace_once(
        content,
        (
            "    fun showError(channel: String, text: String, action: VzInfoAction = VzInfoAction.GENERIC, errorCode: String? = null) =\n"
            "        show(channel, VzInfoType.ERROR, text, action, errorCode)"
        ),
        (
            "    fun showError(\n"
            "        channel: String,\n"
            "        text: String,\n"
            "        action: VzInfoAction = VzInfoAction.GENERIC,\n"
            "        errorCode: String? = null,\n"
            "        detailsLog: String? = null,\n"
            "    ) = show(channel, VzInfoType.ERROR, text, action, errorCode, detailsLog)"
        ),
        "VzInfoCenter.showError",
        rel,
    )
    write_text(rel, content)
    return "UPDATED"


def patch_vz_info_bar_content() -> str:
    rel = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzInfoBarContent.kt"
    content = read_text(rel)
    if "VzInfoAction.YTMUSIC ->" in content and "Copiar log" in content:
        return "ALREADY_APPLIED"

    content = replace_once(
        content,
        "import androidx.compose.foundation.shape.RoundedCornerShape\n",
        (
            "import androidx.compose.foundation.horizontalScroll\n"
            "import androidx.compose.foundation.layout.heightIn\n"
            "import androidx.compose.foundation.shape.RoundedCornerShape\n"
        ),
        "layout imports",
        rel,
    )
    content = replace_once(
        content,
        "import androidx.compose.material3.ModalBottomSheet\n",
        (
            "import androidx.compose.material3.ButtonDefaults\n"
            "import androidx.compose.material3.ModalBottomSheet\n"
            "import androidx.compose.material3.OutlinedButton\n"
        ),
        "material3 imports",
        rel,
    )
    content = replace_once(
        content,
        "import androidx.compose.ui.text.font.FontWeight\n",
        (
            "import androidx.compose.ui.platform.LocalContext\n"
            "import androidx.compose.ui.text.font.FontFamily\n"
            "import androidx.compose.ui.text.font.FontWeight\n"
        ),
        "text/context imports",
        rel,
    )
    content = replace_once(
        content,
        "import androidx.compose.ui.unit.dp\n",
        (
            "import androidx.compose.ui.unit.dp\n"
            "import androidx.compose.ui.unit.sp\n"
        ),
        "sp import",
        rel,
    )
    content = replace_once(
        content,
        "import com.vztechcore.vztune.ui.icons.actions.ExclamationCircle\n",
        (
            "import com.vztechcore.vztune.ui.components.text.copyToClipboard\n"
            "import com.vztechcore.vztune.ui.icons.actions.ContentCopy\n"
            "import com.vztechcore.vztune.ui.icons.actions.ExclamationCircle\n"
        ),
        "clipboard and icon imports",
        rel,
    )

    content = replace_once(
        content,
        "        VzInfoAction.PLAYLIST -> {\n"
        "            list += VzErrorReason(\n"
        "                \"Playlist removida\",\n"
        "                \"Se a playlist foi apagada, não dá pra mexer nela.\",\n"
        "            )\n"
        "        }",
        "        VzInfoAction.PLAYLIST -> {\n"
        "            list += VzErrorReason(\n"
        "                \"Playlist removida\",\n"
        "                \"Se a playlist foi apagada, não dá pra mexer nela.\",\n"
        "            )\n"
        "        }\n"
        "        VzInfoAction.YTMUSIC -> {\n"
        "            list += VzErrorReason(\n"
        "                \"Limite temporário do YouTube Music\",\n"
        "                \"Nos dados móveis (IP compartilhado pela operadora) ou após muitas buscas seguidas, o YouTube Music pode bloquear temporariamente o acesso (HTTP 429 ou 403) e voltar sozinho depois de alguns minutos.\",\n"
        "            )\n"
        "            list += VzErrorReason(\n"
        "                \"Oscilação de rede ou tempo esgotado\",\n"
        "                \"Se a conexão demorar demais para responder ou perder pacotes, o carregamento falha antes de trazer os dados.\",\n"
        "            )\n"
        "            list += VzErrorReason(\n"
        "                \"Use o log abaixo para confirmar\",\n"
        "                \"Copie o log de diagnóstico logo abaixo para saber exatamente se foi HTTP 429, 403, 5xx ou tempo esgotado.\",\n"
        "            )\n"
        "        }",
        "vzErrorReasons YTMUSIC",
        rel,
    )

    content = replace_once(
        content,
        "    val reasons = remember(message) { vzErrorReasons(message.action, message.errorCode) }",
        (
            "    val context = LocalContext.current\n"
            "    val reasons = remember(message) { vzErrorReasons(message.action, message.errorCode) }"
        ),
        "LocalContext in VzErrorReasonsSheet",
        rel,
    )

    content = replace_once(
        content,
        "            Spacer(Modifier.height(16.dp))\n"
        "            Text(\"O que tentar\", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)",
        "            if (!message.detailsLog.isNullOrBlank()) {\n"
        "                Spacer(Modifier.height(18.dp))\n"
        "                Text(\"Log de diagnóstico\", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)\n"
        "                Spacer(Modifier.height(8.dp))\n"
        "                Surface(\n"
        "                    shape = RoundedCornerShape(12.dp),\n"
        "                    color = Color(0xFF0A0F1D),\n"
        "                    modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),\n"
        "                ) {\n"
        "                    Text(\n"
        "                        text = message.detailsLog,\n"
        "                        modifier = Modifier\n"
        "                            .verticalScroll(rememberScrollState())\n"
        "                            .horizontalScroll(rememberScrollState())\n"
        "                            .padding(12.dp),\n"
        "                        fontFamily = FontFamily.Monospace,\n"
        "                        fontSize = 11.sp,\n"
        "                        lineHeight = 15.sp,\n"
        "                        color = Color(0xFFD6E2FF),\n"
        "                    )\n"
        "                }\n"
        "                Spacer(Modifier.height(10.dp))\n"
        "                OutlinedButton(\n"
        "                    onClick = { copyToClipboard(context, message.detailsLog, \"Log copiado.\") },\n"
        "                    shape = RoundedCornerShape(50),\n"
        "                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),\n"
        "                    modifier = Modifier.fillMaxWidth(),\n"
        "                ) {\n"
        "                    Icon(VzIcons.ContentCopy, null, modifier = Modifier.size(18.dp))\n"
        "                    Spacer(Modifier.width(8.dp))\n"
        "                    Text(\"Copiar log\")\n"
        "                }\n"
        "            }\n"
        "            Spacer(Modifier.height(16.dp))\n"
        "            Text(\"O que tentar\", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)",
        "diagnostic log section",
        rel,
    )

    write_text(rel, content)
    return "UPDATED"


def patch_main_viewmodel() -> str:
    rel = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/main/MainViewModel.kt"
    content = read_text(rel)
    if "ytMusicRepository: YTMusicRepository" in content:
        return "ALREADY_APPLIED"

    content = replace_once(
        content,
        "import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore\n",
        (
            "import com.vztechcore.vztune.data.prefs.store.DownloadedTracksStore\n"
            "import com.vztechcore.vztune.data.ytmusic.YTMusicRepository\n"
            "import com.vztechcore.vztune.ui.components.feedback.VzInfoAction\n"
            "import com.vztechcore.vztune.ui.components.feedback.VzInfoCenter\n"
        ),
        "imports",
        rel,
    )
    content = replace_once(
        content,
        "import kotlinx.coroutines.flow.stateIn\n",
        (
            "import kotlinx.coroutines.flow.stateIn\n"
            "import kotlinx.coroutines.launch\n"
        ),
        "launch import",
        rel,
    )
    content = replace_once(
        content,
        "    downloadedTracksStore: DownloadedTracksStore,\n) : ViewModel() {",
        (
            "    downloadedTracksStore: DownloadedTracksStore,\n"
            "    ytMusicRepository: YTMusicRepository,\n"
            ") : ViewModel() {"
        ),
        "constructor injection",
        rel,
    )
    content = replace_once(
        content,
        "    val downloadedKeys: StateFlow<Set<String>> = downloadedTracksStore.downloadedKeys\n"
        "        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())\n}",
        "    val downloadedKeys: StateFlow<Set<String>> = downloadedTracksStore.downloadedKeys\n"
        "        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())\n\n"
        "    init {\n"
        "        viewModelScope.launch {\n"
        "            ytMusicRepository.errorEvents.collect { event ->\n"
        "                VzInfoCenter.showError(\n"
        "                    channel = VzInfoCenter.GLOBAL,\n"
        "                    text = event.userMessage,\n"
        "                    action = VzInfoAction.YTMUSIC,\n"
        "                    errorCode = event.httpCode,\n"
        "                    detailsLog = event.logText,\n"
        "                )\n"
        "            }\n"
        "        }\n"
        "    }\n}",
        "errorEvents collector",
        rel,
    )
    write_text(rel, content)
    return "UPDATED"


def main() -> int:
    steps = [
        ("Innertube.kt", patch_innertube),
        ("AuthenticatedInnerTube.kt", patch_authenticated_innertube),
        ("YTMusicCaches.kt", patch_ytmusic_caches),
        ("YTMusicRepository.kt", patch_ytmusic_repository),
        ("VzInfoBar.kt", patch_vz_info_bar),
        ("VzInfoBarContent.kt", patch_vz_info_bar_content),
        ("MainViewModel.kt", patch_main_viewmodel),
    ]

    print("Applying VzTune YT Music stability & diagnostic log patches...")
    for name, fn in steps:
        try:
            status = fn()
            print(f"  [{status}] {name}")
        except Exception as exc:
            print(f"  [ERROR] {name}: {exc}", file=sys.stderr)
            return 1

    print("Done. All 7 files processed cleanly.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())