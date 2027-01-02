/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import com.vztechcore.vztune.ui.components.auth.Auth

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CachedAccount(
    val likedVideoIds: Set<String> = emptySet(),
    val likedMusicIds: Set<String> = emptySet(),
    val subscribedChannelIds: Set<String> = emptySet(),
    val subscribedChannels: List<SubscribedChannel> = emptyList(),
    val myCommentedVideoIds: Set<String> = emptySet(),
    val myComments: List<MyCommentInfo> = emptyList(),
    val myPlaylists: List<PlaylistInfo> = emptyList(),
    val myPublishedVideos: List<PublishedVideoInfo> = emptyList(),
    val allTags: Set<String> = emptySet(),
    val lastSyncMillis: Long = 0L,
    val channelName: String? = null,
    val channelId: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null
)

object AccountCacheStore {
    private const val PREFS = "vztune_account_cache"
    private const val KEY_JSON_LEGACY = "account_json_v2"
    private const val KEY_PREFIX = "account_json_v3_"

    private const val KEY_LIKED = "liked_ids"
    private const val KEY_SUBS = "subscribed_ids"
    private const val KEY_COMMENTED = "commented_ids"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val KEY_CHANNEL_NAME = "channel_name"

    private fun keyFor(accountId: String): String {
        val clean = accountId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "$KEY_PREFIX$clean"
    }

    fun load(context: Context): CachedAccount {
        return load(context, Auth.activeAccountKey.value)
    }

    fun load(context: Context, accountId: String?): CachedAccount {
        if (accountId.isNullOrBlank()) return CachedAccount()
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val scopedKey = keyFor(accountId)
            val json = prefs.getString(scopedKey, null)
            if (!json.isNullOrBlank()) return fromJson(json)

            // Migração automática do cache v2 legado apenas para a primeira conta que carregar
            val legacy = prefs.getString(KEY_JSON_LEGACY, null)
            if (!legacy.isNullOrBlank()) {
                val migrated = fromJson(legacy)
                if (migrated.channelId.isNullOrBlank() || migrated.channelId == accountId) {
                    prefs.edit()
                        .putString(scopedKey, legacy)
                        .remove(KEY_JSON_LEGACY)
                        .apply()
                    return migrated
                }
            }

            if (prefs.contains(KEY_LIKED) || prefs.contains(KEY_SUBS)) {
                val old = CachedAccount(
                    likedVideoIds = prefs.getStringSet(KEY_LIKED, emptySet())?.toSet().orEmpty(),
                    subscribedChannelIds = prefs.getStringSet(KEY_SUBS, emptySet())?.toSet().orEmpty(),
                    myCommentedVideoIds = prefs.getStringSet(KEY_COMMENTED, emptySet())?.toSet().orEmpty(),
                    lastSyncMillis = prefs.getLong(KEY_LAST_SYNC, 0L),
                    channelName = prefs.getString(KEY_CHANNEL_NAME, null)
                )
                save(context, accountId, old)
                prefs.edit()
                    .remove(KEY_LIKED)
                    .remove(KEY_SUBS)
                    .remove(KEY_COMMENTED)
                    .remove(KEY_LAST_SYNC)
                    .remove(KEY_CHANNEL_NAME)
                    .apply()
                return old
            }

            CachedAccount()
        } catch (_: Exception) {
            CachedAccount()
        }
    }

    fun save(context: Context, cached: CachedAccount) {
        save(context, Auth.activeAccountKey.value, cached)
    }

    fun save(context: Context, accountId: String?, cached: CachedAccount) {
        if (accountId.isNullOrBlank()) return
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(keyFor(accountId), toJson(cached))
                .apply()
        } catch (_: Exception) { }
    }

    fun saveSnapshot(context: Context, liked: Set<String>, subscribed: Set<String>, commented: Set<String>, lastSync: Long, channelName: String?) {
        val accId = Auth.activeAccountKey.value ?: return
        val old = load(context, accId)
        save(context, accId, old.copy(likedVideoIds = liked, subscribedChannelIds = subscribed, myCommentedVideoIds = commented, lastSyncMillis = lastSync, channelName = channelName))
    }

    fun saveActions(context: Context, liked: Map<String, Boolean>, subscriptions: Map<String, Boolean>, channelName: String?) {
        val accId = Auth.activeAccountKey.value ?: return
        val old = load(context, accId)
        save(context, accId, old.copy(
            likedVideoIds = liked.filterValues { it }.keys.toSet(),
            subscribedChannelIds = subscriptions.filterValues { it }.keys.toSet(),
            channelName = channelName
        ))
    }

    fun clearAccount(context: Context, accountId: String?) {
        if (accountId.isNullOrBlank()) return
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(keyFor(accountId))
                .apply()
        } catch (_: Exception) { }
    }

    fun clear(context: Context) {
        clearAccount(context, Auth.activeAccountKey.value)
    }

    private fun toJson(c: CachedAccount): String {
        val o = JSONObject()
        o.put("liked", JSONArray(c.likedVideoIds.toList()))
        o.put("likedMusic", JSONArray(c.likedMusicIds.toList()))
        o.put("subs", JSONArray(c.subscribedChannelIds.toList()))
        o.put("subsFull", JSONArray(c.subscribedChannels.map { JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatarUrl ?: "") }))
        o.put("commented", JSONArray(c.myCommentedVideoIds.toList()))
        o.put("comments", JSONArray(c.myComments.map { JSONObject().put("videoId", it.videoId).put("videoTitle", it.videoTitle).put("text", it.text).put("at", it.commentedAt) }))
        o.put("playlists", JSONArray(c.myPlaylists.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("count", it.videoCount).put("videos", JSONArray(it.videoIds)).put("thumb", it.thumbnailUrl ?: "").put("owner", it.owner ?: "") }))
        o.put("published", JSONArray(c.myPublishedVideos.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("views", it.viewCount).put("at", it.publishedAt).put("duration", it.duration).put("tags", JSONArray(it.tags)) }))
        o.put("tags", JSONArray(c.allTags.toList()))
        o.put("lastSync", c.lastSyncMillis)
        o.put("channelName", c.channelName ?: "")
        o.put("channelId", c.channelId ?: "")
        o.put("avatar", c.avatarUrl ?: "")
        o.put("banner", c.bannerUrl ?: "")
        return o.toString()
    }

    private fun fromJson(s: String): CachedAccount {
        val o = JSONObject(s)
        fun strArr(k: String): Set<String> { val a = o.optJSONArray(k) ?: return emptySet(); val out = mutableSetOf<String>(); for (i in 0 until a.length()) out.add(a.optString(i)); return out }
        val subsFull = mutableListOf<SubscribedChannel>()
        val a1 = o.optJSONArray("subsFull"); if (a1 != null) for (i in 0 until a1.length()) { val x = a1.getJSONObject(i); subsFull.add(SubscribedChannel(x.optString("id"), x.optString("name"), x.optString("avatar").ifBlank { null })) }
        val comments = mutableListOf<MyCommentInfo>()
        val a2 = o.optJSONArray("comments"); if (a2 != null) for (i in 0 until a2.length()) { val x = a2.getJSONObject(i); comments.add(MyCommentInfo(x.optString("videoId"), x.optString("videoTitle"), x.optString("text"), x.optString("at"))) }
        val playlists = mutableListOf<PlaylistInfo>()
        val a3 = o.optJSONArray("playlists"); if (a3 != null) for (i in 0 until a3.length()) { val x = a3.getJSONObject(i); val v = mutableListOf<String>(); val va = x.optJSONArray("videos"); if (va != null) for (j in 0 until va.length()) v.add(va.optString(j)); playlists.add(PlaylistInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optInt("count"), v, x.optString("thumb").ifBlank { null }, true, x.optString("owner").ifBlank { null })) }
        val pubs = mutableListOf<PublishedVideoInfo>()
        val a4 = o.optJSONArray("published"); if (a4 != null) for (i in 0 until a4.length()) { val x = a4.getJSONObject(i); val t = mutableListOf<String>(); val ta = x.optJSONArray("tags"); if (ta != null) for (j in 0 until ta.length()) t.add(ta.optString(j)); pubs.add(PublishedVideoInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optLong("views"), x.optString("at"), x.optString("duration"), t)) }
        return CachedAccount(strArr("liked"), strArr("likedMusic"), strArr("subs"), subsFull, strArr("commented"), comments, playlists, pubs, strArr("tags"), o.optLong("lastSync"), o.optString("channelName").ifBlank { null }, o.optString("channelId").ifBlank { null }, o.optString("avatar").ifBlank { null }, o.optString("banner").ifBlank { null })
    }
}
