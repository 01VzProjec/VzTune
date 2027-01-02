/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import com.vztechcore.vztune.ui.components.auth.SyncSettings
import com.vztechcore.vztune.ui.components.auth.SyncSettingsStore
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.data.youtube.YouTubeChannelParser
import com.vztechcore.vztune.data.youtube.YouTubePlaylistParser

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private data class Checked(val revision: Int, val at: Long, val value: Boolean)
    private val lastChannelCheck = mutableMapOf<String, Checked>()

    fun resetAccountState() {
        stateFlow.value = AccountState(isLoggedIn = Auth.isLoggedIn, syncSettings = stateFlow.value.syncSettings)
    }

    fun persistCurrentSnapshot() {
        if (Auth.isIncognito || Auth.activeAccountKey.value.isNullOrBlank()) return
        persistCurrent()
    }

    fun reloadForActiveAccount() {
        val accKey = Auth.activeAccountKey.value
        val settings = SyncSettingsStore.load(appContext)
        if (Auth.isIncognito || accKey.isNullOrBlank()) {
            stateFlow.value = AccountState(isLoggedIn = false, syncSettings = settings)
            pushToVzAuth(emptySet(), emptySet())
            return
        }
        val cached = AccountCacheStore.load(appContext, accKey)
        stateFlow.value = AccountState(
            isLoggedIn = Auth.isLoggedIn,
            channelName = Auth.channelName ?: cached.channelName,
            channelId = Auth.channelId ?: cached.channelId,
            avatarUrl = Auth.channelAvatarUrl ?: cached.avatarUrl,
            bannerUrl = Auth.channelBannerUrl ?: cached.bannerUrl,
            likedVideoIds = cached.likedVideoIds,
            likedMusicIds = cached.likedMusicIds,
            subscribedChannelIds = cached.subscribedChannelIds,
            subscribedChannels = cached.subscribedChannels,
            myCommentedVideoIds = cached.myCommentedVideoIds,
            myComments = cached.myComments,
            myPlaylists = cached.myPlaylists,
            myPublishedVideos = cached.myPublishedVideos,
            allTags = cached.allTags,
            lastSyncMillis = cached.lastSyncMillis,
            syncSettings = settings,
            connection = if (Auth.isLoggedIn) ConnectionState.ONLINE else ConnectionState.OFFLINE,
        )
        pushToVzAuth(cached.likedVideoIds, cached.subscribedChannelIds)
    }
    companion object {
        private const val YT_API_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
        private const val WEB_REMIX_VERSION = "1.20261120.01.00"
        private const val WEB_REMIX_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val ORIGIN = "https://music.youtube.com"
        private val CHANNEL_RE = Regex("UC[A-Za-z0-9_-]{22}")
    }

    override fun isLiked(videoId: String?) = stateFlow.value.isLiked(videoId)
    override fun isSubscribed(channelId: String?) = stateFlow.value.isSubscribed(channelId)

    fun restoreFromCache() {
        val cached = AccountCacheStore.load(appContext)
        val settings = SyncSettingsStore.load(appContext)
        val cur = stateFlow.value
        stateFlow.value = cur.copy(
            isLoggedIn = Auth.isLoggedIn,
            channelName = Auth.channelName ?: cached.channelName ?: cur.channelName,
            channelId = Auth.channelId ?: cached.channelId ?: cur.channelId,
            avatarUrl = Auth.channelAvatarUrl ?: cached.avatarUrl ?: cur.avatarUrl,
            bannerUrl = Auth.channelBannerUrl ?: cached.bannerUrl ?: cur.bannerUrl,
            likedVideoIds = cached.likedVideoIds,
            likedMusicIds = cached.likedMusicIds,
            subscribedChannelIds = cached.subscribedChannelIds,
            subscribedChannels = cached.subscribedChannels,
            myCommentedVideoIds = cached.myCommentedVideoIds,
            myComments = cached.myComments,
            myPlaylists = cached.myPlaylists,
            myPublishedVideos = cached.myPublishedVideos,
            allTags = cached.allTags,
            lastSyncMillis = cached.lastSyncMillis,
            syncSettings = settings,
            connection = if (Auth.isLoggedIn) ConnectionState.ONLINE else ConnectionState.OFFLINE
        )
        pushToVzAuth(cached.likedVideoIds, cached.subscribedChannelIds)
    }

    private fun pushToVzAuth(liked: Set<String>, subscribed: Set<String>) {
        try { Auth.liked.clear(); for (id in liked) Auth.liked[id] = true; Auth.subscriptions.clear(); for (id in subscribed) Auth.subscriptions[id] = true } catch (_: Exception) { }
    }
    private fun pullFromVzAuth(): Pair<Set<String>, Set<String>> {
        return try { Auth.liked.filterValues { it }.keys.toSet() to Auth.subscriptions.filterValues { it }.keys.toSet() } catch (_: Exception) { emptySet<String>() to emptySet<String>() }
    }
    private fun persistCurrent() {
        val accKey = Auth.activeAccountKey.value ?: return
        if (Auth.isIncognito) return
        val s = stateFlow.value
        AccountCacheStore.save(appContext, accKey, CachedAccount(s.likedVideoIds, s.likedMusicIds, s.subscribedChannelIds, s.subscribedChannels, s.myCommentedVideoIds, s.myComments, s.myPlaylists, s.myPublishedVideos, s.allTags, s.lastSyncMillis, s.channelName, s.channelId, s.avatarUrl, s.bannerUrl))
    }
    fun updateSettings(settings: SyncSettings) {
        SyncSettingsStore.save(appContext, settings)
        stateFlow.value = stateFlow.value.copy(syncSettings = settings)
    }

    override suspend fun syncIfNeeded(): AccountResult {
        val cur = stateFlow.value
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        if (!cur.syncSettings.autoSyncEnabled) return AccountResult.AutoSyncDisabled
        if (!cur.shouldSync()) return AccountResult.AlreadyFresh
        return sync(force = false)
    }

    override suspend fun refreshManual(): AccountResult = sync(force = true)

    override suspend fun sync(force: Boolean): AccountResult {
        return syncMutex.withLock {
            if (!Auth.isLoggedIn) {
                stateFlow.value = stateFlow.value.copy(isLoggedIn = false, connection = ConnectionState.OFFLINE, isSyncing = false)
                return@withLock AccountResult.NeedsLogin
            }
            val now = System.currentTimeMillis()
            val cur = stateFlow.value

            if (!force && !cur.shouldSync(now)) {
                if (!cur.syncSettings.autoSyncEnabled) return@withLock AccountResult.AutoSyncDisabled
                return@withLock AccountResult.AlreadyFresh
            }
            val revision = Auth.accountRevision
            stateFlow.value = cur.copy(isSyncing = true, lastError = null)
            try {
                val (vzLiked, vzSubs) = pullFromVzAuth()
                var liked = (cur.likedVideoIds + vzLiked).toSet()
                var subs = (cur.subscribedChannelIds + vzSubs).toSet()
                var likedMusic = cur.likedMusicIds
                var playlists = cur.myPlaylists
                val comments = cur.myComments.filterNot { it.text.isBlank() && it.commentedAt.isBlank() }
                var published = cur.myPublishedVideos
                var tags = cur.allTags
                var subsFull = cur.subscribedChannels
                var fetchedAny = false

                runCatching { fetchSubscriptions() }.getOrNull()?.let { if (it.isNotEmpty()) { subs = subs + it.map { c -> c.id }; subsFull = (subsFull + it).distinctBy { c -> c.id }; fetchedAny = true } }

                runCatching { fetchLiked() }.getOrNull()?.let { if (it.isNotEmpty()) { liked = liked + it; fetchedAny = true } }

                runCatching { fetchLikedMusic() }.getOrNull()?.let { if (it.isNotEmpty()) { likedMusic = likedMusic + it; fetchedAny = true } }

                runCatching { fetchMyPlaylistsLight() }.getOrNull()?.let { lightLists ->
                    if (lightLists.isNotEmpty()) {
                        val oldById = playlists.associateBy { it.id }
                        val newList = mutableListOf<PlaylistInfo>()
                        for (item in lightLists) {
                            val old = oldById[item.id]

                            val hasFreshMeta = old != null &&
                                old.videoCount == item.videoCount &&
                                old.title == item.title &&
                                old.title.isNotBlank() &&
                                !old.thumbnailUrl.isNullOrBlank()
                            if (hasFreshMeta) newList.add(old!!)
                            else {
                                val detail = runCatching { fetchPlaylistDetail(item.id) }.getOrNull()
                                if (detail != null) {
                                    newList.add(
                                        detail.copy(
                                            title = detail.title.ifBlank { item.title.ifBlank { old?.title.orEmpty() } },
                                            thumbnailUrl = detail.thumbnailUrl ?: item.thumbnailUrl ?: old?.thumbnailUrl,
                                            owner = detail.owner ?: item.owner ?: old?.owner ?: Auth.channelName,
                                            videoCount = if (detail.videoCount > 0) detail.videoCount else maxOf(item.videoCount, old?.videoCount ?: 0)
                                        )
                                    )
                                } else {
                                    newList.add(item.copy(thumbnailUrl = item.thumbnailUrl ?: old?.thumbnailUrl, owner = item.owner ?: old?.owner ?: Auth.channelName))
                                }
                            }
                        }
                        playlists = (playlists.associateBy { it.id } + newList.associateBy { it.id }).values.toList(); fetchedAny = true
                    }
                }

                runCatching { fetchMyPublishedLight() }.getOrNull()?.let { lightPubs ->
                    if (lightPubs.isNotEmpty()) {
                        val oldById = published.associateBy { it.id }
                        val newPubs = mutableListOf<PublishedVideoInfo>()
                        for (item in lightPubs) {
                            val old = oldById[item.id]
                            if (old != null && old.title == item.title && old.viewCount == item.viewCount) newPubs.add(old)
                            else newPubs.add(runCatching { fetchVideoInfo(item.id) }.getOrNull() ?: old ?: item)
                        }
                        published = (published.associateBy { it.id } + newPubs.associateBy { it.id }).values.toList()
                        tags = published.flatMap { it.tags }.toSet()
                        fetchedAny = true
                    }
                }
                runCatching { Auth.refreshAccountName(appContext) }
                if (revision != Auth.accountRevision || !Auth.isLoggedIn) return@withLock AccountResult.NeedsLogin
                if (!fetchedAny && Auth.channelAvatarUrl == null) {
                    stateFlow.value = stateFlow.value.copy(isSyncing = false, lastError = "O YouTube não retornou dados confirmados.")
                    return@withLock AccountResult.Failure("O YouTube não retornou dados confirmados.")
                }
                val latest = stateFlow.value
                val latestComments = (comments + latest.myComments.filterNot { it.text.isBlank() && it.commentedAt.isBlank() }).distinct()
                val newSync = now
                stateFlow.value = stateFlow.value.copy(isLoggedIn = true, channelName = Auth.channelName ?: stateFlow.value.channelName, channelId = Auth.channelId ?: stateFlow.value.channelId, avatarUrl = Auth.channelAvatarUrl ?: stateFlow.value.avatarUrl, bannerUrl = Auth.channelBannerUrl ?: stateFlow.value.bannerUrl, likedVideoIds = liked, likedMusicIds = likedMusic, subscribedChannelIds = subs, subscribedChannels = subsFull, myCommentedVideoIds = latestComments.map { it.videoId }.toSet(), myComments = latestComments, myPlaylists = playlists, myPublishedVideos = published, allTags = tags, lastSyncMillis = newSync, connection = ConnectionState.ONLINE, isSyncing = false, lastError = null)
                pushToVzAuth(liked, subs)
                persistCurrent()
                AccountResult.Success
            } catch (e: IOException) {
                stateFlow.value = stateFlow.value.copy(isSyncing = false, connection = ConnectionState.OFFLINE, lastError = "Sem conexao.")
                AccountResult.NoConnection
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                stateFlow.value = stateFlow.value.copy(isSyncing = false, connection = if (msg.contains("401")) ConnectionState.EXPIRED else ConnectionState.OFFLINE, lastError = msg.ifBlank { "Falha ao sincronizar." })
                AccountResult.Failure(msg.ifBlank { "Falha ao sincronizar." })
            }
        }
    }

    override suspend fun checkChannel(channelId: String): Boolean? = checkMutex.withLock {
        if (!CHANNEL_RE.matches(channelId) || !Auth.isLoggedIn) return@withLock null
        val revision = Auth.accountRevision
        val now = android.os.SystemClock.elapsedRealtime()
        lastChannelCheck[channelId]?.takeIf { it.revision == revision && now - it.at < 30_000L }
            ?.let { return@withLock Auth.subscriptions[channelId] ?: it.value }
        val status = readCheck {
            val response = postInnerTube("browse", buildBody().apply { put("browseId", channelId) })
            val matches = mutableSetOf<Boolean>()
            fun visit(node: Any?, depth: Int) {
                if (depth > 40) return
                when (node) {
                    is JSONObject -> {
                        val button = node.optJSONObject("subscribeButtonRenderer")
                        if (button?.optString("channelId") == channelId) (button?.opt("subscribed") as? Boolean)?.let { matches.add(it) }
                        val keys = node.keys()
                        while (keys.hasNext()) visit(node.opt(keys.next()), depth + 1)
                    }
                    is org.json.JSONArray -> for (i in 0 until node.length()) visit(node.opt(i), depth + 1)
                }
            }
            if (response.has("error") || response.optJSONObject("responseContext")?.optJSONObject("mainAppWebResponseContext")?.opt("loggedOut") == true) null
            else { visit(response, 0); matches.singleOrNull() }
        }
        coroutineContext.ensureActive()
        if (revision != Auth.accountRevision || !Auth.isLoggedIn) return@withLock null
        status?.also {
            if (lastChannelCheck.size >= 256 && channelId !in lastChannelCheck) lastChannelCheck.keys.firstOrNull()?.let { id -> lastChannelCheck.remove(id) }
            lastChannelCheck[channelId] = Checked(revision, now, it)
            Auth.subscriptions[channelId] = it
            applySubscribed(channelId, it)
        }
    }

    override suspend fun checkVideo(videoId: String): Boolean? {
        if (!Auth.isLoggedIn || !Regex("[A-Za-z0-9_-]{11}").matches(videoId)) return null
        val revision = Auth.accountRevision
        val json = readCheck { postInnerTube("player", buildBody().apply { put("videoId", videoId) }) } ?: return null
        coroutineContext.ensureActive()
        if (revision != Auth.accountRevision || !Auth.isLoggedIn) return null
        if (json.has("error") || json.optJSONObject("responseContext")?.optJSONObject("mainAppWebResponseContext")?.opt("loggedOut") == true) return null
        val details = json.optJSONObject("videoDetails") ?: return null
        if (details.optString("videoId") != videoId) return null
        val liked = when (json.optString("likeStatus", details.optString("likeStatus"))) {
            "LIKE" -> true
            "DISLIKE", "NONE", "INDIFFERENT" -> false
            else -> null
        }
        liked?.let { Auth.liked[videoId] = it; applyLiked(videoId, it) }
        details.optString("channelId").takeIf(CHANNEL_RE::matches)?.let { channel ->
            if (Auth.shortChannels.size >= 256 && videoId !in Auth.shortChannels) Auth.shortChannels.keys.firstOrNull()?.let { Auth.shortChannels.remove(it) }
            Auth.shortChannels[videoId] = channel
            checkChannel(channel)
        }
        return liked.takeIf { revision == Auth.accountRevision }
    }

    private suspend fun <T> readCheck(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    override suspend fun checkPlaylist(playlistId: String): PlaylistInfo? {
        if (playlistId.isBlank() || !Auth.isLoggedIn) return null
        return try {
            val detail = fetchPlaylistDetail(playlistId) ?: return stateFlow.value.myPlaylists.find { it.id == playlistId }
            val cur = stateFlow.value
            stateFlow.value = cur.copy(myPlaylists = cur.myPlaylists.map { if (it.id == playlistId) detail else it }.ifEmpty { listOf(detail) })
            persistCurrent(); detail
        } catch (_: Exception) { stateFlow.value.myPlaylists.find { it.id == playlistId } }
    }

    private fun applyLiked(id: String, liked: Boolean) {
        val cur = stateFlow.value; val n = if (liked) cur.likedVideoIds + id else cur.likedVideoIds - id
        if (n != cur.likedVideoIds) { stateFlow.value = cur.copy(likedVideoIds = n); try { Auth.liked[id] = liked } catch (_: Exception) { }; persistCurrent() }
    }
    private fun applySubscribed(id: String, sub: Boolean) {
        val cur = stateFlow.value; val n = if (sub) cur.subscribedChannelIds + id else cur.subscribedChannelIds - id
        if (n != cur.subscribedChannelIds) { stateFlow.value = cur.copy(subscribedChannelIds = n); try { Auth.subscriptions[id] = sub } catch (_: Exception) { }; persistCurrent() }
    }

    override suspend fun createPlaylist(title: String, description: String, privacy: String): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        if (title.isBlank()) return AccountResult.Failure("De um nome pra playlist.")
        return try {
            val body = buildBody().apply { put("title", title.trim()); put("description", description); put("privacyStatus", privacy) }
            val res = postInnerTube("playlist/create", body)
            val newId = res.optString("playlistId").ifBlank { res.optJSONObject("playlist")?.optString("playlistId").orEmpty() }
            if (newId.isBlank()) return AccountResult.Failure("YouTube nao devolveu o id da playlist.")

            val cur = stateFlow.value
            val created = PlaylistInfo(newId, title.trim(), description, privacy, 0, emptyList(), null, true)
            stateFlow.value = cur.copy(myPlaylists = listOf(created) + cur.myPlaylists)
            persistCurrent(); AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel criar.") }
    }
    override suspend fun editPlaylist(playlistId: String, title: String?, description: String?, privacy: String?): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try {
            val body = buildBody().apply { put("playlistId", playlistId); if (title != null) put("title", title); if (description != null) put("description", description); if (privacy != null) put("privacyStatus", privacy) }
            postInnerTube("browse/edit_playlist", body)
            val cur = stateFlow.value
            stateFlow.value = cur.copy(myPlaylists = cur.myPlaylists.map { if (it.id == playlistId) it.copy(title = title ?: it.title, description = description ?: it.description, privacy = privacy ?: it.privacy) else it })
            persistCurrent(); AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel editar.") }
    }
    override suspend fun deletePlaylist(playlistId: String): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try {
            postInnerTube("playlist/delete", buildBody().apply { put("playlistId", playlistId) })
            val cur = stateFlow.value
            stateFlow.value = cur.copy(myPlaylists = cur.myPlaylists.filter { it.id != playlistId })
            persistCurrent(); AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel apagar.") }
    }
    override suspend fun addToPlaylist(playlistId: String, videoId: String): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try {
            postInnerTube("browse/edit_playlist", buildBody().apply { put("playlistId", playlistId); put("actions", org.json.JSONArray().put(JSONObject().put("action", "ACTION_ADD_VIDEO").put("addedVideoId", videoId))) })
            val cur = stateFlow.value
            stateFlow.value = cur.copy(myPlaylists = cur.myPlaylists.map { if (it.id == playlistId && videoId !in it.videoIds) it.copy(videoIds = it.videoIds + videoId, videoCount = it.videoCount + 1) else it })
            persistCurrent(); AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel adicionar.") }
    }
    override suspend fun removeFromPlaylist(playlistId: String, videoId: String): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try {
            postInnerTube("browse/edit_playlist", buildBody().apply { put("playlistId", playlistId); put("actions", org.json.JSONArray().put(JSONObject().put("action", "ACTION_REMOVE_VIDEO").put("removedVideoId", videoId))) })
            val cur = stateFlow.value
            stateFlow.value = cur.copy(myPlaylists = cur.myPlaylists.map { if (it.id == playlistId) it.copy(videoIds = it.videoIds - videoId, videoCount = (it.videoCount - 1).coerceAtLeast(0)) else it })
            persistCurrent(); AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel remover.") }
    }

    override suspend fun toggleLike(videoId: String, context: Context): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try { Auth.perform(Auth.Action("like", videoId), context); val (l, s) = pullFromVzAuth(); stateFlow.value = stateFlow.value.copy(likedVideoIds = l, subscribedChannelIds = s); AccountResult.Success } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel curtir.") }
    }
    override suspend fun toggleSubscribe(channelIdOrVideoId: String, isVideoId: Boolean, context: Context): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try { Auth.perform(Auth.Action(if (isVideoId) "subVideo" else "sub", channelIdOrVideoId), context); val (l, s) = pullFromVzAuth(); stateFlow.value = stateFlow.value.copy(likedVideoIds = l, subscribedChannelIds = s); AccountResult.Success } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel inscrever.") }
    }
    override suspend fun addComment(videoId: String, text: String, context: Context, parentId: String?): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        if (text.isBlank()) return AccountResult.Failure("Escreva o comentario.")
        return try {

            val action = if (parentId.isNullOrBlank()) Auth.Action("comment", videoId, text = text)
            else Auth.Action("reply", videoId, text = text, parentId = parentId)
            Auth.perform(action, context)
            val current = stateFlow.value
            val verified = current.myComments.filterNot { it.text.isBlank() && it.commentedAt.isBlank() }
            stateFlow.value = current.copy(myComments = verified + MyCommentInfo(videoId = videoId, text = text),
                myCommentedVideoIds = verified.map { it.videoId }.toSet() + videoId)
            persistCurrent()
            AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel comentar.") }
    }

    override suspend fun likeComment(commentId: String, like: Boolean, context: Context): AccountResult {
        if (!Auth.isLoggedIn) return AccountResult.NeedsLogin
        return try {
            Auth.perform(Auth.Action("commentLike", commentId, like = like), context)
            AccountResult.Success
        } catch (e: IOException) { AccountResult.NoConnection } catch (e: Exception) { AccountResult.Failure(e.message ?: "Nao foi possivel curtir o comentario.") }
    }

    private fun sha1Hex(input: String): String { val md = MessageDigest.getInstance("SHA-1"); val b = md.digest(input.toByteArray(Charsets.UTF_8)); val sb = StringBuilder(); for (x in b) sb.append(String.format("%02x", x)); return sb.toString() }
    private fun sapisidHash(sapisid: String, origin: String): String { val ts = System.currentTimeMillis() / 1000L; return "${ts}_${sha1Hex("$ts $sapisid $origin")}" }
    private fun buildBody(): JSONObject = JSONObject().apply { put("context", JSONObject().apply { put("client", JSONObject().apply { put("clientName", "WEB_REMIX"); put("clientVersion", WEB_REMIX_VERSION); put("hl", "pt-BR"); put("gl", "BR") }) }) }
    private suspend fun postInnerTube(endpoint: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val session = Auth.sessionForRepository() ?: throw IOException("Sem sessao. Conecte sua conta.")
        val (cookieHeader, sapisid) = session
        val url = URL("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false&key=$YT_API_KEY")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"; conn.connectTimeout = 15_000; conn.readTimeout = 20_000; conn.doOutput = true; conn.instanceFollowRedirects = false
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8"); conn.setRequestProperty("Accept", "application/json"); conn.setRequestProperty("User-Agent", WEB_REMIX_UA)
            conn.setRequestProperty("X-Goog-Api-Format-Version", "2"); conn.setRequestProperty("X-YouTube-Client-Name", "67"); conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
            conn.setRequestProperty("X-Origin", ORIGIN); conn.setRequestProperty("Origin", ORIGIN); conn.setRequestProperty("Referer", "https://music.youtube.com/")
            conn.setRequestProperty("Cookie", cookieHeader); conn.setRequestProperty("Authorization", Auth.authorizationHeader(cookieHeader, sapisid, ORIGIN))
            val bytes = body.toString().toByteArray(Charsets.UTF_8); conn.setFixedLengthStreamingMode(bytes.size); conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val text = try { conn.inputStream.bufferedReader().use { it.readText() } } catch (_: Exception) { try { conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (_: Exception) { "" } }
            if (code == 401) throw IOException("401 Sessao expirada.")
            if (code !in 200..299) throw IOException("InnerTube HTTP $code")
            JSONObject(text.ifBlank { "{}" })
        } finally { try { conn.disconnect() } catch (_: Exception) { } }
    }

    private suspend fun fetchLightSignature(): String {
        val subs = runCatching { fetchSubscriptions() }.getOrNull().orEmpty()
        val liked = runCatching { fetchLiked() }.getOrNull().orEmpty()
        val pls = runCatching { fetchMyPlaylistsLight() }.getOrNull().orEmpty()
        return sha1Hex("subs=${subs.size}:${subs.map { it.id }.sorted().joinToString(",")}|liked=${liked.size}:${liked.sorted().joinToString(",")}|pls=${pls.size}:${pls.map { it.id + ":" + it.videoCount }.sorted().joinToString(",")}")
    }

    private fun collectVideoIds(json: JSONObject): Set<String> {
        val out = mutableSetOf<String>(); val txt = json.toString()
        val re = Regex("\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\""); re.findAll(txt).forEach { out.add(it.groupValues[1]) }
        return out
    }
    private fun collectChannelIds(json: JSONObject): List<SubscribedChannel> {
        val out = mutableListOf<SubscribedChannel>(); val txt = json.toString()
        val re = Regex("\"browseId\"\\s*:\\s*\"(UC[A-Za-z0-9_-]{22})\""); val seen = mutableSetOf<String>()
        re.findAll(txt).forEach { if (seen.add(it.groupValues[1])) out.add(SubscribedChannel(it.groupValues[1], "")) }
        return out
    }

    private suspend fun fetchSubscriptions(): List<SubscribedChannel> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEsubscriptions") })
        return collectChannelIds(res)
    }
    private suspend fun fetchLiked(): Set<String> {
        val webRes = Auth.browseWebAuthenticated("VLLL")
        val res = webRes ?: postInnerTube("browse", buildBody().apply { put("browseId", "VLLL") })
        val parsed = runCatching {
            YouTubePlaylistParser.parsePlaylistPage(res, ownerFallback = Auth.channelName.orEmpty())
        }.getOrNull()
        val parsedIds = parsed?.tracks?.map { it.id }?.toSet().orEmpty()
        return if (parsedIds.isNotEmpty()) parsedIds else collectVideoIds(res)
    }
    private suspend fun fetchLikedMusic(): Set<String> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_liked_videos") })
        val ids = collectVideoIds(res); return ids
    }
    private suspend fun fetchMyPlaylistsLight(): List<PlaylistInfo> {
        val out = linkedMapOf<String, PlaylistInfo>()
        val ownerFallback = Auth.channelName?.takeIf { it.isNotBlank() }

        fun mergeFromJson(json: JSONObject?) {
            if (json == null) return
            val parsed = runCatching { YouTubeChannelParser.collectPlaylists(json) }.getOrDefault(emptyList())
            for (pl in parsed) {
                val id = pl.id.removePrefix("VL")
                if (id.isBlank() || id == "LL" || id == "WL" || id == "LM" || id == "SE") continue
                val existing = out[id]
                val thumb = pl.thumbnailUrl ?: pl.mosaicThumbnails.firstOrNull()
                out[id] = PlaylistInfo(
                    id = id,
                    title = pl.title.ifBlank { existing?.title.orEmpty() },
                    description = existing?.description.orEmpty(),
                    privacy = existing?.privacy ?: "PRIVATE",
                    videoCount = pl.trackCount ?: existing?.videoCount ?: 0,
                    videoIds = existing?.videoIds.orEmpty(),
                    thumbnailUrl = thumb ?: existing?.thumbnailUrl,
                    isMine = true,
                    owner = pl.owner?.takeIf { it.isNotBlank() } ?: existing?.owner ?: ownerFallback
                )
            }
            val re = Regex("\"playlistId\"\\s*:\\s*\"(PL[A-Za-z0-9_-]+)\"")
            re.findAll(json.toString()).forEach { match ->
                val id = match.groupValues[1]
                if (!out.containsKey(id)) {
                    out[id] = PlaylistInfo(id = id, title = "", description = "", privacy = "PRIVATE", videoCount = 0, owner = ownerFallback)
                }
            }
        }

        val chId = Auth.channelId?.takeIf { it.isNotBlank() } ?: stateFlow.value.channelId?.takeIf { it.isNotBlank() }
        if (chId != null) {
            mergeFromJson(Auth.browseWebAuthenticated(chId, "EgZwbGF5bGlzdHPyBgQKAkIA"))
        }
        mergeFromJson(Auth.browseWebAuthenticated("FEplaylist_aggregation"))
        val musicRes = runCatching { postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_liked_playlists") }) }.getOrNull()
        mergeFromJson(musicRes)

        return out.values.toList()
    }
    private suspend fun fetchPlaylistDetail(id: String): PlaylistInfo? {
        return try {
            val browseId = if (id.startsWith("VL")) id else "VL$id"
            val webRes = Auth.browseWebAuthenticated(browseId)
            val res = webRes ?: postInnerTube("browse", buildBody().apply { put("browseId", browseId) })
            val parsed = runCatching {
                YouTubePlaylistParser.parsePlaylistPage(res, ownerFallback = Auth.channelName.orEmpty())
            }.getOrNull()
            val ids = parsed?.tracks?.map { it.id }?.takeIf { it.isNotEmpty() } ?: collectVideoIds(res).toList()
            PlaylistInfo(
                id = id.removePrefix("VL"),
                title = parsed?.title.orEmpty(),
                description = parsed?.description.orEmpty(),
                privacy = "PRIVATE",
                videoCount = ids.size,
                videoIds = ids,
                thumbnailUrl = parsed?.coverUrl,
                isMine = true,
                owner = parsed?.owner?.takeIf { it.isNotBlank() } ?: Auth.channelName
            )
        } catch (_: Exception) {
            null
        }
    }
    private suspend fun fetchMyComments(): List<MyCommentInfo> {
        return try { val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEhistory") }); val ids = collectVideoIds(res); ids.map { MyCommentInfo(it, "", "", "") } } catch (_: Exception) { emptyList() }
    }
    private suspend fun fetchMyPublishedLight(): List<PublishedVideoInfo> {
        val channelId = stateFlow.value.channelId ?: Auth.channelName ?: return emptyList()
        return try { val res = postInnerTube("browse", buildBody().apply { put("browseId", channelId) }); collectVideoIds(res).map { PublishedVideoInfo(it) } } catch (_: Exception) { emptyList() }
    }
    private suspend fun fetchVideoInfo(id: String): PublishedVideoInfo? {
        return try { val res = postInnerTube("player", buildBody().apply { put("videoId", id) }); val det = res.optJSONObject("videoDetails"); if (det == null) PublishedVideoInfo(id) else PublishedVideoInfo(id, det.optString("title"), "", "", det.optLong("viewCount"), "", det.optString("lengthSeconds"), emptyList()) } catch (_: Exception) { null }
    }
    private suspend fun fetchChannelSubscribed(channelId: String): Boolean? {
        return try { val res = postInnerTube("browse", buildBody().apply { put("browseId", channelId) }); val txt = res.toString().lowercase(); when { txt.contains("subscribed") && !txt.contains("unsubscribed") -> true; txt.contains("subscribe") -> false; else -> null } } catch (_: Exception) { null }
    }
    private suspend fun fetchVideoLiked(videoId: String): Boolean? {
        return try { val res = postInnerTube("player", buildBody().apply { put("videoId", videoId) }); val txt = res.toString(); if (txt.contains("\"likeStatus\":\"LIKE\"")) true else if (txt.contains("\"likeStatus\"")) false else null } catch (_: Exception) { null }
    }
    private suspend fun fetchChannelIdForVideo(videoId: String): String? {
        return try { val res = postInnerTube("player", buildBody().apply { put("videoId", videoId) }); val det = res.optJSONObject("videoDetails"); val ch = det?.optString("channelId").orEmpty(); if (CHANNEL_RE.matches(ch)) ch else null } catch (_: Exception) { null }
    }
}
