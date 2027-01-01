/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

abstract class JsonListStore<T : Any>(
    context: Context,
    storeName: String,
    keyName: String,
    serializer: KSerializer<T>,
    private val idOf: (T) -> String,
    private val maxItems: Int = Int.MAX_VALUE,
) {
    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile(storeName) }
    )
    private val key = stringPreferencesKey(keyName)
    private val listSerializer = ListSerializer(serializer)
    private val json = Json { ignoreUnknownKeys = true }

    val items: Flow<List<T>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.readList() }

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
        dataStore.edit { it.remove(key) }
    }

    protected suspend fun edit(transform: (List<T>) -> List<T>) {
        dataStore.edit { prefs ->
            prefs[key] = json.encodeToString(listSerializer, transform(prefs.readList()))
        }
    }

    private fun Preferences.readList(): List<T> =
        this[key]?.let {
            runCatching { json.decodeFromString(listSerializer, it) }.getOrDefault(emptyList())
        } ?: emptyList()
}
