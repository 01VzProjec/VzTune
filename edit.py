#!/usr/bin/env python3
"""
Patch script for VzTune:
1) 2-step YouTube account fetch (account/account_menu -> browse UC... channelId)
   to get name, avatar (accepting yt3.ggpht.com + // URLs), channelId, and bannerUrl.
2) Adds Logcat diagnostics (tag: VzAuth) without logging secrets/cookies.
3) Adds bannerUrl to AccountState and AccountCacheStore.
4) Propagates channelId, avatarUrl, and bannerUrl through CookieAccountRepository.
5) Intercepts Routes.Artist when visit.id == Auth.channelId and redirects to the
   user's own Account route (auto-detected from Routes.kt).

Usage:
    python3 edit_account_profile.py
"""
from pathlib import Path
import re
import sys


def replace_exact(rel_path: str, old: str, new: str, label: str, required: bool = True) -> bool:
    path = Path(rel_path)
    if not path.is_file():
        print(f"{'ERROR' if required else 'SKIP'}: File not found: {rel_path}")
        if required:
            sys.exit(1)
        return False
    content = path.read_text(encoding="utf-8")
    count = content.count(old)
    if count != 1:
        print(f"{'ERROR' if required else 'SKIP'}: Expected 1 match for [{label}] in {rel_path}, found {count}.")
        if required:
            sys.exit(1)
        return False
    path.write_text(content.replace(old, new, 1), encoding="utf-8")
    print(f"OK: {rel_path} ({label})")
    return True


def detect_account_route() -> str | None:
    routes_path = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/Routes.kt")
    if not routes_path.is_file():
        return None
    text = routes_path.read_text(encoding="utf-8")
    for candidate in ("Account", "UserAccount", "Profile", "MyAccount", "AccountScreen"):
        if re.search(rf"data object\s+{candidate}\b", text):
            return candidate
    return None


def main() -> None:
    # 1. Auth.kt: constants, state, init/save/logout, normalize URL, 2-step refreshAccountName with Logcat
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """    private const val PREFS = "vztune_web_auth"
    private const val KEY_COOKIE = "cookie_header"
    private const val KEY_CHANNEL = "channel_name\"""",
        """    private const val PREFS = "vztune_web_auth"
    private const val KEY_COOKIE = "cookie_header"
    private const val KEY_CHANNEL = "channel_name"
    private const val KEY_CHANNEL_ID = "channel_id"
    private const val KEY_AVATAR = "channel_avatar"
    private const val KEY_BANNER = "channel_banner"
    private const val WEB_API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    private const val WEB_CLIENT_VERSION = "2.20261120.00.00"
    private const val WEB_ORIGIN = "https://www.youtube.com\"""",
        "Auth constants",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """    internal var channelAvatarUrl by mutableStateOf<String?>(null)
        private set""",
        """    internal var channelAvatarUrl by mutableStateOf<String?>(null)
        private set
    internal var channelBannerUrl by mutableStateOf<String?>(null)
        private set
    var channelId by mutableStateOf<String?>(null)
        private set""",
        "Auth channelId and banner state",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """            session = CookieSession(saved, sapisid)
            channelName = prefs.getString(KEY_CHANNEL, null) ?: "Conta conectada"
            restoreCookiesToWebView(saved)""",
        """            session = CookieSession(saved, sapisid)
            channelName = prefs.getString(KEY_CHANNEL, null) ?: "Conta conectada"
            channelId = prefs.getString(KEY_CHANNEL_ID, null)?.takeIf { it.isNotBlank() }
            channelAvatarUrl = prefs.getString(KEY_AVATAR, null)?.takeIf { it.isNotBlank() }
            channelBannerUrl = prefs.getString(KEY_BANNER, null)?.takeIf { it.isNotBlank() }
            restoreCookiesToWebView(saved)""",
        "Auth init restore",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """        val sapisid = sapisidFromHeader(merged) ?: return false
        generation++
        channelAvatarUrl = null
        shortChannels.clear()""",
        """        val sapisid = sapisidFromHeader(merged) ?: return false
        generation++
        channelAvatarUrl = null
        channelBannerUrl = null
        channelId = null
        shortChannels.clear()""",
        "Auth saveCookies reset",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """    fun logout(context: Context) {
        generation++
        channelAvatarUrl = null
        shortChannels.clear()""",
        """    fun logout(context: Context) {
        generation++
        channelAvatarUrl = null
        channelBannerUrl = null
        channelId = null
        shortChannels.clear()""",
        "Auth logout reset",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """    /**
     * Melhor esforco: tenta descobrir o nome do canal. Se falhar, mantem
     * "Conta conectada" e NAO derruba o login. Login nao depende disso.
     */
    internal suspend fun refreshAccountName(context: Context) {
        val sess = session ?: return
        try {
            val res = postInnerTube("account/account_menu", sess, buildBody())
            if (session !== sess) return
            val actions = res.optJSONArray("actions")
            if (actions != null) for (i in 0 until actions.length()) {
                val header = actions.optJSONObject(i)?.optJSONObject("openPopupAction")
                    ?.optJSONObject("popup")?.optJSONObject("multiPageMenuRenderer")
                    ?.optJSONObject("header")?.optJSONObject("activeAccountHeaderRenderer") ?: continue
                val photos = header.optJSONObject("accountPhoto")?.optJSONArray("thumbnails") ?: continue
                for (j in photos.length() - 1 downTo 0) {
                    val url = photos.optJSONObject(j)?.optString("url").orEmpty()
                    val uri = android.net.Uri.parse(url)
                    val host = uri.host.orEmpty()
                    if (uri.scheme == "https" && (host.endsWith(".googleusercontent.com") || host.endsWith(".ytimg.com"))) {
                        channelAvatarUrl = url
                        break
                    }
                }
                if (channelAvatarUrl != null) break
            }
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
    }""",
        """    private fun normalizeYouTubeImageUrl(raw: String?): String? {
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
        }
    }""",
        "2-step refreshAccountName with banner and Logcat",
    )

    # 2. AccountRepository.kt: add bannerUrl to AccountState
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountRepository.kt",
        """    val channelId: String? = null,
    val avatarUrl: String? = null,
    val likedVideoIds: Set<String> = emptySet(), // YouTube""",
        """    val channelId: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val likedVideoIds: Set<String> = emptySet(), // YouTube""",
        "AccountState bannerUrl",
    )

    # 3. AccountCacheStore.kt: add bannerUrl to CachedAccount, toJson, fromJson
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountCacheStore.kt",
        """    val channelId: String? = null,
    val avatarUrl: String? = null
)""",
        """    val channelId: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null
)""",
        "CachedAccount bannerUrl",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountCacheStore.kt",
        """        o.put("channelId", c.channelId ?: "")
        o.put("avatar", c.avatarUrl ?: "")
        return o.toString()""",
        """        o.put("channelId", c.channelId ?: "")
        o.put("avatar", c.avatarUrl ?: "")
        o.put("banner", c.bannerUrl ?: "")
        return o.toString()""",
        "AccountCacheStore toJson banner",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountCacheStore.kt",
        """        return CachedAccount(strArr("liked"), strArr("likedMusic"), strArr("subs"), subsFull, strArr("commented"), comments, playlists, pubs, strArr("tags"), o.optLong("lastSync"), o.optString("channelName").ifBlank { null }, o.optString("channelId").ifBlank { null }, o.optString("avatar").ifBlank { null })""",
        """        return CachedAccount(strArr("liked"), strArr("likedMusic"), strArr("subs"), subsFull, strArr("commented"), comments, playlists, pubs, strArr("tags"), o.optLong("lastSync"), o.optString("channelName").ifBlank { null }, o.optString("channelId").ifBlank { null }, o.optString("avatar").ifBlank { null }, o.optString("banner").ifBlank { null })""",
        "AccountCacheStore fromJson banner",
    )

    # 4. CookieAccountRepository.kt: propagate channelId, avatarUrl, bannerUrl
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt",
        """            channelId = cached.channelId ?: cur.channelId,
            avatarUrl = cached.avatarUrl ?: cur.avatarUrl,""",
        """            channelId = Auth.channelId ?: cached.channelId ?: cur.channelId,
            avatarUrl = Auth.channelAvatarUrl ?: cached.avatarUrl ?: cur.avatarUrl,
            bannerUrl = Auth.channelBannerUrl ?: cached.bannerUrl ?: cur.bannerUrl,""",
        "restoreFromCache profile fields",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt",
        """        AccountCacheStore.save(appContext, CachedAccount(s.likedVideoIds, s.likedMusicIds, s.subscribedChannelIds, s.subscribedChannels, s.myCommentedVideoIds, s.myComments, s.myPlaylists, s.myPublishedVideos, s.allTags, s.lastSyncMillis, s.channelName, s.channelId, s.avatarUrl))""",
        """        AccountCacheStore.save(appContext, CachedAccount(s.likedVideoIds, s.likedMusicIds, s.subscribedChannelIds, s.subscribedChannels, s.myCommentedVideoIds, s.myComments, s.myPlaylists, s.myPublishedVideos, s.allTags, s.lastSyncMillis, s.channelName, s.channelId, s.avatarUrl, s.bannerUrl))""",
        "persistCurrent bannerUrl",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt",
        """                stateFlow.value = stateFlow.value.copy(isLoggedIn = true, channelName = Auth.channelName ?: stateFlow.value.channelName, avatarUrl = Auth.channelAvatarUrl ?: stateFlow.value.avatarUrl, likedVideoIds = liked, likedMusicIds = likedMusic, subscribedChannelIds = subs, subscribedChannels = subsFull, myCommentedVideoIds = latestComments.map { it.videoId }.toSet(), myComments = latestComments, myPlaylists = playlists, myPublishedVideos = published, allTags = tags, lastSyncMillis = newSync, connection = ConnectionState.ONLINE, isSyncing = false, lastError = null)""",
        """                stateFlow.value = stateFlow.value.copy(isLoggedIn = true, channelName = Auth.channelName ?: stateFlow.value.channelName, channelId = Auth.channelId ?: stateFlow.value.channelId, avatarUrl = Auth.channelAvatarUrl ?: stateFlow.value.avatarUrl, bannerUrl = Auth.channelBannerUrl ?: stateFlow.value.bannerUrl, likedVideoIds = liked, likedMusicIds = likedMusic, subscribedChannelIds = subs, subscribedChannels = subsFull, myCommentedVideoIds = latestComments.map { it.videoId }.toSet(), myComments = latestComments, myPlaylists = playlists, myPublishedVideos = published, allTags = tags, lastSyncMillis = newSync, connection = ConnectionState.ONLINE, isSyncing = false, lastError = null)""",
        "sync propagate profile fields",
    )

    # 5. AppNavHost.kt: redirect own channelId clicks to Account route (auto-detected from Routes.kt)
    account_route = detect_account_route()
    if account_route:
        replace_exact(
            "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt",
            """                composable<Routes.Artist> { entry ->
                    ScreenSlideIn(fromLeft = false) {
                        val vm: ArtistViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val visit = entry.toRoute<Routes.Artist>()""",
            f"""                composable<Routes.Artist> {{ entry ->
                    val visit = entry.toRoute<Routes.Artist>()
                    if (com.vztechcore.vztune.ui.components.auth.Auth.isLoggedIn &&
                        !com.vztechcore.vztune.ui.components.auth.Auth.channelId.isNullOrBlank() &&
                        visit.id == com.vztechcore.vztune.ui.components.auth.Auth.channelId
                    ) {{
                        LaunchedEffect(visit.id) {{
                            navController.navigate(Routes.{account_route}) {{
                                popUpTo(entry.destination.id) {{ inclusive = true }}
                                launchSingleTop = true
                            }}
                        }}
                        return@composable
                    }}
                    ScreenSlideIn(fromLeft = false) {{
                        val vm: ArtistViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()""",
            f"redirect own channelId to Routes.{account_route}",
            required=False,
        )
    else:
        print("WARN: Could not auto-detect Account route in Routes.kt (add redirect manually once route name is confirmed).")

    print("\nDone! Check Logcat tag 'VzAuth' after connecting your account.")


if __name__ == "__main__":
    main()