// Copyright (C) 2026 VzTechCore - Vtzin x
// Authenticated InnerTube client. Same API keys the project already
// uses for anonymous InnerTube calls, now with Cookie +
// SAPISIDHASH headers from the signed-in account.
package com.vztechcore.vztune.data.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class AuthExpiredException(message: String = "Sessao expirada. Entre de novo.") : Exception(message)

class InnerTubeAuthException(val code: Int, message: String) : Exception(message)

@Singleton
class AuthenticatedInnerTube @Inject constructor() {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    /**
     * POST https://www.youtube.com/youtubei/v1/<endpoint>?key=<apiKey>
     * [buildBody] receives the base body (already with context) and
     * adds endpoint-specific fields. Returns the raw JSON so every
     * caller can parse only what it needs.
     */
    suspend fun post(
        endpoint: String,
        account: YouTubeAccount,
        useMusic: Boolean = false,
        buildBody: (JSONObject) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        val origin = if (useMusic) MUSIC_ORIGIN else YOUTUBE_ORIGIN
        val base = if (useMusic) MUSIC_BASE else YOUTUBE_BASE
        val apiKey = if (useMusic) MUSIC_API_KEY else YOUTUBE_API_KEY

        val body = JSONObject()
        val context = JSONObject()
        val clientObj = JSONObject()
        clientObj.put("clientName", if (useMusic) "WEB_REMIX" else "WEB")
        clientObj.put("clientVersion", if (useMusic) MUSIC_CLIENT_VERSION else YOUTUBE_CLIENT_VERSION)
        clientObj.put("hl", "pt-BR")
        clientObj.put("gl", "BR")
        account.visitorData?.takeIf { it.isNotBlank() }?.let { clientObj.put("visitorData", it) }
        context.put("client", clientObj)
        account.authUser?.takeIf { it.isNotBlank() }?.let { context.put("authUser", it) }
        body.put("context", context)
        buildBody(body)

        val authHeader = SapisidHash.authorizationHeader(account.cookies, origin)
            ?: throw AuthExpiredException("Cookie incompleto: falta SAPISID.")
        val requestBuilder = Request.Builder()
            .url("$base/$endpoint?key=$apiKey&prettyPrint=false")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Accept-Language", "pt-BR,pt;q=0.9")
            .header("Cookie", account.cookieHeader())
            .header("Authorization", authHeader)
            .header("Origin", origin)
            .header("X-Origin", origin)
            .header("Referer", "$origin/")
            .header("User-Agent", USER_AGENT)
            .header("X-Goog-AuthUser", account.authUser ?: "0")
            .header("X-YouTube-Client-Name", if (useMusic) "67" else "1")
            .header("X-YouTube-Client-Version", if (useMusic) MUSIC_CLIENT_VERSION else YOUTUBE_CLIENT_VERSION)
            .header("X-Goog-Api-Format-Version", "2")
        account.pageId?.takeIf { it.isNotBlank() }?.let { requestBuilder.header("X-Goog-PageId", it) }
        val request = requestBuilder.build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.code == 401 || response.code == 403) {
                throw AuthExpiredException("YouTube recusou a sessao (HTTP ${response.code}). Entre de novo.")
            }
            if (!response.isSuccessful) {
                throw InnerTubeAuthException(response.code, "YouTube respondeu HTTP ${response.code} em $endpoint.")
            }
            val json = runCatching { JSONObject(text) }.getOrElse {
                throw InnerTubeAuthException(response.code, "Resposta invalida do YouTube em $endpoint.")
            }
            // InnerTube embeds auth errors inside a 200 body.
            val error = json.optJSONObject("error")
            if (error != null) {
                val status = error.optString("status", "")
                if (status == "UNAUTHENTICATED" || status == "PERMISSION_DENIED") {
                    throw AuthExpiredException("Sessao expirada ou sem permissao em $endpoint.")
                }
                throw InnerTubeAuthException(
                    error.optInt("code", 0),
                    error.optString("message", "Erro do YouTube em $endpoint."),
                )
            }
            json
        }
    }

    fun extractVisitorData(json: JSONObject): String? =
        json.optJSONObject("responseContext")?.optString("visitorData")?.takeIf { it.isNotBlank() }

    private companion object {
        const val YOUTUBE_ORIGIN = "https://www.youtube.com"
        const val MUSIC_ORIGIN = "https://music.youtube.com"
        const val YOUTUBE_BASE = "https://www.youtube.com/youtubei/v1"
        const val MUSIC_BASE = "https://music.youtube.com/youtubei/v1"
        const val YOUTUBE_API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
        const val MUSIC_API_KEY = "AIzaSyC9XL3ZjWddXya6Xo3L04U-9LQ9Q0bNwQ"
        const val YOUTUBE_CLIENT_VERSION = "2.20261120.00.00"
        const val MUSIC_CLIENT_VERSION = "1.20261120.01.00"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
