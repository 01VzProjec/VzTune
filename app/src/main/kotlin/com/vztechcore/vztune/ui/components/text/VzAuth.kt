// Copyright (C) 2026 VzTechCore
// Login por WebView + cookies, estilo SimpMusic.
// SEM OAuth, SEM Google Cloud, SEM botao "Autorizar YouTube", SEM codigo 8.
// O usuario digita email/senha NA PAGINA DO GOOGLE, dentro do WebView.
// O app nunca ve a senha. Ele so salva os cookies que o Google deixa.
// Depois usa esses cookies no InnerTube com SAPISIDHASH para like / inscrever.
package com.vztechcore.vztune.ui.components.text

import android.content.Context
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

object VzAuth {
    // Mantido so para compatibilidade. Nao e mais usado. Nao apagar:
    // algum codigo antigo pode referenciar VzAuth.SCOPE e quebraria sem ele.
    internal const val SCOPE = "https://www.googleapis.com/auth/youtube.force-ssl"

    private const val PREFS = "vztune_web_auth"
    private const val KEY_COOKIE = "cookie_header"
    private const val KEY_CHANNEL = "channel_name"

    // InnerTube WEB_REMIX, mesmos valores do InnerTube.kt do projeto.
    private const val YT_API_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
    private const val WEB_REMIX_VERSION = "1.20250616.01.00"
    private const val WEB_REMIX_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/74.0.3729.157 Safari/537.36"
    private const val ORIGIN = "https://music.youtube.com"

    private var generation = 0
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
    internal fun sessionForRepository(): Pair<String, String>? {
        val s = session ?: return null
        return s.cookieHeader to s.sapisid
    }
    internal data class Action(val type: String, val id: String)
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
        liked.clear()
        subscriptions.clear()
        runCatching { AccountCacheStore.clear(context) }
        runCatching { com.vztechcore.vztune.ui.components.text.AccountRepo.onSessionChanged() }
        session = CookieSession(merged, sapisid)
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
        session = null
        channelName = null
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
                conn.setRequestProperty("X-Goog-Api-Format-Version", "1")
                conn.setRequestProperty("X-YouTube-Client-Name", "WEB_REMIX")
                conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
                conn.setRequestProperty("X-Origin", ORIGIN)
                conn.setRequestProperty("x-origin", ORIGIN)
                conn.setRequestProperty("Origin", ORIGIN)
                conn.setRequestProperty("Referer", "https://music.youtube.com/")
                conn.setRequestProperty("Cookie", sess.cookieHeader)
                conn.setRequestProperty("Authorization", "SAPISIDHASH ${sapisidHash(sess.sapisid, ORIGIN)}")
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

    /**
     * Melhor esforco: tenta descobrir o nome do canal. Se falhar, mantem
     * "Conta conectada" e NAO derruba o login. Login nao depende disso.
     */
    internal suspend fun refreshAccountName(context: Context) {
        val sess = session ?: return
        try {
            val res = postInnerTube("account/account_menu", sess, buildBody())
            val name = findAccountName(res)
            if (!name.isNullOrBlank()) {
                channelName = name
                try {
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(KEY_CHANNEL, name)
                        .apply()
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
            // Ignora: nome e so cosmetico.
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
fun VzYouTubeActions() {
    val target = VzAuth.action ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember(target) { mutableStateOf(false) }
    var message by remember(target) { mutableStateOf<String?>(null) }
    var success by remember(target) { mutableStateOf(false) }
    var login by remember(target) { mutableStateOf(false) }
    if (login) {
        VzLoginExplainerSheet { login = false }
        return
    }
    AlertDialog(
        onDismissRequest = { if (!loading) VzAuth.dismiss() },
        title = { Text(if (target.type == "like") "Curtida no YouTube" else "Inscrição no YouTube") },
        text = {
            Text(
                message ?: if (target.type == "like") {
                    "Se já curtiu este Short, a curtida será removida. Caso contrário, será adicionada no seu canal."
                } else {
                    "Se já está inscrito neste canal, a inscrição será removida. Caso contrário, será adicionada."
                }
            )
        },
        dismissButton = {
            Row {
                if (VzAuth.isLoggedIn) TextButton(enabled = !loading, onClick = { login = true }) { Text("Conta") }
                TextButton(enabled = !loading, onClick = { VzAuth.dismiss() }) { Text("Fechar") }
            }
        },
        confirmButton = {
            if (!success) TextButton(
                enabled = !loading,
                onClick = {
                    if (!VzAuth.isLoggedIn) {
                        login = true
                        return@TextButton
                    }
                    loading = true
                    message = null
                    scope.launch {
                        try {
                            message = VzAuth.perform(target, context)
                            success = true
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ApiFailure) {
                            message = e.message
                        } catch (_: Exception) {
                            message = "Não foi possível confirmar a alteração. Confira a conexão ou o canal."
                        } finally {
                            loading = false
                        }
                    }
                }
            ) { Text(if (loading) "Aguarde…" else if (VzAuth.isLoggedIn) "Confirmar" else "Conectar conta") }
        }
    )
}
