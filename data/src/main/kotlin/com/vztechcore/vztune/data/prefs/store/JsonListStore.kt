/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

abstract class JsonListStore<T : Any>(
    context: Context,
    storeName: String,
    private val keyName: String,
    serializer: KSerializer<T>,
    private val idOf: (T) -> String,
    private val maxItems: Int = Int.MAX_VALUE,
) {
    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile(storeName) }
    )
    private val legacyKey = stringPreferencesKey(keyName)
    private val migratedKey = booleanPreferencesKey("__migrated_$keyName")
    private val listSerializer = ListSerializer(serializer)
    private val json = Json { ignoreUnknownKeys = true }

    private fun keyFor(accountId: String) = stringPreferencesKey("${keyName}__$accountId")

    @OptIn(ExperimentalCoroutinesApi::class)
    val items: Flow<List<T>> = ActiveAccountScope.accountId.flatMapLatest { accId ->
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .map { prefs -> prefs.readList(accId) }
    }

    fun contains(id: String): Flow<Boolean> = items.map { list -> list.any { idOf(it) == id } }

    suspend fun addFirst(item: T) = edit { current ->
        (listOf(item) + current.filterNot { idOf(it) == idOf(item) }).take(maxItems)
    }

    suspend fun toggle(item: T) = edit { current ->
        if (current.any { idOf(it) == idOf(item) }) {
            current.filterNot { idOf(it) == idOf(item) }
        } else {
            listOf(item) + current
        }
    }

    suspend fun remove(id: String) = edit { current -> current.filterNot { idOf(it) == id } }

    suspend fun update(id: String, transform: (T) -> T) = edit { current ->
        current.map { if (idOf(it) == id) transform(it) else it }
    }

    suspend fun clear() {
        val accId = ActiveAccountScope.currentId
        dataStore.edit { prefs ->
            prefs.remove(keyFor(accId))
            prefs[migratedKey] = true
        }
    }

    protected suspend fun edit(transform: (List<T>) -> List<T>) {
        val accId = ActiveAccountScope.currentId
        val targetKey = keyFor(accId)
        dataStore.edit { prefs ->
            val current = prefs.readList(accId)
            prefs[targetKey] = json.encodeToString(listSerializer, transform(current))
            if (accId != ActiveAccountScope.INCOGNITO_ID && prefs[migratedKey] != true) {
                prefs[migratedKey] = true
                prefs.remove(legacyKey)
            }
        }
    }

    private fun Preferences.readList(accountId: String): List<T> {
        val raw = this[keyFor(accountId)]
            ?: if (accountId != ActiveAccountScope.INCOGNITO_ID && this[migratedKey] != true) {
                this[legacyKey]
            } else {
                null
            }
        return raw?.let {
            runCatching { json.decodeFromString(listSerializer, it) }.getOrDefault(emptyList())
        } ?: emptyList()
    }
}
