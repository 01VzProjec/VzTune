/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vztechcore.vztune.ui.screens.search

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SearchProfileVisit(val id: String, val name: String, val avatar: String?, val channel: Boolean,
    val subscribers: String? = null) {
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
                item.optString("subscribers").takeIf { it.isNotBlank() })
        }
    }.getOrDefault(emptyList())

    @Synchronized fun record(visit: SearchProfileVisit) {
        if (visit.id.isBlank() || visit.name.isBlank()) return
        val previous = mutable.value.firstOrNull { it.key == visit.key }
        val entry = visit.copy(avatar = visit.avatar ?: previous?.avatar, subscribers = visit.subscribers ?: previous?.subscribers)
        val next = listOf(entry) + mutable.value.filterNot { it.key == entry.key }
        if (next == mutable.value) return
        val array = JSONArray()
        next.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatar)
            .put("channel", it.channel).put("subscribers", it.subscribers)) }
        mutable.value = next
        prefs.edit().putString("visits", array.toString()).apply()
    }

    @Synchronized fun clear() { mutable.value = emptyList(); prefs.edit().remove("visits").apply() }
}
