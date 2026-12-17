// Copyright (C) 2026 VzTechCore
// Cache em disco do AccountRepository. SharedPreferences simples, igual VzAuth.
// Salva: curtidos, inscritos, comentarios meus, hora do ultimo sync, nome do canal.
// Nao salva cookie nem senha. Cookie continua so no VzAuth (vztune_web_auth).
package com.vztechcore.vztune.ui.components.text

import android.content.Context

data class CachedAccount(
    val likedVideoIds: Set<String> = emptySet(),
    val subscribedChannelIds: Set<String> = emptySet(),
    val myCommentedVideoIds: Set<String> = emptySet(),
    val lastSyncMillis: Long = 0L,
    val channelName: String? = null
)

object AccountCacheStore {
    private const val PREFS = "vztune_account_cache"
    private const val KEY_LIKED = "liked_ids"
    private const val KEY_SUBS = "subscribed_ids"
    private const val KEY_COMMENTED = "commented_ids"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val KEY_CHANNEL_NAME = "channel_name"

    fun load(context: Context): CachedAccount {
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            CachedAccount(
                likedVideoIds = prefs.getStringSet(KEY_LIKED, emptySet())?.toSet().orEmpty(),
                subscribedChannelIds = prefs.getStringSet(KEY_SUBS, emptySet())?.toSet().orEmpty(),
                myCommentedVideoIds = prefs.getStringSet(KEY_COMMENTED, emptySet())?.toSet().orEmpty(),
                lastSyncMillis = prefs.getLong(KEY_LAST_SYNC, 0L),
                channelName = prefs.getString(KEY_CHANNEL_NAME, null)
            )
        } catch (_: Exception) {
            CachedAccount()
        }
    }

    fun saveSnapshot(
        context: Context,
        liked: Set<String>,
        subscribed: Set<String>,
        commented: Set<String>,
        lastSyncMillis: Long,
        channelName: String?
    ) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putStringSet(KEY_LIKED, liked.toSet())
                .putStringSet(KEY_SUBS, subscribed.toSet())
                .putStringSet(KEY_COMMENTED, commented.toSet())
                .putLong(KEY_LAST_SYNC, lastSyncMillis)
                .putString(KEY_CHANNEL_NAME, channelName)
                .apply()
        } catch (_: Exception) {
        }
    }

    /**
     * Salva depois de um like / inscrever feito no VzAuth.
     * Preserva lastSync antigo: acao nao e sync completo, nao zera o TTL.
     */
    fun saveActions(
        context: Context,
        liked: Map<String, Boolean>,
        subscriptions: Map<String, Boolean>,
        channelName: String?
    ) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastSync = prefs.getLong(KEY_LAST_SYNC, 0L)
            val commented = prefs.getStringSet(KEY_COMMENTED, emptySet())?.toSet().orEmpty()
            val likedIds = liked.filterValues { it }.keys.toSet()
            val subIds = subscriptions.filterValues { it }.keys.toSet()
            saveSnapshot(context, likedIds, subIds, commented, lastSync, channelName)
        } catch (_: Exception) {
        }
    }

    fun clear(context: Context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (_: Exception) {
        }
    }
}
