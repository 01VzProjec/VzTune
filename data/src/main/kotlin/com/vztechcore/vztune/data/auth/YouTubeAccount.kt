/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import java.util.UUID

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
