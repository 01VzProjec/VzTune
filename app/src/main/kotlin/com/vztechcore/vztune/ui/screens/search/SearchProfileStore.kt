/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

import com.vztechcore.vztune.core.domain.music.mergeVerification
import com.vztechcore.vztune.core.domain.music.VerifiedKind
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SearchProfileVisit(val id: String, val name: String, val avatar: String?, val channel: Boolean,
    val subscribers: String? = null, val visitedAt: Long = 0L,
    val verifiedKind: VerifiedKind = VerifiedKind.NONE,
) {
    val key get() = "$channel:$id"
}

@Singleton
class SearchProfileStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("vztune_search_profiles", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(read())
    val items = mutable.asStateFlow()

    private fun read(): List<SearchProfileVisit> = runCatching {
        val array = JSONArray(prefs.getString("visits", "[]") ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            SearchProfileVisit(item.optString("id"), item.optString("name"),
                item.optString("avatar").takeIf { it.isNotBlank() }, item.optBoolean("channel"),
                item.optString("subscribers").takeIf { it.isNotBlank() }, item.optLong("visitedAt"),
                VerifiedKind.entries.firstOrNull { it.name == item.optString("verifiedKind") } ?: VerifiedKind.NONE)
        }
    }.getOrDefault(emptyList())

    @Synchronized fun record(visit: SearchProfileVisit) {
        if (visit.id.isBlank() || visit.name.isBlank()) return
        val previous = mutable.value.firstOrNull { it.key == visit.key }
        val entry = visit.copy(visitedAt = System.currentTimeMillis(), avatar = visit.avatar ?: previous?.avatar, subscribers = visit.subscribers ?: previous?.subscribers)
        val verified = entry.copy(verifiedKind = entry.verifiedKind.mergeVerification(previous?.verifiedKind ?: VerifiedKind.NONE))
        save(listOf(verified) + mutable.value.filterNot { it.key == verified.key })
    }

    @Synchronized fun mergeVerifications(kinds: Map<String, VerifiedKind>) {
        save(mutable.value.map { visit ->
            val kind = kinds[visit.id] ?: return@map visit
            visit.copy(verifiedKind = visit.verifiedKind.mergeVerification(kind))
        })
    }

    private fun save(next: List<SearchProfileVisit>) {
        if (next == mutable.value) return
        val array = JSONArray()
        next.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatar)
            .put("channel", it.channel).put("subscribers", it.subscribers).put("visitedAt", it.visitedAt).put("verifiedKind", it.verifiedKind.name)) }
        mutable.value = next
        prefs.edit().putString("visits", array.toString()).apply()
    }

    private val times = MutableStateFlow(readQueryTimes())
    val queryTimes = times.asStateFlow()

    private fun readQueryTimes(): Map<String, Long> = runCatching {
        val json = JSONObject(prefs.getString("query_times", "{}") ?: "{}")
        json.keys().asSequence().associateWith { json.optLong(it) }
    }.getOrDefault(emptyMap())

    @Synchronized fun recordQuery(query: String) {
        val key = query.trim()
        if (key.isEmpty()) return
        val updated = (times.value + (key to System.currentTimeMillis())).entries
            .sortedByDescending { it.value }.take(60).associate { it.key to it.value }
        val json = JSONObject()
        updated.forEach { (q, time) -> json.put(q, time) }
        prefs.edit().putString("query_times", json.toString()).apply()
        times.value = updated
    }

    @Synchronized fun clear() { mutable.value = emptyList(); times.value = emptyMap(); prefs.edit().remove("visits").remove("query_times").apply() }
}
