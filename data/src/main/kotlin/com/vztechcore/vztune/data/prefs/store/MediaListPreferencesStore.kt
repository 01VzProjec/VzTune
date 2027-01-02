/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import com.vztechcore.vztune.core.domain.search.SortOrder
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaListPreferencesStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("vztune_medialists", Context.MODE_PRIVATE)

    private fun sortKey(id: String) = "${ActiveAccountScope.currentId}__sort_$id"
    private fun manualKey(id: String) = "${ActiveAccountScope.currentId}__manual_$id"

    fun getSortOrder(id: String): SortOrder {
        val name = prefs.getString(sortKey(id), SortOrder.OLD_TO_RECENT.name)
        return runCatching { SortOrder.valueOf(name ?: "") }
            .getOrDefault(SortOrder.OLD_TO_RECENT)
    }

    fun setSortOrder(id: String, order: SortOrder) {
        prefs.edit().putString(sortKey(id), order.name).apply()
    }

    fun getManualOrder(id: String): List<String> {
        val raw = prefs.getString(manualKey(id), null) ?: return emptyList()
        return raw.split("\u0001").filter { it.isNotBlank() }
    }

    fun setManualOrder(id: String, trackIds: List<String>) {
        prefs.edit().putString(manualKey(id), trackIds.joinToString("\u0001")).apply()
    }
}
