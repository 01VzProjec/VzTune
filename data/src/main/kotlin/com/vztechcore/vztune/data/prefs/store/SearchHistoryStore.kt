/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.historyDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "vztune_search_history")

private const val MAX_HISTORY = 30

@Singleton
class SearchHistoryStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val legacyKey = stringPreferencesKey("history")
    private val migratedKey = booleanPreferencesKey("__migrated_history")

    private fun keyFor(accountId: String) = stringPreferencesKey("history__$accountId")

    @OptIn(ExperimentalCoroutinesApi::class)
    val history: Flow<List<String>> = ActiveAccountScope.accountId.flatMapLatest { accId ->
        context.historyDataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .map { prefs -> prefs.readList(accId) }
    }

    suspend fun add(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val accId = ActiveAccountScope.currentId
        val targetKey = keyFor(accId)
        context.historyDataStore.edit { prefs ->
            val current = prefs.readList(accId)
            val updated = (listOf(q) + current.filter { it != q }).take(MAX_HISTORY)
            prefs[targetKey] = Json.encodeToString(updated)
            if (accId != ActiveAccountScope.INCOGNITO_ID && prefs[migratedKey] != true) {
                prefs[migratedKey] = true
                prefs.remove(legacyKey)
            }
        }
    }

    suspend fun remove(query: String) {
        val accId = ActiveAccountScope.currentId
        val targetKey = keyFor(accId)
        context.historyDataStore.edit { prefs ->
            val filtered = prefs.readList(accId).filter { it != query }
            prefs[targetKey] = Json.encodeToString(filtered)
        }
    }

    suspend fun clear() {
        val accId = ActiveAccountScope.currentId
        context.historyDataStore.edit { prefs ->
            prefs.remove(keyFor(accId))
            prefs[migratedKey] = true
        }
    }

    private fun Preferences.readList(accountId: String): List<String> {
        val raw = this[keyFor(accountId)]
            ?: if (accountId != ActiveAccountScope.INCOGNITO_ID && this[migratedKey] != true) {
                this[legacyKey]
            } else {
                null
            }
        return raw?.let {
            runCatching { Json.decodeFromString<List<String>>(it) }
                .getOrDefault(emptyList())
        } ?: emptyList()
    }
}
