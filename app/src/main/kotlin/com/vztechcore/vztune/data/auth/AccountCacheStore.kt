// Copyright (C) 2026 VzTechCore
// AccountCacheStore v2 - SUBSTITUI o arquivo antigo.
// Agora salva a conta COMPLETA em JSON dentro de SharedPreferences, sem Room novo.
// Salva: curtidos YT + Music, inscritos, comentarios, playlists, publicados, tags, lastSync.
// Nao salva cookie nem senha. Cookie continua so no Auth.
// Compat: se achar o cache antigo (so IDs), ele migra sozinho.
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
    private const val KEY_JSON = "account_json_v2"
    // Chaves antigas v1 - so pra migrar
    private const val KEY_LIKED = "liked_ids"
    private const val KEY_SUBS = "subscribed_ids"
    private const val KEY_COMMENTED = "commented_ids"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val KEY_CHANNEL_NAME = "channel_name"

    fun load(context: Context): CachedAccount {
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_JSON, null)
            if (!json.isNullOrBlank()) return fromJson(json)
            // Migracao v1
            CachedAccount(
                likedVideoIds = prefs.getStringSet(KEY_LIKED, emptySet())?.toSet().orEmpty(),
                subscribedChannelIds = prefs.getStringSet(KEY_SUBS, emptySet())?.toSet().orEmpty(),
                myCommentedVideoIds = prefs.getStringSet(KEY_COMMENTED, emptySet())?.toSet().orEmpty(),
                lastSyncMillis = prefs.getLong(KEY_LAST_SYNC, 0L),
                channelName = prefs.getString(KEY_CHANNEL_NAME, null)
            )
        } catch (_: Exception) { CachedAccount() }
    }

    fun save(context: Context, cached: CachedAccount) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_JSON, toJson(cached))
                .apply()
        } catch (_: Exception) { }
    }

    fun saveSnapshot(context: Context, liked: Set<String>, subscribed: Set<String>, commented: Set<String>, lastSync: Long, channelName: String?) {
        val old = load(context)
        save(context, old.copy(likedVideoIds = liked, subscribedChannelIds = subscribed, myCommentedVideoIds = commented, lastSyncMillis = lastSync, channelName = channelName))
    }

    fun saveActions(context: Context, liked: Map<String, Boolean>, subscriptions: Map<String, Boolean>, channelName: String?) {
        val old = load(context)
        save(context, old.copy(
            likedVideoIds = liked.filterValues { it }.keys.toSet(),
            subscribedChannelIds = subscriptions.filterValues { it }.keys.toSet(),
            channelName = channelName
        ))
    }

    fun clear(context: Context) {
        try { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() } catch (_: Exception) { }
    }

    private fun toJson(c: CachedAccount): String {
        val o = JSONObject()
        o.put("liked", JSONArray(c.likedVideoIds.toList()))
        o.put("likedMusic", JSONArray(c.likedMusicIds.toList()))
        o.put("subs", JSONArray(c.subscribedChannelIds.toList()))
        o.put("subsFull", JSONArray(c.subscribedChannels.map { JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatarUrl ?: "") }))
        o.put("commented", JSONArray(c.myCommentedVideoIds.toList()))
        o.put("comments", JSONArray(c.myComments.map { JSONObject().put("videoId", it.videoId).put("videoTitle", it.videoTitle).put("text", it.text).put("at", it.commentedAt) }))
        o.put("playlists", JSONArray(c.myPlaylists.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("count", it.videoCount).put("videos", JSONArray(it.videoIds)) }))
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
        val a3 = o.optJSONArray("playlists"); if (a3 != null) for (i in 0 until a3.length()) { val x = a3.getJSONObject(i); val v = mutableListOf<String>(); val va = x.optJSONArray("videos"); if (va != null) for (j in 0 until va.length()) v.add(va.optString(j)); playlists.add(PlaylistInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optInt("count"), v)) }
        val pubs = mutableListOf<PublishedVideoInfo>()
        val a4 = o.optJSONArray("published"); if (a4 != null) for (i in 0 until a4.length()) { val x = a4.getJSONObject(i); val t = mutableListOf<String>(); val ta = x.optJSONArray("tags"); if (ta != null) for (j in 0 until ta.length()) t.add(ta.optString(j)); pubs.add(PublishedVideoInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optLong("views"), x.optString("at"), x.optString("duration"), t)) }
        return CachedAccount(strArr("liked"), strArr("likedMusic"), strArr("subs"), subsFull, strArr("commented"), comments, playlists, pubs, strArr("tags"), o.optLong("lastSync"), o.optString("channelName").ifBlank { null }, o.optString("channelId").ifBlank { null }, o.optString("avatar").ifBlank { null }, o.optString("banner").ifBlank { null })
    }
}
