// Copyright (C) 2026 VzTechCore
// Login por WebView + cookies, estilo SimpMusic.
// SEM OAuth, SEM Google Cloud, SEM botao "Autorizar YouTube", SEM codigo 8.
// O usuario digita email/senha NA PAGINA DO GOOGLE, dentro do WebView.
// O app nunca ve a senha. Ele so salva os cookies que o Google deixa.
// Depois usa esses cookies no InnerTube com SAPISIDHASH para like / inscrever.
package com.vztechcore.vztune.ui.components.auth

import com.vztechcore.vztune.data.auth.AccountCacheStore
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.data.auth.AccountRepository

import android.content.Context
import com.vztechcore.vztune.ui.components.notifications.InfoCenter
import com.vztechcore.vztune.ui.components.notifications.actionForType
import com.vztechcore.vztune.ui.components.notifications.extractHttpCode
import android.webkit.CookieManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object Auth {
    // Mantido so para compatibilidade. Nao e mais usado. Nao apagar:
    // algum codigo antigo pode referenciar Auth.SCOPE e quebraria sem ele.
    internal const val SCOPE = "https://www.googleapis.com/auth/youtube.force-ssl"

    private const val PREFS = "vztune_web_auth"
    private const val KEY_COOKIE = "cookie_header"
    private const val KEY_CHANNEL = "channel_name"
    private const val KEY_CHANNEL_ID = "channel_id"
    private const val KEY_AVATAR = "channel_avatar"
    private const val KEY_BANNER = "channel_banner"
    private const val WEB_API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    private const val WEB_CLIENT_VERSION = "2.20261120.00.00"
    private const val WEB_ORIGIN = "https://www.youtube.com"

    // InnerTube WEB_REMIX, mesmos valores do InnerTube.kt do projeto.
    private const val YT_API_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
    private const val WEB_REMIX_VERSION = "1.20261120.01.00"
    private const val WEB_REMIX_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val ORIGIN = "https://music.youtube.com"

    @Volatile private var generation = 0
    internal val accountRevision get() = generation
    internal var channelAvatarUrl by mutableStateOf<String?>(null)
        private set
    internal var channelBannerUrl by mutableStateOf<String?>(null)
        private set
    var channelId by mutableStateOf<String?>(null)
        private set
    internal val shortChannels = mutableStateMapOf<String, String>()
    private var pending by mutableStateOf(false)

    // Sessao atual por cookies. Null = deslogado.
    private var session by mutableStateOf<CookieSession?>(null)

    var channelName by mutableStateOf<String?>(null)
        private set

    val isLoggedIn get() = session != null
    val hasYouTubeAccount get() = isLoggedIn

    internal var action by mutableStateOf<Action?>(null)
        private set
    internal val liked = mutableStateMapOf<String, Boolean>()
    internal val subscriptions = mutableStateMapOf<String, Boolean>()

    // Helpers para as telas NAO fazerem `map[id] == true` direto.
    // O padrao `?.let { map[it] } == true` estava gerando:
    // "Operator '==' cannot be applied to 'MatchGroup?' and 'Boolean'" no Kotlin 2.0.21.
    // Com `?: false` devolve Boolean nao-nulo, sem `== true` em Boolean?.
    fun isLiked(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        return liked[id] ?: false
    }

    fun isSubscribed(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        return subscriptions[id] ?: false
    }

    internal fun sessionForRepository(): Pair<String, String>? {
        val s = session ?: return null
        return s.cookieHeader to s.sapisid
    }

/**
     * Exposto SO pro AccountRepository (mesmo modulo).
     * Devolve (cookieHeader, sapisid) da sessao atual, ou null se deslogado.
     * O repositorio usa isso pra fazer InnerTube logado. Nada de senha aqui.
     */
internal data class Action(val type: String, val id: String, val text: String? = null, val parentId: String? = null, val like: Boolean? = null)
    private data class CookieSession(val cookieHeader: String, val sapisid: String)

    // ================= COOKIES =================

    fun parseCookies(header: String?): Map<String, String> {
        if (header.isNullOrBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        for (part in header.split(";")) {
            val t = part.trim()
            if (t.isEmpty()) continue
            val eq = t.indexOf('=')
            if (eq <= 0) continue
            val k = t.substring(0, eq).trim()
            val v = t.substring(eq + 1).trim()
            if (k.isNotEmpty()) out[k] = v
        }
        return out
    }

    fun mergeCookieHeaders(music: String?, youtube: String?): String {
        val merged = linkedMapOf<String, String>()
        merged.putAll(parseCookies(music))
        // youtube por cima: se o mesmo nome existir nos dois, vale o do youtube.com
        merged.putAll(parseCookies(youtube))
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun sapisidFromHeader(header: String): String? {
        val m = parseCookies(header)
        // Ordem certa: __Secure-3PAPISID e o usado pelo SAPISIDHASH no InnerTube.
        return m["__Secure-3PAPISID"] ?: m["SAPISID"] ?: m["__Secure-1PAPISID"]
    }

    /**
     * Cookie valido = tem SAPISID (alguma variante) + tem sinal de login.
     * So aceita login quando os DOIS aparecem. Isso evita salvar cookie
     * de visitante anonimo e achar que logou.
     */
    fun isValidCookieHeader(header: String?): Boolean {
        if (header.isNullOrBlank()) return false
        val m = parseCookies(header)
        val hasSapisid = m.containsKey("__Secure-3PAPISID") ||
            m.containsKey("SAPISID") ||
            m.containsKey("__Secure-1PAPISID")
        val hasLogin = m.containsKey("LOGIN_INFO") ||
            m.containsKey("SID") ||
            m.containsKey("HSID") ||
            m.containsKey("SSID")
        return hasSapisid && hasLogin
    }

    private fun restoreCookiesToWebView(cookieHeader: String) {
        try {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            for ((k, v) in parseCookies(cookieHeader)) {
                val c = "$k=$v; Domain=.youtube.com; Path=/"
                cm.setCookie("https://music.youtube.com", c)
                cm.setCookie("https://www.youtube.com", c)
            }
            cm.flush()
        } catch (_: Exception) {
            // Restaurar cookie nao pode quebrar a abertura do app.
        }
    }

    fun init(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val saved = prefs.getString(KEY_COOKIE, null).orEmpty()
            if (saved.isBlank()) return
            val sapisid = sapisidFromHeader(saved) ?: return
            if (!isValidCookieHeader(saved)) return
            session = CookieSession(saved, sapisid)
            channelName = prefs.getString(KEY_CHANNEL, null) ?: "Conta conectada"
            channelId = prefs.getString(KEY_CHANNEL_ID, null)?.takeIf { it.isNotBlank() }
            channelAvatarUrl = prefs.getString(KEY_AVATAR, null)?.takeIf { it.isNotBlank() }
            channelBannerUrl = prefs.getString(KEY_BANNER, null)?.takeIf { it.isNotBlank() }
            restoreCookiesToWebView(saved)
        } catch (_: Exception) {
            // Sem sessao salva = continua deslogado, sem crash.
            session = null
            channelName = null
        }
    }

    /**
     * Chamado pelo WebView quando os cookies dos DOIS dominios estao prontos.
     * Retorna true se salvou. False = cookies invalidos, continua no WebView.
     */
    fun saveCookies(context: Context, musicCookie: String?, youtubeCookie: String?): Boolean {
        val merged = mergeCookieHeaders(musicCookie, youtubeCookie)
        if (!isValidCookieHeader(merged)) return false
        val sapisid = sapisidFromHeader(merged) ?: return false
        generation++
        channelAvatarUrl = null
        channelBannerUrl = null
        channelId = null
        shortChannels.clear()
        liked.clear()
        subscriptions.clear()
        runCatching { AccountCacheStore.clear(context) }
        session = CookieSession(merged, sapisid)
        channelName = null
        AccountRepo.onSessionChanged()
        if (channelName.isNullOrBlank()) channelName = "Conta conectada"
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_COOKIE, merged)
                .putString(KEY_CHANNEL, channelName)
                .apply()
            restoreCookiesToWebView(merged)
        } catch (_: Exception) {
        }
        return true
    }

    fun logout(context: Context) {
        generation++
        channelAvatarUrl = null
        channelBannerUrl = null
        channelId = null
        shortChannels.clear()
        session = null
        channelName = null
        AccountRepo.onSessionChanged()
        liked.clear()
        subscriptions.clear()
        action = null
        runCatching { AccountCacheStore.clear(context) }
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (_: Exception) {
        }
        try {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        } catch (_: Exception) {
        }
    }

    // ================= SAPISIDHASH =================

    private fun sha1Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (b in bytes) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    private fun sapisidHash(sapisid: String, origin: String): String {
        val ts = System.currentTimeMillis() / 1000L
        return "${ts}_${sha1Hex("$ts $sapisid $origin")}"
    }

    internal fun authorizationHeader(cookieHeader: String, fallbackSapisid: String, origin: String): String {
        val cookies = parseCookies(cookieHeader)
        val ts = System.currentTimeMillis() / 1000L
        val parts = mutableListOf<String>()
        val primary = cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"] ?: cookies["__Secure-1PAPISID"] ?: fallbackSapisid
        parts.add("SAPISIDHASH ${ts}_${sha1Hex("$ts $primary $origin")}")
        cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let {
            parts.add("SAPISID1PHASH ${ts}_${sha1Hex("$ts $it $origin")}")
        }
        cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let {
            parts.add("SAPISID3PHASH ${ts}_${sha1Hex("$ts $it $origin")}")
        }
        return parts.joinToString(" ")
    }

    // ================= INNERTUBE COM COOKIES =================

    private fun buildBody(): JSONObject = JSONObject().apply {
        put("context", JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", "pt-BR")
                put("gl", "BR")
            })
        })
    }

    private suspend fun postInnerTube(endpoint: String, sess: CookieSession, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val url = URL("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false&key=$YT_API_KEY")
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.doOutput = true
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
                conn.setRequestProperty("User-Agent", WEB_REMIX_UA)
                conn.setRequestProperty("X-Goog-Api-Format-Version", "2")
                conn.setRequestProperty("X-YouTube-Client-Name", "67")
                conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
                conn.setRequestProperty("X-Origin", ORIGIN)
                conn.setRequestProperty("Origin", ORIGIN)
                conn.setRequestProperty("Referer", "https://music.youtube.com/")
                conn.setRequestProperty("Cookie", sess.cookieHeader)
                conn.setRequestProperty("Authorization", authorizationHeader(sess.cookieHeader, sess.sapisid, ORIGIN))
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
                val code = conn.responseCode
                val text = try {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } catch (_: Exception) {
                    try {
                        conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    } catch (_: Exception) {
                        ""
                    }
                }
                if (code !in 200..299) throw ApiFailure(
                    code,
                    when (code) {
                        401 -> "Sessão expirada. Conecte sua conta novamente."
                        403 -> "Acesso negado. A conta pode não ter permissão para essa ação."
                        404 -> "O YouTube não encontrou este vídeo ou canal."
                        else -> "O YouTube não confirmou a ação (HTTP $code)."
                    }
                )
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } finally {
                conn.disconnect()
            }
        }

    private fun findAccountName(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                // account_menu -> header -> accountName.simpleText
                val acc = node.optJSONObject("accountName")
                if (acc != null) {
                    val s = acc.optString("simpleText").takeIf { it.isNotBlank() }
                    if (s != null) return s
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findAccountName(node.opt(keys.next()))
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findAccountName(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun normalizeYouTubeImageUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val normalized = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
        return try {
            val uri = android.net.Uri.parse(normalized)
            val host = uri.host.orEmpty().lowercase()
            val allowedHost = host.endsWith("googleusercontent.com") ||
                host.endsWith("ggpht.com") ||
                host.endsWith("ytimg.com")
            if (uri.scheme == "https" && allowedHost) normalized else null
        } catch (_: Exception) {
            null
        }
    }

    private fun pickLargestThumbnail(array: JSONArray?): String? {
        if (array == null) return null
        for (j in array.length() - 1 downTo 0) {
            val url = normalizeYouTubeImageUrl(array.optJSONObject(j)?.optString("url"))
            if (url != null) return url
        }
        return null
    }

    private fun findOwnChannelId(node: Any?): String? {
        val ucRegex = Regex("^UC[A-Za-z0-9_-]{22}$")
        when (node) {
            is JSONObject -> {
                val browse = node.optJSONObject("browseEndpoint")
                if (browse != null) {
                    val bid = browse.optString("browseId")
                    if (ucRegex.matches(bid)) return bid
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findOwnChannelId(node.opt(keys.next()))
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findOwnChannelId(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun buildWebBody(): JSONObject = JSONObject().apply {
        put("context", JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", "WEB")
                put("clientVersion", WEB_CLIENT_VERSION)
                put("hl", "pt-BR")
                put("gl", "BR")
            })
        })
    }

    private suspend fun postWebInnerTube(endpoint: String, sess: CookieSession, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val url = URL("$WEB_ORIGIN/youtubei/v1/$endpoint?prettyPrint=false&key=$WEB_API_KEY")
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.doOutput = true
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
                conn.setRequestProperty("User-Agent", WEB_REMIX_UA)
                conn.setRequestProperty("X-Goog-Api-Format-Version", "2")
                conn.setRequestProperty("X-YouTube-Client-Name", "1")
                conn.setRequestProperty("X-YouTube-Client-Version", WEB_CLIENT_VERSION)
                conn.setRequestProperty("X-Origin", WEB_ORIGIN)
                conn.setRequestProperty("Origin", WEB_ORIGIN)
                conn.setRequestProperty("Referer", "$WEB_ORIGIN/")
                conn.setRequestProperty("Cookie", sess.cookieHeader)
                val cookies = parseCookies(sess.cookieHeader)
                val ts = System.currentTimeMillis() / 1000L
                val primary = cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"] ?: cookies["__Secure-1PAPISID"] ?: sess.sapisid
                val authParts = mutableListOf("SAPISIDHASH ${ts}_${sha1Hex("$ts $primary $WEB_ORIGIN")}")
                cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let {
                    authParts.add("SAPISID1PHASH ${ts}_${sha1Hex("$ts $it $WEB_ORIGIN")}")
                }
                cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let {
                    authParts.add("SAPISID3PHASH ${ts}_${sha1Hex("$ts $it $WEB_ORIGIN")}")
                }
                conn.setRequestProperty("Authorization", authParts.joinToString(" "))
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
                val code = conn.responseCode
                val text = try {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } catch (_: Exception) {
                    try {
                        conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    } catch (_: Exception) {
                        ""
                    }
                }
                android.util.Log.d("VzAuth", "$endpoint (WEB) HTTP=$code len=${text.length} sample=${text.take(300)}")
                if (code in 200..299) com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.ok("Auth", "$endpoint (WEB) HTTP=$code len=${text.length}")
                else com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.error("Auth", "$endpoint (WEB) HTTP=$code ${text.take(180)}")
                if (code !in 200..299) throw ApiFailure(code, "WEB $endpoint HTTP $code")
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } finally {
                conn.disconnect()
            }
        }

    /**
     * Fluxo em 2 passos (estilo SimpMusic / NewPipeExtractor):
     * 1) account/account_menu (WEB, fallback WEB_REMIX) -> nome, avatar e channelId (UC...)
     * 2) browse(UC...) (WEB) -> banner (pageHeaderViewModel ou c4TabbedHeaderRenderer) e avatar
     */
    internal suspend fun refreshAccountName(context: Context) {
        val sess = session ?: return
        try {
            val menuRes = runCatching { postWebInnerTube("account/account_menu", sess, buildWebBody()) }
                .onFailure { android.util.Log.w("VzAuth", "account_menu WEB falhou: ${it.message}") }
                .getOrNull()
                ?: postInnerTube("account/account_menu", sess, buildBody())
            if (session !== sess) return

            var foundAvatar: String? = null
            val actions = menuRes.optJSONArray("actions")
            if (actions != null) for (i in 0 until actions.length()) {
                val header = actions.optJSONObject(i)?.optJSONObject("openPopupAction")
                    ?.optJSONObject("popup")?.optJSONObject("multiPageMenuRenderer")
                    ?.optJSONObject("header")?.optJSONObject("activeAccountHeaderRenderer") ?: continue
                foundAvatar = pickLargestThumbnail(header.optJSONObject("accountPhoto")?.optJSONArray("thumbnails"))
                if (foundAvatar != null) break
            }
            val foundName = findAccountName(menuRes)
            val foundChannelId = findOwnChannelId(menuRes)
            android.util.Log.d("VzAuth", "menu parsed: name=$foundName channelId=$foundChannelId avatar=${foundAvatar != null}")
            com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.info("Auth", "menu: name=$foundName id=$foundChannelId avatar=${foundAvatar != null}")

            var foundBanner: String? = null
            if (!foundChannelId.isNullOrBlank()) {
                val browseBody = buildWebBody().apply { put("browseId", foundChannelId) }
                val channelRes = runCatching { postWebInnerTube("browse", sess, browseBody) }
                    .onFailure { android.util.Log.w("VzAuth", "browse($foundChannelId) falhou: ${it.message}") }
                    .getOrNull()
                if (session !== sess) return
                val header = channelRes?.optJSONObject("header")
                if (header != null) {
                    val pageVm = header.optJSONObject("pageHeaderRenderer")
                        ?.optJSONObject("content")?.optJSONObject("pageHeaderViewModel")
                    if (pageVm != null) {
                        val bannerSources = pageVm.optJSONObject("banner")
                            ?.optJSONObject("imageBannerViewModel")
                            ?.optJSONObject("image")?.optJSONArray("sources")
                        foundBanner = pickLargestThumbnail(bannerSources)
                        if (foundAvatar == null) {
                            val avatarSources = pageVm.optJSONObject("image")
                                ?.optJSONObject("decoratedAvatarViewModel")
                                ?.optJSONObject("avatar")?.optJSONObject("avatarViewModel")
                                ?.optJSONObject("image")?.optJSONArray("sources")
                            foundAvatar = pickLargestThumbnail(avatarSources)
                        }
                    }
                    val c4 = header.optJSONObject("c4TabbedHeaderRenderer")
                    if (c4 != null) {
                        if (foundBanner == null) {
                            foundBanner = pickLargestThumbnail(c4.optJSONObject("banner")?.optJSONArray("thumbnails"))
                        }
                        if (foundAvatar == null) {
                            foundAvatar = pickLargestThumbnail(c4.optJSONObject("avatar")?.optJSONArray("thumbnails"))
                        }
                    }
                }
                android.util.Log.d("VzAuth", "channel parsed: banner=${foundBanner != null} avatar=${foundAvatar != null}")
                val lvl = if (foundBanner != null) com.vztechcore.vztune.ui.screens.debuglog.DebugLevel.SUCCESS else com.vztechcore.vztune.ui.screens.debuglog.DebugLevel.WARN
                if (lvl == com.vztechcore.vztune.ui.screens.debuglog.DebugLevel.SUCCESS) {
                    com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.ok("Banner", "ENCONTRADO: ${foundBanner?.take(90)}")
                } else {
                    val headerKeys = header?.keys()?.asSequence()?.toList()?.joinToString(",") ?: "header=null"
                    com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.warn("Banner", "banner=null | headerKeys=[$headerKeys]")
                }
            }

            if (!foundName.isNullOrBlank()) channelName = foundName
            if (!foundChannelId.isNullOrBlank()) channelId = foundChannelId
            if (!foundAvatar.isNullOrBlank()) channelAvatarUrl = foundAvatar
            if (!foundBanner.isNullOrBlank()) channelBannerUrl = foundBanner

            try {
                val ed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                if (!foundName.isNullOrBlank()) ed.putString(KEY_CHANNEL, foundName)
                if (!foundChannelId.isNullOrBlank()) ed.putString(KEY_CHANNEL_ID, foundChannelId)
                if (!foundAvatar.isNullOrBlank()) ed.putString(KEY_AVATAR, foundAvatar)
                if (!foundBanner.isNullOrBlank()) ed.putString(KEY_BANNER, foundBanner)
                ed.apply()
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            android.util.Log.e("VzAuth", "refreshAccountName falhou: ${e.javaClass.simpleName}: ${e.message}")
            com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.error("Auth", "refreshAccountName: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private suspend fun resolveChannelId(sess: CookieSession, videoId: String): String {
        val body = buildBody().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val res = postInnerTube("player", sess, body)
        val ch = res.optJSONObject("videoDetails")?.optString("channelId").orEmpty()
        if (ch.isBlank()) throw ApiFailure(404, "Não foi possível encontrar o canal deste vídeo.")
        return ch
    }

    private suspend fun innerTubeLike(sess: CookieSession, videoId: String, params: String): Boolean {
        val body = buildBody().apply {
            put("target", JSONObject().put("videoId", videoId))
            put("params", params)
        }
        postInnerTube("like/like", sess, body)
        return true
    }

    private suspend fun innerTubeSubscribe(sess: CookieSession, channelId: String): Boolean {
        val body = buildBody().apply {
            put("channelIds", JSONArray().put(channelId))
            put("params", "EgIIAQ")
        }
        postInnerTube("subscription/subscribe", sess, body)
        return true
    }

    private suspend fun innerTubeUnsubscribe(sess: CookieSession, channelId: String): Boolean {
        val body = buildBody().apply {
            put("channelIds", JSONArray().put(channelId))
            put("params", "EgIIAg")
        }
        postInnerTube("subscription/unsubscribe", sess, body)
        return true
    }

    // Comentario / resposta / curtir comentario - mesmos endpoints do
    // YouTubeActionsRepository (comprovados), mas usando a sessao UNICA do Auth.
    private suspend fun innerTubeComment(sess: CookieSession, videoId: String, text: String): Boolean {
        val body = buildBody().apply {
            put("createCommentParams", JSONObject().apply {
                put("videoId", videoId)
                put("commentText", text)
            })
        }
        postInnerTube("comment/create_comment", sess, body)
        return true
    }

    private suspend fun innerTubeReply(sess: CookieSession, videoId: String, parentId: String, text: String): Boolean {
        val body = buildBody().apply {
            put("createCommentReplyParams", JSONObject().apply {
                put("videoId", videoId)
                put("commentText", text)
                put("parentCommentId", parentId)
            })
        }
        postInnerTube("comment/create_comment_reply", sess, body)
        return true
    }

    private suspend fun innerTubeLikeComment(sess: CookieSession, commentId: String, like: Boolean): Boolean {
        val body = buildBody().apply {
            put("target", JSONObject().put("commentId", commentId))
            put("action", if (like) "LIKE" else "UNDO_LIKE")
        }
        postInnerTube("comment/perform_comment_action", sess, body)
        return true
    }

    // ================= ACOES =================

    fun openLike(video: String?) {
        if (!pending && !video.isNullOrBlank()) action = Action("like", video)
    }

    fun openSubscribe(channel: String) {
        if (!pending) action = Action("sub", channel)
    }

    fun openSubscribeFromVideo(video: String?) {
        if (!pending && !video.isNullOrBlank()) action = Action("subVideo", video)
    }

    internal fun dismiss() {
        if (!pending) action = null
    }

    internal suspend fun perform(target: Action, context: Context): String {
        val sess = session ?: error("Conecte sua conta primeiro.")
        check(!pending) { "Aguarde a ação em andamento." }
        pending = true
        val current = generation
        fun sameSession() {
            check(current == generation) { "A conexão mudou. Atualize a tela." }
        }
        try {
            if (target.type == "like") {
                val wasLiked = isLiked(target.id)
                // CgIIAQ = curtir, CgIIAA = remover curtida (indiferente)
                val params = if (wasLiked) "CgIIAA" else "CgIIAQ"
                innerTubeLike(sess, target.id, params)
                sameSession()
                liked[target.id] = !wasLiked
                runCatching { AccountCacheStore.saveActions(context, liked, subscriptions, channelName) }
                return if (wasLiked) "Curtida removida no YouTube." else "Curtida registrada no YouTube."
            }
            if (target.type == "comment" || target.type == "reply") {
                val text = target.text?.trim().orEmpty()
                require(text.isNotEmpty()) { "Escreva o comentário antes de enviar." }
                if (target.type == "comment") {
                    innerTubeComment(sess, target.id, text)
                } else {
                    val parent = target.parentId?.takeIf { it.isNotBlank() }
                        ?: error("Não foi possível identificar o comentário para responder.")
                    innerTubeReply(sess, target.id, parent, text)
                }
                sameSession()
                return "Comentário publicado no YouTube."
            }
            if (target.type == "commentLike") {
                innerTubeLikeComment(sess, target.id, target.like ?: true)
                sameSession()
                return if (target.like == false) "Curtida do comentário removida." else "Comentário curtido."
            }
            val channel = if (target.type == "subVideo") {
                resolveChannelId(sess, target.id)
            } else {
                target.id
            }
            require(Regex("UC[A-Za-z0-9_-]{22}").matches(channel)) { "Este item não tem um canal do YouTube válido." }
            val wasSub = isSubscribed(channel) || isSubscribed(target.id)
            if (wasSub) {
                innerTubeUnsubscribe(sess, channel)
            } else {
                innerTubeSubscribe(sess, channel)
            }
            sameSession()
            subscriptions[channel] = !wasSub
            subscriptions[target.id] = !wasSub
            runCatching { AccountCacheStore.saveActions(context, liked, subscriptions, channelName) }
            return if (!wasSub) "Inscrição confirmada no YouTube." else "Inscrição removida no YouTube."
        } catch (e: ApiFailure) {
            if (e.status == 401 && current == generation) {
                val before = action
                logout(context)
                action = before
            }
            throw e
        } finally {
            pending = false
        }
    }
}

private class ApiFailure(val status: Int, message: String) : IllegalStateException(message)

@Composable
fun YouTubeActions() {
    // SEM CONFIRMACAO: tocar em curtir / inscrever executa na hora.
    // Sem login -> abre o explicador de login. Erro -> so avisa, com "Fechar".
    val target = Auth.action ?: return
    val context = LocalContext.current
    var showLogin by remember(target) { mutableStateOf(false) }
    var running by remember(target) { mutableStateOf(false) }
    if (showLogin) {
        LoginExplainerSheet { showLogin = false; Auth.dismiss() }
        return
    }
    if (!Auth.isLoggedIn) {
        LaunchedEffect(target) { showLogin = true }
        return
    }
    LaunchedEffect(target) {
        running = true
        try {
            val msg = Auth.perform(target, context)
            running = false
            Auth.dismiss()
            // Deu certo -> barra verde. Erro -> barra vermelha com o (!) dos motivos.
            InfoCenter.showSuccess(InfoCenter.GLOBAL, msg, actionForType(target.type))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            running = false
            val text = e.message ?: "Não foi possível concluir. Tente de novo."
            Auth.dismiss()
            InfoCenter.showError(InfoCenter.GLOBAL, text, actionForType(target.type), extractHttpCode(text))
        }
    }
    if (running) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Aguarde…") },
            text = { Text("Enviando para o YouTube…") },
            confirmButton = {}
        )
    }
}
