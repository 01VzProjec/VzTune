// Copyright (C) 2026 VzTechCore - Vtzin x
// Private storage for cookie accounts. Plain app-private
// SharedPreferences on purpose: the app already has a
// preferencesDataStore delegate for settings, no collision here.
package com.vztechcore.vztune.data.auth

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeAuthStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _accounts = MutableStateFlow<List<YouTubeAccount>>(loadAccounts())
    val accounts: Flow<List<YouTubeAccount>> = _accounts.asStateFlow()
    private val _activeId = MutableStateFlow<String?>(prefs.getString(KEY_ACTIVE_ID, null))
    val activeId: Flow<String?> = _activeId.asStateFlow()
    val activeAccount: Flow<YouTubeAccount?> =
        combine(_accounts, _activeId) { list, id ->
            if (id == null) null else list.firstOrNull { it.id == id } ?: list.firstOrNull()
        }
    fun currentAccounts(): List<YouTubeAccount> = _accounts.value
    fun currentActive(): YouTubeAccount? {
        val list = _accounts.value
        val id = _activeId.value
        return if (id == null) null else list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }
    @Synchronized
    fun saveAccount(account: YouTubeAccount): YouTubeAccount {
        val current = _accounts.value.toMutableList()
        val byId = current.indexOfFirst { it.id == account.id }
        val byChannel = if (account.channelId != null) {
            current.indexOfFirst { it.channelId == account.channelId && it.id != account.id }
        } else -1
        when {
            byId >= 0 -> current[byId] = account
            byChannel >= 0 -> {
                val merged = account.copy(id = current[byChannel].id)
                current[byChannel] = merged
                persist(current, merged.id)
                _accounts.value = current
                return merged
            }
            else -> current.add(0, account)
        }
        persist(current, account.id)
        _accounts.value = current
        return account
    }
    @Synchronized
    fun updateAccount(account: YouTubeAccount) {
        val current = _accounts.value.toMutableList()
        val index = current.indexOfFirst { it.id == account.id }
        if (index < 0) return
        current[index] = account
        persist(current, _activeId.value)
        _accounts.value = current
    }
    @Synchronized
    fun setActive(id: String?) {
        _activeId.value = id
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
        if (id != null && _accounts.value.none { it.id == id }) {
            _activeId.value = _accounts.value.firstOrNull()?.id
            prefs.edit().putString(KEY_ACTIVE_ID, _activeId.value).apply()
        }
    }
    @Synchronized
    fun removeAccount(id: String) {
        val current = _accounts.value.filterNot { it.id == id }
        val nextActive = if (_activeId.value == id) current.firstOrNull()?.id else _activeId.value
        persist(current, nextActive)
        _accounts.value = current
        _activeId.value = nextActive
    }
    @Synchronized
    fun clearAll() {
        persist(emptyList(), null)
        _accounts.value = emptyList()
        _activeId.value = null
    }
    fun isAutoSyncEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC, true)
    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }
    private fun persist(accounts: List<YouTubeAccount>, activeId: String?) {
        val array = JSONArray()
        for (account in accounts) array.put(account.toJson())
        prefs.edit().putString(KEY_ACCOUNTS_JSON, array.toString()).putString(KEY_ACTIVE_ID, activeId).apply()
    }
    private fun loadAccounts(): List<YouTubeAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    array.getJSONObject(i).toAccount()?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }
    private fun YouTubeAccount.toJson(): JSONObject {
        val cookiesJson = JSONObject()
        for ((k, v) in cookies) cookiesJson.put(k, v)
        return JSONObject()
            .put("id", id).put("channelId", channelId).put("channelName", channelName)
            .put("handle", handle).put("avatarUrl", avatarUrl).put("email", email)
            .put("cookies", cookiesJson).put("visitorData", visitorData)
            .put("authUser", authUser).put("pageId", pageId)
            .put("createdAtMs", createdAtMs).put("lastValidatedAtMs", lastValidatedAtMs)
            .put("lastError", lastError)
    }
    private fun JSONObject.toAccount(): YouTubeAccount? = runCatching {
        val cookiesJson = optJSONObject("cookies") ?: JSONObject()
        val cookies = mutableMapOf<String, String>()
        val keys = cookiesJson.keys()
        while (keys.hasNext()) { val k = keys.next(); cookies[k] = cookiesJson.optString(k, "") }
        YouTubeAccount(
            id = optString("id"),
            channelId = optString("channelId").takeIf { it.isNotBlank() },
            channelName = optString("channelName").takeIf { it.isNotBlank() } ?: "Conta do YouTube",
            handle = optString("handle").takeIf { it.isNotBlank() },
            avatarUrl = optString("avatarUrl").takeIf { it.isNotBlank() },
            email = optString("email").takeIf { it.isNotBlank() },
            cookies = cookies,
            visitorData = optString("visitorData").takeIf { it.isNotBlank() },
            authUser = optString("authUser").takeIf { it.isNotBlank() },
            pageId = optString("pageId").takeIf { it.isNotBlank() },
            createdAtMs = optLong("createdAtMs", System.currentTimeMillis()),
            lastValidatedAtMs = optLong("lastValidatedAtMs", 0L).takeIf { it > 0L },
            lastError = optString("lastError").takeIf { it.isNotBlank() },
        )
    }.getOrNull()
    private companion object {
        const val PREFS_NAME = "vztune_youtube_cookie_auth"
        const val KEY_ACCOUNTS_JSON = "cookie_accounts_json"
        const val KEY_ACTIVE_ID = "cookie_active_account_id"
        const val KEY_AUTO_SYNC = "cookie_auto_sync_library"
    }
}
