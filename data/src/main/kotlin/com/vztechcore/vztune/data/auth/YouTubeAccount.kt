// Copyright (C) 2026 VzTechCore - Vtzin x
// YouTube cookie account model. English code, Portuguese UI strings
// live in the screens, never here.
package com.vztechcore.vztune.data.auth

import java.util.UUID

/**
 * One YouTube account signed in with cookies (WebView login).
 * Separate from the old OAuth account in Auth, which keeps working
 * untouched. This model only holds what InnerTube needs: the cookie
 * jar + the channel identity shown in the UI.
 * SECURITY: [cookies] works like a password. Stored only in
 * app-private SharedPreferences, never logged, never put in a Bundle,
 * never sent anywhere except *.youtube.com / *.google.com via
 * AuthenticatedInnerTube.
 */
data class YouTubeAccount(
    val id: String = UUID.randomUUID().toString(),
    val channelId: String? = null,
    val channelName: String = "Conta do YouTube",
    val handle: String? = null,
    val avatarUrl: String? = null,
    val email: String? = null,
    val cookies: Map<String, String> = emptyMap(),
    val visitorData: String? = null,
    val authUser: String? = null,
    val pageId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastValidatedAtMs: Long? = null,
    val lastError: String? = null,
) {
    val sapisid: String?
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
            )
    fun cookieHeader(): String =
        cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
    fun displayName(): String = handle?.takeIf { it.isNotBlank() } ?: channelName
    fun copyWithValidationError(error: String?): YouTubeAccount =
        copy(lastError = error, lastValidatedAtMs = System.currentTimeMillis())
    fun copyValidated(visitorData: String? = null): YouTubeAccount =
        copy(lastError = null, lastValidatedAtMs = System.currentTimeMillis(), visitorData = visitorData ?: this.visitorData)
}
