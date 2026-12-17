// Copyright (C) 2026 VzTechCore
// Implementacao por cookies (WebView + SAPISIDHASH), igual VzAuth.
// Nao usa OAuth, nao usa Google Cloud, nao usa botao "Autorizar YouTube".
// O cookie vem do VzAuth.sessionForRepository() - o app nunca ve a senha.
//
// Regras que esse arquivo cumpre:
// - Cache de 5 minutos: sync() sem force retorna AlreadyFresh se lastSync < 5 min.
// - Single-check fura os 5 minutos: checkChannel / checkVideo sempre tentam rede.
// - Nunca apaga cache em falha: se a rede cair ou o parse voltar vazio, mantem
//   o cache antigo e retorna NoConnection / null (UI mantem o estado antigo).
// - Escreve de volta nos mapas do VzAuth: VzAuth.isLiked / isSubscribed que as
//   telas ja usam passam a mostrar o valor real do YouTube sem mudar a UI.
// - Like / inscrever sao OTIMISTAS via VzAuth.perform, depois persiste.
package com.vztechcore.vztune.ui.components.text

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class CookieAccountRepository(
    private val appContext: Context,
    private val stateFlow: MutableStateFlow<AccountState>
) : AccountRepository {

    override val account: StateFlow<AccountState> = stateFlow.asStateFlow()

    private val syncMutex = Mutex()
    private val checkMutex = Mutex()

    // Ultima vez que cada id foi checado individualmente (single-check).
    // Evita refazer o mesmo check 10x se o usuario entrar e sair do canal.
    private val lastChannelCheck = mutableMapOf<String, Long>()
    private val lastVideoCheck = mutableMapOf<String, Long>()

    companion object {
        const val CACHE_TTL_MS = 5L * 60L * 1000L // 5 minutos
        const val SINGLE_CHECK_TTL_MS = 5L * 60L * 1000L // single-check tambem 5 min
        private const val YT_API_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
        private const val WEB_REMIX_VERSION = "1.20250616.01.00"
        private const val WEB_REMIX_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/74.0.3729.157 Safari/537.36"
        private const val ORIGIN = "https://music.youtube.com"
        private val CHANNEL_RE = Regex("UC[A-Za-z0-9_-]{22}")
    }

    // ================= ESTADO =================

    override fun isLiked(videoId: String?): Boolean {
        if (videoId.isNullOrBlank()) return false
        return videoId in stateFlow.value.likedVideoIds
    }

    override fun isSubscribed(channelId: String?): Boolean {
        if (channelId.isNullOrBlank()) return false
        return channelId in stateFlow.value.subscribedChannelIds
    }

    /**
     * Restaura o cache do disco nos mapas do VzAuth + no StateFlow.
     * Chamado no init, antes de qualquer sync. Assim a UI ja abre com
     * "Inscrito / Curtido" certo, mesmo sem internet.
     */
    fun restoreFromCache() {
        val cached = AccountCacheStore.load(appContext)
        val cur = stateFlow.value
        stateFlow.value = cur.copy(
            isLoggedIn = VzAuth.isLoggedIn,
            channelName = VzAuth.channelName ?: cached.channelName ?: cur.channelName,
            likedVideoIds = cached.likedVideoIds,
            subscribedChannelIds = cached.subscribedChannelIds,
            myCommentedVideoIds = cached.myCommentedVideoIds,
            lastSyncMillis = cached.lastSyncMillis,
            connection = if (VzAuth.isLoggedIn) ConnectionState.ONLINE else ConnectionState.OFFLINE
        )
        // Escreve de volta no VzAuth para as telas que leem VzAuth direto.
        pushToVzAuth(cached.likedVideoIds, cached.subscribedChannelIds)
    }

    private fun pushToVzAuth(liked: Set<String>, subscribed: Set<String>) {
        try {
            VzAuth.liked.clear()
            for (id in liked) VzAuth.liked[id] = true
            VzAuth.subscriptions.clear()
            for (id in subscribed) VzAuth.subscriptions[id] = true
        } catch (_: Exception) {
        }
    }

    private fun pullFromVzAuth(): Pair<Set<String>, Set<String>> {
        return try {
            val liked = VzAuth.liked.filterValues { it }.keys.toSet()
            val subs = VzAuth.subscriptions.filterValues { it }.keys.toSet()
            liked to subs
        } catch (_: Exception) {
            emptySet<String>() to emptySet<String>()
        }
    }

    private fun persist(liked: Set<String>, subscribed: Set<String>, lastSync: Long) {
        try {
            val cur = stateFlow.value
            AccountCacheStore.saveSnapshot(
                appContext,
                liked,
                subscribed,
                cur.myCommentedVideoIds,
                lastSync,
                cur.channelName
            )
        } catch (_: Exception) {
        }
    }

    // ================= SYNC COMPLETO =================

    override suspend fun sync(force: Boolean): AccountResult {
        // Mutex: 2 syncs ao mesmo tempo nao rodam. O segundo espera o primeiro.
        return syncMutex.withLock {
            if (!VzAuth.isLoggedIn) {
                stateFlow.value = stateFlow.value.copy(
                    isLoggedIn = false,
                    connection = ConnectionState.OFFLINE,
                    isSyncing = false
                )
                return@withLock AccountResult.NeedsLogin
            }
            val now = System.currentTimeMillis()
            val cur = stateFlow.value
            if (!force && cur.lastSyncMillis > 0L && (now - cur.lastSyncMillis) < CACHE_TTL_MS) {
                return@withLock AccountResult.AlreadyFresh
            }
            stateFlow.value = cur.copy(isSyncing = true, lastError = null)
            try {
                // 1) Junta o que ja tem: cache do disco + o que VzAuth fez na sessao.
                val (vzLiked, vzSubs) = pullFromVzAuth()
                var mergedLiked = (cur.likedVideoIds + vzLiked).toSet()
                var mergedSubs = (cur.subscribedChannelIds + vzSubs).toSet()

                // 2) Tenta buscar do YouTube. Best-effort: se falhar, mantem o merge.
                var fetchedAny = false
                val fetchedSubs = runCatching { fetchSubscriptions() }.getOrNull()
                if (fetchedSubs != null) {
                    fetchedAny = true
                    // So substitui se voltou alguma coisa. Se voltou vazio, pode ser
                    // parse que nao achou nada, nao prova que o usuario nao tem nada.
                    if (fetchedSubs.isNotEmpty()) mergedSubs = fetchedSubs
                }
                val fetchedLiked = runCatching { fetchLiked() }.getOrNull()
                if (fetchedLiked != null) {
                    fetchedAny = true
                    if (fetchedLiked.isNotEmpty()) mergedLiked = fetchedLiked
                }

                // 3) Nome do canal (cosmetico, nao derruba o sync se falhar).
                runCatching { VzAuth.refreshAccountName(appContext) }

                val newSyncTime = if (fetchedAny) now else cur.lastSyncMillis
                stateFlow.value = stateFlow.value.copy(
                    isLoggedIn = true,
                    channelName = VzAuth.channelName ?: stateFlow.value.channelName,
                    likedVideoIds = mergedLiked,
                    subscribedChannelIds = mergedSubs,
                    lastSyncMillis = newSyncTime,
                    connection = ConnectionState.ONLINE,
                    isSyncing = false,
                    lastError = null
                )
                pushToVzAuth(mergedLiked, mergedSubs)
                persist(mergedLiked, mergedSubs, newSyncTime)
                AccountResult.Success
            } catch (e: IOException) {
                stateFlow.value = stateFlow.value.copy(
                    isSyncing = false,
                    connection = ConnectionState.OFFLINE,
                    lastError = "Sem conexão."
                )
                AccountResult.NoConnection
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                val isExpired = msg.contains("401") || msg.contains("expirada", ignoreCase = true)
                stateFlow.value = stateFlow.value.copy(
                    isSyncing = false,
                    connection = if (isExpired) ConnectionState.EXPIRED else ConnectionState.OFFLINE,
                    lastError = msg.ifBlank { "Falha ao sincronizar." }
                )
                AccountResult.Failure(msg.ifBlank { "Falha ao sincronizar." })
            }
        }
    }

    // ================= SINGLE-CHECK =================

    override suspend fun checkChannel(channelId: String): Boolean? {
        if (channelId.isBlank()) return null
        if (!CHANNEL_RE.matches(channelId)) return null
        if (!VzAuth.isLoggedIn) return null
        // Single-check tambem tem TTL de 5 min por id, pra nao spammar.
        val now = System.currentTimeMillis()
        val last = lastChannelCheck[channelId] ?: 0L
        if (now - last < SINGLE_CHECK_TTL_MS && channelId in stateFlow.value.subscribedChannelIds) {
            return true
        }
        if (now - last < SINGLE_CHECK_TTL_MS && stateFlow.value.lastSyncMillis > 0L) {
            // Ja checado ha pouco e nao estava inscrito: devolve o cache.
            // Nao faz request de novo.
            return stateFlow.value.isSubscribed(channelId).takeIf { now - last < SINGLE_CHECK_TTL_MS }
        }
        return checkMutex.withLock {
            try {
                val result = fetchChannelSubscribed(channelId)
                lastChannelCheck[channelId] = now
                if (result != null) {
                    applySubscribed(channelId, result)
                }
                result
            } catch (e: IOException) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun checkVideo(videoId: String): Boolean? {
        if (videoId.isBlank()) return null
        if (!VzAuth.isLoggedIn) return null
        val now = System.currentTimeMillis()
        val last = lastVideoCheck[videoId] ?: 0L
        if (now - last < SINGLE_CHECK_TTL_MS && stateFlow.value.lastSyncMillis > 0L) {
            // Ja checado ha pouco: devolve cache, sem request.
            return stateFlow.value.isLiked(videoId)
        }
        return checkMutex.withLock {
            try {
                val result = fetchVideoLiked(videoId)
                lastVideoCheck[videoId] = now
                if (result != null) {
                    applyLiked(videoId, result)
                }
                // Resolve o canal do video e checa inscricao junto.
                // Assim o botao "Inscreva-se" do Shorts tambem fica certo.
                val channelId = runCatching { fetchChannelIdForVideo(videoId) }.getOrNull()
                if (channelId != null && CHANNEL_RE.matches(channelId)) {
                    val sub = runCatching { fetchChannelSubscribed(channelId) }.getOrNull()
                    if (sub != null) {
                        lastChannelCheck[channelId] = now
                        applySubscribed(channelId, sub)
                    }
                }
                result
            } catch (e: IOException) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun applyLiked(videoId: String, liked: Boolean) {
        val cur = stateFlow.value
        val newLiked = if (liked) cur.likedVideoIds + videoId else cur.likedVideoIds - videoId
        if (newLiked != cur.likedVideoIds) {
            stateFlow.value = cur.copy(likedVideoIds = newLiked)
            try { VzAuth.liked[videoId] = liked } catch (_: Exception) { }
            persist(newLiked, cur.subscribedChannelIds, cur.lastSyncMillis)
        }
    }

    private fun applySubscribed(channelId: String, subscribed: Boolean) {
        val cur = stateFlow.value
        val newSubs = if (subscribed) cur.subscribedChannelIds + channelId else cur.subscribedChannelIds - channelId
        if (newSubs != cur.subscribedChannelIds) {
            stateFlow.value = cur.copy(subscribedChannelIds = newSubs)
            try { VzAuth.subscriptions[channelId] = subscribed } catch (_: Exception) { }
            persist(cur.likedVideoIds, newSubs, cur.lastSyncMillis)
        }
    }

    // ================= ACOES (OTIMISTAS) =================

    override suspend fun toggleLike(videoId: String, context: Context): AccountResult {
        if (!VzAuth.isLoggedIn) return AccountResult.NeedsLogin
        if (videoId.isBlank()) return AccountResult.Failure("Vídeo inválido.")
        return try {
            val msg = VzAuth.perform(VzAuth.Action("like", videoId), context)
            // VzAuth ja atualizou liked + persistiu via saveActions.
            // Aqui so espelha pro StateFlow.
            val (vzLiked, vzSubs) = pullFromVzAuth()
            stateFlow.value = stateFlow.value.copy(
                likedVideoIds = vzLiked,
                subscribedChannelIds = vzSubs
            )
            AccountResult.Success
        } catch (e: IOException) {
            AccountResult.NoConnection
        } catch (e: Exception) {
            AccountResult.Failure(e.message ?: "Não foi possível curtir.")
        }
    }

    override suspend fun toggleSubscribe(
        channelIdOrVideoId: String,
        isVideoId: Boolean,
        context: Context
    ): AccountResult {
        if (!VzAuth.isLoggedIn) return AccountResult.NeedsLogin
        if (channelIdOrVideoId.isBlank()) return AccountResult.Failure("Canal inválido.")
        return try {
            val action = if (isVideoId) {
                VzAuth.Action("subVideo", channelIdOrVideoId)
            } else {
                VzAuth.Action("sub", channelIdOrVideoId)
            }
            VzAuth.perform(action, context)
            val (vzLiked, vzSubs) = pullFromVzAuth()
            stateFlow.value = stateFlow.value.copy(
                likedVideoIds = vzLiked,
                subscribedChannelIds = vzSubs
            )
            AccountResult.Success
        } catch (e: IOException) {
            AccountResult.NoConnection
        } catch (e: Exception) {
            AccountResult.Failure(e.message ?: "Não foi possível inscrever.")
        }
    }

    // ================= INNERTUBE COM COOKIES =================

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

    private suspend fun postInnerTube(endpoint: String, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val session = VzAuth.sessionForRepository()
                ?: throw IOException("Sem sessão. Conecte sua conta.")
            val (cookieHeader, sapisid) = session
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
                conn.setRequestProperty("Cookie", cookieHeader)
                conn.setRequestProperty("Authorization", "SAPISIDHASH ${sapisidHash(sapisid, ORIGIN)}")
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
                if (code == 401) throw IOException("401 Sessão expirada.")
                if (code !in 200..299) throw IOException("InnerTube HTTP $code")
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } finally {
                conn.disconnect()
            }
        }

    // ================= FETCH LISTAS (best-effort) =================

    private suspend fun fetchSubscriptions(): Set<String> {
        // FEsubscriptions = feed de inscricoes. O parse coleta todo browseId UC...
        // que aparecer. Se o YouTube mudar o layout, volta vazio e o caller
        // mantem o cache (nunca apaga).
        val out = linkedSetOf<String>()
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEsubscriptions") })
        collectUcIds(res, out)
        // Segunda tentativa: biblioteca de canais (algumas contas devolvem aqui).
        if (out.isEmpty()) {
            val res2 = runCatching {
                postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_library_corpus") })
            }.getOrNull()
            if (res2 != null) collectUcIds(res2, out)
        }
        return out
    }

    private suspend fun fetchLiked(): Set<String> {
        val out = linkedSetOf<String>()
        // LM = Liked Music (YT Music). LL = Liked Videos (YouTube).
        val tries = listOf("VL LM", "VL LL")
        for (browseId in tries) {
            val res = runCatching {
                postInnerTube("browse", buildBody().apply { put("browseId", browseId) })
            }.getOrNull() ?: continue
            collectVideoIds(res, out)
            if (out.isNotEmpty()) break
        }
        return out
    }

    private suspend fun fetchChannelSubscribed(channelId: String): Boolean? {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", channelId) })
        return findSubscribed(res)
    }

    private suspend fun fetchVideoLiked(videoId: String): Boolean? {
        // next devolve likeButtonRenderer.likeStatus = LIKE / INDIFFERENT / DISLIKE
        val resNext = runCatching {
            postInnerTube("next", buildBody().apply { put("videoId", videoId) })
        }.getOrNull()
        val fromNext = resNext?.let { findLikeStatus(it) }
        if (fromNext != null) return fromNext
        // Fallback: player -> videoDetails.isLiked (algumas contas devolvem aqui)
        val resPlayer = runCatching {
            postInnerTube("player", buildBody().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            })
        }.getOrNull()
        if (resPlayer != null) {
            val vd = resPlayer.optJSONObject("videoDetails")
            if (vd != null && vd.has("isLiked")) return vd.optBoolean("isLiked")
        }
        return null
    }

    private suspend fun fetchChannelIdForVideo(videoId: String): String? {
        val res = postInnerTube("player", buildBody().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        })
        val ch = res.optJSONObject("videoDetails")?.optString("channelId").orEmpty()
        return ch.takeIf { CHANNEL_RE.matches(it) }
    }

    // ================= PARSERS (recursivos, defensivos) =================

    private fun collectUcIds(node: Any?, out: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val b = node.optString("browseId").orEmpty()
                if (CHANNEL_RE.matches(b)) out += b
                val c = node.optString("channelId").orEmpty()
                if (CHANNEL_RE.matches(c)) out += c
                // navigationEndpoint -> browseEndpoint -> browseId ja cai no loop abaixo,
                // mas checa direto tambem pra nao depender do formato.
                val keys = node.keys()
                while (keys.hasNext()) collectUcIds(node.opt(keys.next()), out)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectUcIds(node.opt(i), out)
            }
        }
    }

    private fun collectVideoIds(node: Any?, out: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val v = node.optString("videoId").orEmpty()
                if (v.length == 11 && !v.contains(" ")) out += v
                val keys = node.keys()
                while (keys.hasNext()) collectVideoIds(node.opt(keys.next()), out)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectVideoIds(node.opt(i), out)
            }
        }
    }

    private fun findSubscribed(node: Any?): Boolean? {
        when (node) {
            is JSONObject -> {
                // subscriptionButtonRenderer / subscribeButtonRenderer com "subscribed": true/false
                val subBtn = node.optJSONObject("subscriptionButtonRenderer")
                    ?: node.optJSONObject("subscribeButtonRenderer")
                if (subBtn != null && subBtn.has("subscribed")) {
                    return subBtn.optBoolean("subscribed")
                }
                // Texto do botao tambem indica: "Inscrito" / "Subscribed" vs "Inscrever-se"
                val text = node.optJSONObject("text")?.optString("simpleText").orEmpty()
                if (text.isNotBlank()) {
                    val lower = text.lowercase()
                    if (lower == "inscrito" || lower == "subscribed" || lower == "inscrit") return true
                    if (lower == "inscrever-se" || lower == "subscribe" || lower == "inscrever") return false
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findSubscribed(node.opt(keys.next()))
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findSubscribed(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun findLikeStatus(node: Any?): Boolean? {
        when (node) {
            is JSONObject -> {
                if (node.has("likeStatus")) {
                    val s = node.optString("likeStatus").orEmpty()
                    if (s == "LIKE") return true
                    if (s == "INDIFFERENT" || s == "DISLIKE") return false
                }
                // likeButtonRenderer -> likeStatus dentro
                val likeBtn = node.optJSONObject("likeButtonRenderer")
                if (likeBtn != null && likeBtn.has("likeStatus")) {
                    val s = likeBtn.optString("likeStatus").orEmpty()
                    if (s == "LIKE") return true
                    if (s == "INDIFFERENT" || s == "DISLIKE") return false
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findLikeStatus(node.opt(keys.next()))
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findLikeStatus(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }
}
