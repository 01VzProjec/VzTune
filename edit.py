#!/usr/bin/env python3
"""
fix_account_bugs.py — Corrige 3 bugs na tela de Conta do VzTune:
1. "Vídeos favoritados" (id="LL") dando HTTP 400 INVALID_ARGUMENT
2. "Suas playlists" sem thumbnail, sem badge de quantidade e sem card de canal (ChannelPlaylistCard)
3. Descrição ausente em "Ver canal" + restauração de handle/descrição/multi-conta no Auth.init()

Uso:
  python3 fix_account_bugs.py
  (ou passe o caminho raiz do repositório como primeiro argumento)
"""

from pathlib import Path
import sys


def replace_once(content: str, old: str, new: str, label: str, path: Path) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"[{path}] Esperado 1 ocorrência de '{label}', encontrado {count}")
    return content.replace(old, new, 1)


def ensure_import(content: str, import_line: str, anchor: str, path: Path) -> str:
    if import_line in content:
        return content
    if anchor in content:
        return content.replace(anchor, f"{anchor}\n{import_line}", 1)
    raise RuntimeError(f"[{path}] Âncora de import não encontrada: {anchor}")


def patch_auth(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt"
    text = p.read_text(encoding="utf-8")

    # 1) Restaurar multi-conta, modo anônimo, handle e descrição no init()
    old_init = """    fun init(context: Context) {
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

            session = null
            channelName = null
        }
    }"""

    new_init = """    fun init(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            savedAccounts = loadSavedAccounts(prefs)
            activeAccountId = prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)?.takeIf { it.isNotBlank() }
            isIncognito = prefs.getBoolean(KEY_INCOGNITO, false)
            if (isIncognito) {
                session = null
                channelName = null
                channelId = null
                channelHandle = null
                channelAvatarUrl = null
                channelBannerUrl = null
                channelDescription = null
                return
            }
            val saved = prefs.getString(KEY_COOKIE, null).orEmpty()
            if (saved.isBlank()) return
            val sapisid = sapisidFromHeader(saved) ?: return
            if (!isValidCookieHeader(saved)) return
            session = CookieSession(saved, sapisid)
            channelName = prefs.getString(KEY_CHANNEL, null) ?: "Conta conectada"
            channelId = prefs.getString(KEY_CHANNEL_ID, null)?.takeIf { it.isNotBlank() }
            channelHandle = prefs.getString(KEY_HANDLE, null)?.takeIf { it.isNotBlank() }
            channelAvatarUrl = prefs.getString(KEY_AVATAR, null)?.takeIf { it.isNotBlank() }
            channelBannerUrl = prefs.getString(KEY_BANNER, null)?.takeIf { it.isNotBlank() }
            channelDescription = prefs.getString(KEY_DESCRIPTION, null)?.takeIf { it.isNotBlank() }
            restoreCookiesToWebView(saved)
        } catch (_: Exception) {

            session = null
            channelName = null
        }
    }"""

    text = replace_once(text, old_init, new_init, "Auth.init", p)

    # 2) Expor browseWebAuthenticated(...) usando os cookies + SAPISIDHASH salvos
    old_session_helper = """    internal fun sessionForRepository(): Pair<String, String>? {"""
    new_session_helper = """    internal suspend fun browseWebAuthenticated(browseId: String, params: String? = null): JSONObject? {
        val sess = session ?: return null
        val body = buildWebBody().apply {
            put("browseId", browseId)
            if (!params.isNullOrBlank()) put("params", params)
        }
        return runCatching { postWebInnerTube("browse", sess, body) }
            .onFailure { android.util.Log.w("VzAuth", "browseWebAuthenticated($browseId) falhou: ${it.message}") }
            .getOrNull()
    }

    internal fun sessionForRepository(): Pair<String, String>? {"""

    text = replace_once(text, old_session_helper, new_session_helper, "browseWebAuthenticated", p)

    # 3) Extrair descrição real do canal em refreshAccountName()
    old_banner_block = """            var foundBanner: String? = null
            if (!foundChannelId.isNullOrBlank()) {
                val browseBody = buildWebBody().apply { put("browseId", foundChannelId) }
                val channelRes = runCatching { postWebInnerTube("browse", sess, browseBody) }
                    .onFailure { android.util.Log.w("VzAuth", "browse($foundChannelId) falhou: ${it.message}") }
                    .getOrNull()
                if (session !== sess) return
                val header = channelRes?.optJSONObject("header")"""

    new_banner_block = """            var foundBanner: String? = null
            var foundDescription: String? = null
            if (!foundChannelId.isNullOrBlank()) {
                val browseBody = buildWebBody().apply { put("browseId", foundChannelId) }
                val channelRes = runCatching { postWebInnerTube("browse", sess, browseBody) }
                    .onFailure { android.util.Log.w("VzAuth", "browse($foundChannelId) falhou: ${it.message}") }
                    .getOrNull()
                if (session !== sess) return
                foundDescription = channelRes?.optJSONObject("metadata")
                    ?.optJSONObject("channelMetadataRenderer")
                    ?.optString("description")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: channelRes?.optJSONObject("microformat")
                        ?.optJSONObject("microformatDataRenderer")
                        ?.optString("description")
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                val header = channelRes?.optJSONObject("header")"""

    text = replace_once(text, old_banner_block, new_banner_block, "foundDescription header", p)

    old_desc_fallback = """                        foundBanner = pickLargestThumbnail(bannerSources)
                        if (foundAvatar == null) {"""
    new_desc_fallback = """                        foundBanner = pickLargestThumbnail(bannerSources)
                        if (foundDescription == null) {
                            foundDescription = pageVm.optJSONObject("description")
                                ?.optJSONObject("descriptionPreviewViewModel")
                                ?.optJSONObject("description")
                                ?.optString("content")
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }
                        }
                        if (foundAvatar == null) {"""
    text = replace_once(text, old_desc_fallback, new_desc_fallback, "foundDescription fallback", p)

    old_dup_desc = """            var foundHandle: String? = null
            var foundDescription: String? = null"""
    new_dup_desc = """            var foundHandle: String? = null"""
    text = replace_once(text, old_dup_desc, new_dup_desc, "remove duplicate foundDescription", p)

    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_account_repository(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountRepository.kt"
    text = p.read_text(encoding="utf-8")

    old_data = """data class PlaylistInfo(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val privacy: String = "PRIVATE",
    val videoCount: Int = 0,
    val videoIds: List<String> = emptyList(),
    val thumbnailUrl: String? = null,
    val isMine: Boolean = true
)"""

    new_data = """data class PlaylistInfo(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val privacy: String = "PRIVATE",
    val videoCount: Int = 0,
    val videoIds: List<String> = emptyList(),
    val thumbnailUrl: String? = null,
    val isMine: Boolean = true,
    val owner: String? = null
)"""

    text = replace_once(text, old_data, new_data, "PlaylistInfo.owner", p)
    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_account_cache_store(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountCacheStore.kt"
    text = p.read_text(encoding="utf-8")

    old_to = """        o.put("playlists", JSONArray(c.myPlaylists.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("count", it.videoCount).put("videos", JSONArray(it.videoIds)) }))"""
    new_to = """        o.put("playlists", JSONArray(c.myPlaylists.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("count", it.videoCount).put("videos", JSONArray(it.videoIds)).put("thumb", it.thumbnailUrl ?: "").put("owner", it.owner ?: "") }))"""
    text = replace_once(text, old_to, new_to, "toJson playlists", p)

    old_from = """        val a3 = o.optJSONArray("playlists"); if (a3 != null) for (i in 0 until a3.length()) { val x = a3.getJSONObject(i); val v = mutableListOf<String>(); val va = x.optJSONArray("videos"); if (va != null) for (j in 0 until va.length()) v.add(va.optString(j)); playlists.add(PlaylistInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optInt("count"), v)) }"""
    new_from = """        val a3 = o.optJSONArray("playlists"); if (a3 != null) for (i in 0 until a3.length()) { val x = a3.getJSONObject(i); val v = mutableListOf<String>(); val va = x.optJSONArray("videos"); if (va != null) for (j in 0 until va.length()) v.add(va.optString(j)); playlists.add(PlaylistInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optInt("count"), v, x.optString("thumb").ifBlank { null }, true, x.optString("owner").ifBlank { null })) }"""
    text = replace_once(text, old_from, new_from, "fromJson playlists", p)

    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_cookie_account_repo(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt"
    text = p.read_text(encoding="utf-8")

    text = ensure_import(
        text,
        "import com.vztechcore.vztune.data.youtube.YouTubeChannelParser",
        "import com.vztechcore.vztune.ui.components.auth.Auth",
        p,
    )
    text = ensure_import(
        text,
        "import com.vztechcore.vztune.data.youtube.YouTubePlaylistParser",
        "import com.vztechcore.vztune.data.youtube.YouTubeChannelParser",
        p,
    )

    old_sync_check = """                            if (old != null && old.videoCount == item.videoCount && old.title == item.title) newList.add(old)
                            else newList.add(runCatching { fetchPlaylistDetail(item.id) }.getOrNull() ?: old ?: item)"""
    new_sync_check = """                            val hasFreshMeta = old != null &&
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
                            }"""
    text = replace_once(text, old_sync_check, new_sync_check, "sync playlist cache check", p)

    old_fetch_playlists = """    private suspend fun fetchMyPlaylistsLight(): List<PlaylistInfo> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_liked_playlists") })

        val txt = res.toString(); val re = Regex("\\"playlistId\\"\\\\s*:\\\\s*\\"(PL[A-Za-z0-9_-]+)\\""); val seen = mutableSetOf<String>(); val out = mutableListOf<PlaylistInfo>()
        re.findAll(txt).forEach { if (seen.add(it.groupValues[1])) out.add(PlaylistInfo(it.groupValues[1], "", "", "PRIVATE", 0)) }
        return out
    }
    private suspend fun fetchPlaylistDetail(id: String): PlaylistInfo? {
        return try { val res = postInnerTube("browse", buildBody().apply { put("browseId", "VL$id") }); val ids = collectVideoIds(res); PlaylistInfo(id, "", "", "PRIVATE", ids.size, ids.toList()) } catch (_: Exception) { null }
    }"""

    new_fetch_playlists = """    private suspend fun fetchMyPlaylistsLight(): List<PlaylistInfo> {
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
            val re = Regex("\\"playlistId\\"\\\\s*:\\\\s*\\"(PL[A-Za-z0-9_-]+)\\"")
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
    }"""

    text = replace_once(text, old_fetch_playlists, new_fetch_playlists, "fetchMyPlaylistsLight & fetchPlaylistDetail", p)
    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_media_list_viewmodel(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/medialist/MediaListViewModel.kt"
    text = p.read_text(encoding="utf-8")

    text = ensure_import(
        text,
        "import com.vztechcore.vztune.data.youtube.YouTubePlaylistParser",
        "import com.vztechcore.vztune.data.music.MusicRepository",
        p,
    )
    text = ensure_import(
        text,
        "import com.vztechcore.vztune.ui.components.auth.Auth",
        "import com.vztechcore.vztune.data.youtube.YouTubePlaylistParser",
        p,
    )

    old_branch = """                } else if (isYouTubePlaylistRoute()) {

                    val ytPage = runCatching { musicRepository.browseYouTubePlaylist(route.id) }.getOrNull()
                    if (ytPage != null && ytPage.tracks.isNotEmpty()) {
                        val ch = runCatching { musicRepository.getChannelForPlaylist(route.id) }.getOrNull()
                        _uiState.update {
                            it.copy(
                                isLoading = false, errorMessage = null,
                                title = ytPage.title?.takeIf { v -> v.isNotBlank() } ?: it.title,
                                subtitle = ytPage.owner?.takeIf { n -> n.isNotBlank() } ?: ch?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.subtitle,
                                owner = ytPage.owner?.takeIf { n -> n.isNotBlank() } ?: ch?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.owner,
                                artistId = ytPage.ownerChannelId ?: ch?.channelId ?: it.artistId,
                                ownerAvatarUrl = ch?.avatarUrl ?: it.ownerAvatarUrl,
                                thumbnailUrl = ytPage.coverUrl ?: it.thumbnailUrl,
                                description = ytPage.description ?: it.description,
                                allTracks = ytPage.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isLoading = false, errorMessage = null) }

                        val ytmFallback = runCatching { ytMusicRepository.browsePlaylist(route.id) }.getOrNull()
                        if (ytmFallback != null && ytmFallback.tracks.isNotEmpty()) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false, errorMessage = null,
                                    title = ytmFallback.title ?: it.title,
                                    subtitle = ytmFallback.owner ?: it.subtitle,
                                    owner = ytmFallback.owner ?: it.owner,
                                    artistId = ytmFallback.ownerChannelId ?: it.artistId,
                                    ownerAvatarUrl = ytmFallback.ownerAvatarUrl ?: it.ownerAvatarUrl,
                                    thumbnailUrl = ytmFallback.coverUrl ?: it.thumbnailUrl,
                                    description = ytmFallback.description ?: it.description,
                                    allTracks = ytmFallback.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                                )
                            }
                        } else {
                            _uiState.update { it.copy(isLoading = false, errorMessage = "Não foi possível carregar esta playlist.") }
                        }
                    }"""

    new_branch = """                } else if (isYouTubePlaylistRoute()) {
                    val isLikedPlaylist = route.id == "LL" || route.id == "VLLL"
                    val browseId = if (route.id.startsWith("VL")) route.id else "VL${route.id}"

                    val authPage = if (Auth.isLoggedIn && (isLikedPlaylist || route.id.startsWith("PL"))) {
                        val authJson = runCatching { Auth.browseWebAuthenticated(browseId) }.getOrNull()
                        if (authJson != null) {
                            runCatching {
                                YouTubePlaylistParser.parsePlaylistPage(
                                    authJson,
                                    ownerFallback = Auth.channelName.orEmpty(),
                                )
                            }.getOrNull()
                        } else null
                    } else null

                    if (authPage != null && authPage.tracks.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                isLoading = false, errorMessage = null,
                                title = if (isLikedPlaylist) "Vídeos favoritados" else authPage.title?.takeIf { v -> v.isNotBlank() } ?: it.title,
                                subtitle = authPage.owner?.takeIf { n -> n.isNotBlank() } ?: it.subtitle,
                                owner = authPage.owner?.takeIf { n -> n.isNotBlank() } ?: it.owner,
                                artistId = authPage.ownerChannelId ?: Auth.channelId ?: it.artistId,
                                ownerAvatarUrl = Auth.channelAvatarUrl ?: it.ownerAvatarUrl,
                                thumbnailUrl = authPage.coverUrl ?: it.thumbnailUrl,
                                description = authPage.description ?: it.description,
                                allTracks = authPage.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                            )
                        }
                    } else if (isLikedPlaylist) {
                        val msg = if (!Auth.isLoggedIn) {
                            "Conecte sua conta para ver seus vídeos favoritados."
                        } else {
                            "Não foi possível carregar seus vídeos favoritados."
                        }
                        _uiState.update { it.copy(isLoading = false, errorMessage = msg) }
                    } else {
                        val ytPage = runCatching { musicRepository.browseYouTubePlaylist(route.id) }.getOrNull()
                        if (ytPage != null && ytPage.tracks.isNotEmpty()) {
                            val ch = runCatching { musicRepository.getChannelForPlaylist(route.id) }.getOrNull()
                            _uiState.update {
                                it.copy(
                                    isLoading = false, errorMessage = null,
                                    title = ytPage.title?.takeIf { v -> v.isNotBlank() } ?: it.title,
                                    subtitle = ytPage.owner?.takeIf { n -> n.isNotBlank() } ?: ch?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.subtitle,
                                    owner = ytPage.owner?.takeIf { n -> n.isNotBlank() } ?: ch?.channelName?.takeIf { n -> n.isNotBlank() } ?: it.owner,
                                    artistId = ytPage.ownerChannelId ?: ch?.channelId ?: it.artistId,
                                    ownerAvatarUrl = ch?.avatarUrl ?: it.ownerAvatarUrl,
                                    thumbnailUrl = ytPage.coverUrl ?: it.thumbnailUrl,
                                    description = ytPage.description ?: it.description,
                                    allTracks = ytPage.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                                )
                            }
                        } else {
                            _uiState.update { it.copy(isLoading = false, errorMessage = null) }

                            val ytmFallback = runCatching { ytMusicRepository.browsePlaylist(route.id) }.getOrNull()
                            if (ytmFallback != null && ytmFallback.tracks.isNotEmpty()) {
                                _uiState.update {
                                    it.copy(
                                        isLoading = false, errorMessage = null,
                                        title = ytmFallback.title ?: it.title,
                                        subtitle = ytmFallback.owner ?: it.subtitle,
                                        owner = ytmFallback.owner ?: it.owner,
                                        artistId = ytmFallback.ownerChannelId ?: it.artistId,
                                        ownerAvatarUrl = ytmFallback.ownerAvatarUrl ?: it.ownerAvatarUrl,
                                        thumbnailUrl = ytmFallback.coverUrl ?: it.thumbnailUrl,
                                        description = ytmFallback.description ?: it.description,
                                        allTracks = ytmFallback.tracks.distinctBy { tr -> "${tr.source}_${tr.id}" },
                                    )
                                }
                            } else {
                                _uiState.update { it.copy(isLoading = false, errorMessage = "Não foi possível carregar esta playlist.") }
                            }
                        }
                    }"""

    text = replace_once(text, old_branch, new_branch, "isYouTubePlaylistRoute", p)
    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_account_screen(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt"
    text = p.read_text(encoding="utf-8")

    text = ensure_import(
        text,
        "import com.vztechcore.vztune.core.domain.music.Playlist",
        "import androidx.compose.ui.platform.LocalContext",
        p,
    )
    text = ensure_import(
        text,
        "import com.vztechcore.vztune.core.domain.music.Source",
        "import com.vztechcore.vztune.core.domain.music.Playlist",
        p,
    )
    text = ensure_import(
        text,
        "import com.vztechcore.vztune.ui.components.cards.ChannelPlaylistCard",
        "import com.vztechcore.vztune.core.domain.music.Source",
        p,
    )

    old_item = """                items(account.myPlaylists, key = { it.id }) { playlist ->
                    HorizontalPlaylistCard(
                        playlist = playlist,
                        onClick = { onOpenPlaylist(playlist) },
                    )
                }"""

    new_item = """                items(account.myPlaylists, key = { it.id }) { playlist ->
                    ChannelPlaylistCard(
                        playlist = Playlist(
                            id = playlist.id,
                            title = playlist.title.ifBlank { "Playlist" },
                            owner = playlist.owner?.takeIf { it.isNotBlank() } ?: account.channelName,
                            thumbnailUrl = playlist.thumbnailUrl,
                            trackCount = playlist.videoCount.takeIf { it > 0 },
                            source = Source.YOUTUBE,
                        ),
                        onClick = { onOpenPlaylist(playlist) },
                        onMoreClick = { onOpenPlaylist(playlist) },
                    )
                }"""

    text = replace_once(text, old_item, new_item, "ChannelPlaylistCard in AccountScreen", p)
    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def main() -> None:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(".").resolve()
    patch_auth(root)
    patch_account_repository(root)
    patch_account_cache_store(root)
    patch_cookie_account_repo(root)
    patch_media_list_viewmodel(root)
    patch_account_screen(root)
    print("\nTodos os 6 arquivos foram atualizados com sucesso!")


if __name__ == "__main__":
    main()