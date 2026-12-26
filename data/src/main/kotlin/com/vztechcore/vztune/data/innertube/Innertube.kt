/*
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
    val serverDetail: String? = null,
) : IOException(message, cause)

object InnerTube {

    private const val API = "https://music.youtube.com/youtubei/v1"
    private const val MAX_RETRIES = 1
    private const val RETRY_BACKOFF_MS = 400L
    private const val RATE_LIMIT_BASE_COOLDOWN_MS = 15_000L
    private const val RATE_LIMIT_MAX_COOLDOWN_MS = 60_000L
    private const val RATE_LIMIT_WAVE_WINDOW_MS = 3_000L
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

    @Volatile
    private var lastBlockedHttpCode: Int = 0

    @Volatile
    private var lastBlockRegisteredMs: Long = 0L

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
            val rawBody = runCatching { response.body?.string() }.getOrNull()
            val serverDetail = extractErrorSummary(rawBody)
            val mapped = classifyHttpCode(endpoint, code, serverDetail)
            if (code == 429 || code == 403) registerRateLimit(code)
            val label = if (isBotBlock(serverDetail)) "BOT_BLOCK" else mapped.kind.name
            val note = if (!serverDetail.isNullOrBlank()) "$label | $serverDetail" else label
            recordDiagnostic(endpoint, "HTTP $code", elapsedMs, note)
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
        val code = if (lastBlockedHttpCode == 403) 403 else 429
        val kind = if (code == 403) InnerTubeErrorKind.FORBIDDEN else InnerTubeErrorKind.RATE_LIMIT
        recordDiagnostic(endpoint, "COOLDOWN $code", 0L, "${seconds}s left")
        return InnerTubeException(
            kind = kind,
            httpCode = code,
            endpoint = endpoint,
            message = "InnerTube HTTP $code (cooldown ${seconds}s)",
        )
    }

    private fun isBotBlock(serverDetail: String?): Boolean {
        if (serverDetail.isNullOrBlank()) return false
        val lower = serverDetail.lowercase(Locale.US)
        return lower.contains("we're sorry") ||
            lower.contains("automated queries") ||
            lower.contains("unusual traffic") ||
            lower.contains("sorry...")
    }

    private fun registerRateLimit(code: Int) {
        val now = System.currentTimeMillis()
        val isNewWave = now >= rateLimitUntilMs || (now - lastBlockRegisteredMs) >= RATE_LIMIT_WAVE_WINDOW_MS
        val count = if (isNewWave) consecutiveRateLimits + 1 else consecutiveRateLimits.coerceAtLeast(1)
        consecutiveRateLimits = count
        lastBlockedHttpCode = code
        lastBlockRegisteredMs = now
        val cooldown = minOf(RATE_LIMIT_MAX_COOLDOWN_MS, RATE_LIMIT_BASE_COOLDOWN_MS * count)
        rateLimitUntilMs = now + cooldown
    }

    private fun resetRateLimit() {
        if (consecutiveRateLimits != 0 || rateLimitUntilMs != 0L || lastBlockedHttpCode != 0 || lastBlockRegisteredMs != 0L) {
            consecutiveRateLimits = 0
            rateLimitUntilMs = 0L
            lastBlockedHttpCode = 0
            lastBlockRegisteredMs = 0L
        }
    }

    private fun classifyHttpCode(endpoint: String, code: Int, serverDetail: String? = null): InnerTubeException {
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
            serverDetail = serverDetail,
        )
    }

    private fun extractErrorSummary(rawBody: String?): String? {
        val body = rawBody?.trim().orEmpty()
        if (body.isEmpty()) return null
        val parsed = runCatching {
            val json = JSONObject(body)
            val err = json.optJSONObject("error") ?: return@runCatching null
            val status = err.optString("status").trim().takeIf { it.isNotEmpty() }
            val message = err.optString("message").replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }
            val reason = err.optJSONArray("errors")
                ?.optJSONObject(0)
                ?.optString("reason")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            listOfNotNull(
                status?.let { "status=$it" },
                reason?.let { "reason=$it" },
                message?.let { "msg=${it.take(140)}" },
            ).joinToString(", ").takeIf { it.isNotEmpty() }
        }.getOrNull()
        if (parsed != null) return parsed
        // Plain text or HTML error response: keep a single sanitized short line.
        val compact = body
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return compact.takeIf { it.isNotEmpty() }?.take(160)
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
            val blockedCode = if (lastBlockedHttpCode != 0) lastBlockedHttpCode else 429
            sb.appendLine("cooldown=${(remainingMs + 999L) / 1000L}s (hits=$consecutiveRateLimits, http=$blockedCode)")
        }
        if (lastError != null) {
            sb.appendLine("lastError=${lastError.kind.name} code=${lastError.httpCode ?: "-"} ep=${lastError.endpoint}")
            sb.appendLine("detail=${lastError.message}")
            if (!lastError.serverDetail.isNullOrBlank()) {
                sb.appendLine("server=${lastError.serverDetail}")
            }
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
