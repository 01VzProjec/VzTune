#!/usr/bin/env python3
"""
Patch script for VzTune:
Fixes WebView cookie capture, SAPISIDHASH/1PHASH/3PHASH generation,
InnerTube WEB_REMIX headers, and YouTube Music browseIds.
Inspired by SimpMusic's auth flow and Issue #2944 findings.

Usage:
    python3 edit.py
"""
from pathlib import Path
import sys


def replace_exact(rel_path: str, old: str, new: str, label: str) -> None:
    path = Path(rel_path)
    if not path.is_file():
        print(f"ERROR: File not found: {rel_path}")
        sys.exit(1)
    content = path.read_text(encoding="utf-8")
    count = content.count(old)
    if count != 1:
        print(f"ERROR: Expected 1 match for [{label}] in {rel_path}, found {count}.")
        sys.exit(1)
    path.write_text(content.replace(old, new, 1), encoding="utf-8")
    print(f"OK: {rel_path} ({label})")


def main() -> None:
    # 1. SapisidHash.kt: add authorizationHeader supporting SAPISID, __Secure-1PAPISID, __Secure-3PAPISID
    replace_exact(
        "data/src/main/kotlin/com/vztechcore/vztune/data/auth/SapisidHash.kt",
        """object SapisidHash {
    fun header(sapisid: String, origin: String): String {
        val ts = System.currentTimeMillis() / 1000L
        return "${ts}_${sha1Hex("$ts $sapisid $origin")}"
    }""",
        """object SapisidHash {
    fun header(sapisid: String, origin: String): String {
        val ts = System.currentTimeMillis() / 1000L
        return "${ts}_${sha1Hex("$ts $sapisid $origin")}"
    }

    /**
     * Builds the full Authorization header containing all applicable hashes
     * (SAPISIDHASH, SAPISID1PHASH, SAPISID3PHASH) for modern YouTube cookies.
     */
    fun authorizationHeader(cookies: Map<String, String>, origin: String): String? {
        val ts = System.currentTimeMillis() / 1000L
        val parts = mutableListOf<String>()
        val sapisid = cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"] ?: cookies["__Secure-1PAPISID"]
        if (!sapisid.isNullOrBlank()) {
            parts.add("SAPISIDHASH ${ts}_${sha1Hex("$ts $sapisid $origin")}")
        }
        cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let {
            parts.add("SAPISID1PHASH ${ts}_${sha1Hex("$ts $it $origin")}")
        }
        cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let {
            parts.add("SAPISID3PHASH ${ts}_${sha1Hex("$ts $it $origin")}")
        }
        return if (parts.isEmpty()) null else parts.joinToString(" ")
    }""",
        "add authorizationHeader",
    )

    # 2. YouTubeAccount.kt: fallback across __Secure-3PAPISID / SAPISID / __Secure-1PAPISID
    replace_exact(
        "data/src/main/kotlin/com/vztechcore/vztune/data/auth/YouTubeAccount.kt",
        """    val sapisid: String? get() = cookies["SAPISID"]
    val sid: String? get() = cookies["SID"]
    val secure1psid: String? get() = cookies["__Secure-1PSID"]
    val secure3psid: String? get() = cookies["__Secure-3PSID"]
    fun hasRequiredCookies(): Boolean =
        !sapisid.isNullOrBlank() && !sid.isNullOrBlank() &&
            (!secure1psid.isNullOrBlank() || !secure3psid.isNullOrBlank())""",
        """    val sapisid: String?
        get() = cookies["__Secure-3PAPISID"] ?: cookies["SAPISID"] ?: cookies["__Secure-1PAPISID"]
    val sid: String? get() = cookies["SID"]
    val secure1psid: String? get() = cookies["__Secure-1PSID"]
    val secure3psid: String? get() = cookies["__Secure-3PSID"]
    fun hasRequiredCookies(): Boolean =
        !sapisid.isNullOrBlank() && (
            !sid.isNullOrBlank() ||
                !cookies["LOGIN_INFO"].isNullOrBlank() ||
                !cookies["HSID"].isNullOrBlank() ||
                !cookies["SSID"].isNullOrBlank() ||
                !secure1psid.isNullOrBlank() ||
                !secure3psid.isNullOrBlank()
            )""",
        "modern cookie fallback",
    )

    # 3. AuthenticatedInnerTube.kt: full Authorization header + omit blank X-Goog-PageId
    replace_exact(
        "data/src/main/kotlin/com/vztechcore/vztune/data/auth/AuthenticatedInnerTube.kt",
        """        val sapisid = account.sapisid
            ?: throw AuthExpiredException("Cookie incompleto: falta SAPISID.")
        val request = Request.Builder()
            .url("$base/$endpoint?key=$apiKey&prettyPrint=false")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .header("Accept-Language", "pt-BR,pt;q=0.9")
            .header("Cookie", account.cookieHeader())
            .header("Authorization", "SAPISIDHASH ${SapisidHash.header(sapisid, origin)}")
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .header("User-Agent", USER_AGENT)
            .header("X-Goog-AuthUser", account.authUser ?: "0")
            .header("X-Goog-PageId", account.pageId ?: "")
            .header("X-YouTube-Client-Name", if (useMusic) "67" else "1")
            .header("X-YouTube-Client-Version", if (useMusic) MUSIC_CLIENT_VERSION else YOUTUBE_CLIENT_VERSION)
            .header("X-Goog-Api-Format-Version", "2")
            .build()""",
        """        val authHeader = SapisidHash.authorizationHeader(account.cookies, origin)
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
        val request = requestBuilder.build()""",
        "full auth header and optional pageId",
    )

    # 4. LoginWebView.kt: wait for YouTube Music / YouTube landing URL, flush cookies, merge both domains
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/LoginWebView.kt",
        """    fun checkCookies(view: WebView) {
        if (saved) return
        val cm = CookieManager.getInstance()
        val music = try { cm.getCookie("https://music.youtube.com") } catch (_: Exception) { null }
        val musicOk = Auth.isValidCookieHeader(music)
        // SO Music. Nao tenta carregar youtube.com, nao troca de WebView.
        // O cookie do Music ja e do dominio .youtube.com, vale pros dois.
        if (musicOk) {
            saved = true
            if (Auth.saveCookies(context, music, music)) {
                scope.launch {
                    try { Auth.refreshAccountName(context) } catch (_: Exception) { }
                    onLoginSuccess()
                }
            } else {
                saved = false
                errorMsg = "Nao foi possivel salvar os cookies. Tente logar de novo."
            }
        }
    }""",
        """    fun checkCookies(view: WebView, currentUrl: String?) {
        if (saved) return
        val url = currentUrl.orEmpty()
        // Espera o redirect final cair no YouTube Music / YouTube (estilo SimpMusic).
        val onTargetDomain = url.startsWith("https://music.youtube.com") ||
            url.startsWith("https://www.youtube.com")
        if (!onTargetDomain) return
        val cm = CookieManager.getInstance()
        try { cm.flush() } catch (_: Exception) { }
        val music = try { cm.getCookie("https://music.youtube.com") } catch (_: Exception) { null }
        val youtube = try { cm.getCookie("https://www.youtube.com") } catch (_: Exception) { null }
        val merged = Auth.mergeCookieHeaders(music, youtube)
        if (Auth.isValidCookieHeader(merged)) {
            saved = true
            if (Auth.saveCookies(context, music, youtube)) {
                scope.launch {
                    try { Auth.refreshAccountName(context) } catch (_: Exception) { }
                    onLoginSuccess()
                }
            } else {
                saved = false
                errorMsg = "Nao foi possivel salvar os cookies. Tente logar de novo."
            }
        }
    }""",
        "wait for landing URL and merge cookies",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/LoginWebView.kt",
        """                            checkCookies(view)""",
        """                            checkCookies(view, url)""",
        "pass current url to checkCookies",
    )

    # 5. Auth.kt: bump WEB_REMIX_VERSION/UA, add multi-hash Authorization, fix X-YouTube-Client-Name & format version
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """    private const val WEB_REMIX_VERSION = "1.20250616.01.00"
    private const val WEB_REMIX_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/74.0.3729.157 Safari/537.36\"""",
        """    private const val WEB_REMIX_VERSION = "1.20261120.01.00"
    private const val WEB_REMIX_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36\"""",
        "bump WEB_REMIX version and UA",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """    private fun sapisidHash(sapisid: String, origin: String): String {
        val ts = System.currentTimeMillis() / 1000L
        return "${ts}_${sha1Hex("$ts $sapisid $origin")}"
    }""",
        """    private fun sapisidHash(sapisid: String, origin: String): String {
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
    }""",
        "add authorizationHeader helper",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        """                conn.setRequestProperty("X-Goog-Api-Format-Version", "1")
                conn.setRequestProperty("X-YouTube-Client-Name", "WEB_REMIX")
                conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
                conn.setRequestProperty("X-Origin", ORIGIN)
                conn.setRequestProperty("x-origin", ORIGIN)
                conn.setRequestProperty("Origin", ORIGIN)
                conn.setRequestProperty("Referer", "https://music.youtube.com/")
                conn.setRequestProperty("Cookie", sess.cookieHeader)
                conn.setRequestProperty("Authorization", "SAPISIDHASH ${sapisidHash(sess.sapisid, ORIGIN)}")""",
        """                conn.setRequestProperty("X-Goog-Api-Format-Version", "2")
                conn.setRequestProperty("X-YouTube-Client-Name", "67")
                conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
                conn.setRequestProperty("X-Origin", ORIGIN)
                conn.setRequestProperty("Origin", ORIGIN)
                conn.setRequestProperty("Referer", "https://music.youtube.com/")
                conn.setRequestProperty("Cookie", sess.cookieHeader)
                conn.setRequestProperty("Authorization", authorizationHeader(sess.cookieHeader, sess.sapisid, ORIGIN))""",
        "fix InnerTube headers in Auth.kt",
    )

    # 6. CookieAccountRepository.kt: fix headers, multi-hash Authorization, and WEB_REMIX browseIds
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt",
        """        private const val WEB_REMIX_VERSION = "1.20250616.01.00"
        private const val WEB_REMIX_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/74.0.3729.157 Safari/537.36\"""",
        """        private const val WEB_REMIX_VERSION = "1.20261120.01.00"
        private const val WEB_REMIX_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36\"""",
        "bump WEB_REMIX version and UA",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt",
        """            conn.setRequestProperty("X-Goog-Api-Format-Version", "1"); conn.setRequestProperty("X-YouTube-Client-Name", "WEB_REMIX"); conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
            conn.setRequestProperty("X-Origin", ORIGIN); conn.setRequestProperty("Origin", ORIGIN); conn.setRequestProperty("Referer", "https://music.youtube.com/")
            conn.setRequestProperty("Cookie", cookieHeader); conn.setRequestProperty("Authorization", "SAPISIDHASH ${sapisidHash(sapisid, ORIGIN)}")""",
        """            conn.setRequestProperty("X-Goog-Api-Format-Version", "2"); conn.setRequestProperty("X-YouTube-Client-Name", "67"); conn.setRequestProperty("X-YouTube-Client-Version", WEB_REMIX_VERSION)
            conn.setRequestProperty("X-Origin", ORIGIN); conn.setRequestProperty("Origin", ORIGIN); conn.setRequestProperty("Referer", "https://music.youtube.com/")
            conn.setRequestProperty("Cookie", cookieHeader); conn.setRequestProperty("Authorization", Auth.authorizationHeader(cookieHeader, sapisid, ORIGIN))""",
        "fix InnerTube headers in CookieAccountRepository.kt",
    )

    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt",
        """    private suspend fun fetchLiked(): Set<String> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FElibrary"); put("playlistId", "LL") })
        return collectVideoIds(res)
    }
    private suspend fun fetchLikedMusic(): Set<String> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_liked") })
        val ids = collectVideoIds(res); return ids
    }
    private suspend fun fetchMyPlaylistsLight(): List<PlaylistInfo> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FElibrary") })""",
        """    private suspend fun fetchLiked(): Set<String> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "VLLL") })
        return collectVideoIds(res)
    }
    private suspend fun fetchLikedMusic(): Set<String> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_liked_videos") })
        val ids = collectVideoIds(res); return ids
    }
    private suspend fun fetchMyPlaylistsLight(): List<PlaylistInfo> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "FEmusic_liked_playlists") })""",
        "fix WEB_REMIX browseIds",
    )

    print("\nAll patches applied successfully!")


if __name__ == "__main__":
    main()