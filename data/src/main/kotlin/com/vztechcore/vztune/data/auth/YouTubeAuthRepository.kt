/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeAuthRepository @Inject constructor(
    private val store: YouTubeAuthStore,
    private val innerTube: AuthenticatedInnerTube,
) {
    val accounts: Flow<List<YouTubeAccount>> = store.accounts
    val activeAccount: Flow<YouTubeAccount?> = store.activeAccount
    fun currentAccounts(): List<YouTubeAccount> = store.currentAccounts()
    fun currentActive(): YouTubeAccount? = store.currentActive()
    fun isAutoSyncEnabled(): Boolean = store.isAutoSyncEnabled()
    fun setAutoSyncEnabled(enabled: Boolean) = store.setAutoSyncEnabled(enabled)

    fun parseCookies(raw: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        for (part in raw.split(";")) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val eq = trimmed.indexOf('=')
            if (eq <= 0) continue
            val key = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim().removeSurrounding("\"")
            if (key.isNotEmpty() && value.isNotEmpty()) out[key] = value
        }
        return out
    }

    suspend fun loginWithCookies(rawCookies: String): YouTubeAccount {
        val cookies = parseCookies(rawCookies)
        val temp = YouTubeAccount(channelName = "Conta do YouTube", cookies = cookies)
        if (!temp.hasRequiredCookies()) {
            throw IllegalArgumentException(
                "Cookie incompleto. Falta SID, SAPISID ou __Secure-1PSID / __Secure-3PSID. " +
                    "Entre pelo WebView do app em vez de colar a mao.",
            )
        }

        val probe = innerTube.post("browse", temp) { it.put("browseId", "FEsubscriptions") }
        val visitor = innerTube.extractVisitorData(probe)
        val (name, handle, avatar, channelId) = parseAccountProfile(probe, cookies)
        val account = temp.copy(
            channelId = channelId,
            channelName = name,
            handle = handle,
            avatarUrl = avatar,
            visitorData = visitor ?: temp.visitorData,
        ).copyValidated(visitor)
        return store.saveAccount(account)
    }

    suspend fun validate(account: YouTubeAccount): Boolean {
        return try {
            val probe = innerTube.post("browse", account) { it.put("browseId", "FEsubscriptions") }
            val visitor = innerTube.extractVisitorData(probe)
            store.updateAccount(account.copyValidated(visitor))
            true
        } catch (e: AuthExpiredException) {
            store.updateAccount(account.copyWithValidationError(e.message))
            false
        } catch (e: Exception) {
            store.updateAccount(account.copyWithValidationError(e.message))
            false
        }
    }

    fun switchAccount(id: String) = store.setActive(id)
    fun logout(id: String) = store.removeAccount(id)
    fun logoutAll() = store.clearAll()

    private fun parseAccountProfile(
        json: JSONObject,
        cookies: Map<String, String>,
    ): Profile {
        var name = "Conta do YouTube"
        var handle: String? = null
        var avatar: String? = null
        var channelId: String? = null

        val found = findFirst(json) { obj ->
            obj.has("channelRenderer") || obj.has("simpleText") || obj.has("avatar")
        }
        if (found != null) {
            val renderer = found.optJSONObject("channelRenderer")
            if (renderer != null) {
                channelId = renderer.optString("channelId").takeIf { it.isNotBlank() }
                name = textOf(renderer.optJSONObject("title")).takeIf { it.isNotBlank() } ?: name
                avatar = thumbnailOf(renderer.optJSONObject("thumbnail"))
            }
        }

        cookies["SAPISID"]?.let {  }
        return Profile(name, handle, avatar, channelId)
    }

    private data class Profile(
        val name: String,
        val handle: String?,
        val avatarUrl: String?,
        val channelId: String?,
    )

    internal fun textOf(obj: JSONObject?): String {
        if (obj == null) return ""
        if (obj.has("simpleText")) return obj.optString("simpleText", "")
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) sb.append(runs.optJSONObject(i)?.optString("text", ""))
        return sb.toString()
    }

    internal fun thumbnailOf(obj: JSONObject?): String? {
        if (obj == null) return null
        val thumbs = obj.optJSONArray("thumbnails") ?: return null
        if (thumbs.length() == 0) return null
        return thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
    }

    internal fun findFirst(root: Any, predicate: (JSONObject) -> Boolean): JSONObject? {
        when (root) {
            is JSONObject -> {
                if (predicate(root)) return root
                val keys = root.keys()
                while (keys.hasNext()) {
                    val value = root.opt(keys.next()) ?: continue
                    findFirst(value, predicate)?.let { return it }
                }
            }
            is org.json.JSONArray -> {
                for (i in 0 until root.length()) {
                    val value = root.opt(i) ?: continue
                    findFirst(value, predicate)?.let { return it }
                }
            }
        }
        return null
    }
}
