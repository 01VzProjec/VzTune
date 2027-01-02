#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
VzTune - Fase 3: Isolamento Total de Dados Locais por Conta.

Garante que absolutamente tudo salvo localmente (biblioteca, favoritos,
playlists locais, artistas seguidos, histórico de reprodução, mais tocadas,
recentes, busca, shorts vistos, interesses do feed, sons salvos, índice de
downloads, ordenação de listas) seja 100% isolado por conta ativa.

Uso:
    python3 phase3_isolated_local_stores.py /caminho/para/o/projeto/VzTune
"""

import sys
from pathlib import Path


def replace_once(content: str, old: str, new: str, label: str) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"[{label}] esperada exatamente 1 ocorrência, encontrada(s): {count}")
    return content.replace(old, new, 1)


def write_new_file(root: Path, rel_path: str, content: str) -> None:
    path = root / rel_path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    print(f"[NEW] {rel_path}")


def patch_file(root: Path, rel_path: str, fn) -> None:
    path = root / rel_path
    if not path.is_file():
        raise FileNotFoundError(f"Arquivo não encontrado: {path}")
    original = path.read_text(encoding="utf-8")
    updated = fn(original)
    if updated != original:
        path.write_text(updated, encoding="utf-8")
        print(f"[OK] {rel_path}")
    else:
        print(f"[SKIP] {rel_path} (sem alterações)")


ACTIVE_ACCOUNT_SCOPE_KT = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ActiveAccountScope {
    const val DEFAULT_LOCAL_ID = "local_default"
    const val INCOGNITO_ID = "incognito"

    private val sanitizeRegex = Regex("[^A-Za-z0-9_-]")

    private val _accountId = MutableStateFlow(DEFAULT_LOCAL_ID)
    val accountId: StateFlow<String> = _accountId.asStateFlow()

    val currentId: String
        get() = _accountId.value

    fun set(rawId: String?) {
        val clean = rawId?.trim().orEmpty().replace(sanitizeRegex, "_")
        _accountId.value = if (clean.isBlank()) INCOGNITO_ID else clean
    }

    fun setIncognito() {
        _accountId.value = INCOGNITO_ID
    }
}
"""


JSON_LIST_STORE_KT = """/*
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
"""


SEARCH_HISTORY_STORE_KT = """/*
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
"""


def patch_seen_shorts_store(src: str) -> str:
    src = replace_once(
        src,
        """    private val file by lazy { File(context.filesDir, FILE_NAME) }
    private val orderedIds = LinkedHashSet<String>()
    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (loaded) return@synchronized
            loaded = true
            runCatching {
                if (!file.exists()) return@runCatching
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotEmpty()) orderedIds.add(id)
                }
                trimLocked()
            }
        }
    }

    fun hasSeen(videoId: String): Boolean = synchronized(lock) {
        videoId in orderedIds
    }

    fun filterUnseen(tracks: List<Track>): List<Track> = synchronized(lock) {
        tracks.filter { it.id.isNotBlank() && it.id !in orderedIds }
    }

    suspend fun markSeen(videoId: String) {
        if (videoId.isBlank()) return
        val snapshot = synchronized(lock) {
            orderedIds.remove(videoId)
            orderedIds.add(videoId)
            trimLocked()
            ArrayList(orderedIds)
        }
        withContext(Dispatchers.IO) { persist(snapshot) }
    }""",
        """    private val orderedIds = LinkedHashSet<String>()
    private var loadedAccountId: String? = null

    private fun fileFor(accountId: String) = File(context.filesDir, "vztune_seen_shorts__${accountId}.json")

    private fun ensureLoadedLocked(accountId: String) {
        if (loadedAccountId == accountId) return
        loadedAccountId = accountId
        orderedIds.clear()
        runCatching {
            val f = fileFor(accountId)
            if (!f.exists()) return@runCatching
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotEmpty()) orderedIds.add(id)
            }
            trimLocked()
        }
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        val accId = ActiveAccountScope.currentId
        synchronized(lock) { ensureLoadedLocked(accId) }
    }

    fun hasSeen(videoId: String): Boolean = synchronized(lock) {
        ensureLoadedLocked(ActiveAccountScope.currentId)
        videoId in orderedIds
    }

    fun filterUnseen(tracks: List<Track>): List<Track> = synchronized(lock) {
        ensureLoadedLocked(ActiveAccountScope.currentId)
        tracks.filter { it.id.isNotBlank() && it.id !in orderedIds }
    }

    suspend fun markSeen(videoId: String) {
        if (videoId.isBlank()) return
        val accId = ActiveAccountScope.currentId
        val snapshot = synchronized(lock) {
            ensureLoadedLocked(accId)
            orderedIds.remove(videoId)
            orderedIds.add(videoId)
            trimLocked()
            ArrayList(orderedIds)
        }
        withContext(Dispatchers.IO) { persist(fileFor(accId), snapshot) }
    }""",
        "SeenShortsStore:body",
    )
    src = replace_once(
        src,
        """    private fun persist(ids: List<String>) {
        synchronized(lock) {
            runCatching {
                val arr = JSONArray()
                ids.forEach { arr.put(it) }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(arr.toString())
                if (!tmp.renameTo(file)) {
                    file.writeText(arr.toString())
                    tmp.delete()
                }
            }
        }
    }""",
        """    private fun persist(target: File, ids: List<String>) {
        synchronized(lock) {
            runCatching {
                val arr = JSONArray()
                ids.forEach { arr.put(it) }
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(arr.toString())
                if (!tmp.renameTo(target)) {
                    target.writeText(arr.toString())
                    tmp.delete()
                }
            }
        }
    }""",
        "SeenShortsStore:persist",
    )
    return src


def patch_short_interest_store(src: str) -> str:
    src = replace_once(
        src,
        """    private val file by lazy { File(context.filesDir, FILE_NAME) }
    private val topicWeights = mutableMapOf<String, Double>()
    private val channelWeights = mutableMapOf<String, Double>()
    private var lastDecayMs = 0L
    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (loaded) return@synchronized
            loaded = true
            runCatching {
                if (!file.exists()) {
                    lastDecayMs = System.currentTimeMillis()
                    return@runCatching
                }
                val root = JSONObject(file.readText())
                lastDecayMs = root.optLong("lastDecayMs", System.currentTimeMillis())
                root.optJSONObject("topics")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        topicWeights[k] = obj.optDouble(k, 0.0)
                    }
                }
                root.optJSONObject("channels")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        channelWeights[k] = obj.optDouble(k, 0.0)
                    }
                }
                applyDecayLocked(System.currentTimeMillis())
            }
        }
    }

    suspend fun recordSignal(track: Track, signal: ShortSignal) {
        val topics = extractTopics(track.title)
        val channel = track.artist.trim().lowercase()
        val payload = synchronized(lock) {
            applyDecayLocked(System.currentTimeMillis())
            topics.forEach { tag ->
                val updated = (topicWeights[tag] ?: 0.0) + signal.weight
                topicWeights[tag] = updated.coerceIn(-20.0, 120.0)
            }
            if (channel.isNotBlank() && channel != "desconhecido") {
                val updated = (channelWeights[channel] ?: 0.0) + signal.weight
                channelWeights[channel] = updated.coerceIn(-20.0, 120.0)
            }
            pruneLocked(topicWeights, MAX_TOPICS)
            pruneLocked(channelWeights, MAX_CHANNELS)
            serializeLocked()
        }
        withContext(Dispatchers.IO) { persist(payload) }
    }""",
        """    private val topicWeights = mutableMapOf<String, Double>()
    private val channelWeights = mutableMapOf<String, Double>()
    private var lastDecayMs = 0L
    private var loadedAccountId: String? = null

    private fun fileFor(accountId: String) = File(context.filesDir, "vztune_short_interest__${accountId}.json")

    private fun ensureLoadedLocked(accountId: String) {
        if (loadedAccountId == accountId) return
        loadedAccountId = accountId
        topicWeights.clear()
        channelWeights.clear()
        lastDecayMs = System.currentTimeMillis()
        runCatching {
            val f = fileFor(accountId)
            if (!f.exists()) return@runCatching
            val root = JSONObject(f.readText())
            lastDecayMs = root.optLong("lastDecayMs", System.currentTimeMillis())
            root.optJSONObject("topics")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    topicWeights[k] = obj.optDouble(k, 0.0)
                }
            }
            root.optJSONObject("channels")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    channelWeights[k] = obj.optDouble(k, 0.0)
                }
            }
            applyDecayLocked(System.currentTimeMillis())
        }
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        val accId = ActiveAccountScope.currentId
        synchronized(lock) { ensureLoadedLocked(accId) }
    }

    suspend fun recordSignal(track: Track, signal: ShortSignal) {
        val accId = ActiveAccountScope.currentId
        val topics = extractTopics(track.title)
        val channel = track.artist.trim().lowercase()
        val payload = synchronized(lock) {
            ensureLoadedLocked(accId)
            applyDecayLocked(System.currentTimeMillis())
            topics.forEach { tag ->
                val updated = (topicWeights[tag] ?: 0.0) + signal.weight
                topicWeights[tag] = updated.coerceIn(-20.0, 120.0)
            }
            if (channel.isNotBlank() && channel != "desconhecido") {
                val updated = (channelWeights[channel] ?: 0.0) + signal.weight
                channelWeights[channel] = updated.coerceIn(-20.0, 120.0)
            }
            pruneLocked(topicWeights, MAX_TOPICS)
            pruneLocked(channelWeights, MAX_CHANNELS)
            serializeLocked()
        }
        withContext(Dispatchers.IO) { persist(fileFor(accId), payload) }
    }""",
        "ShortInterestStore:body",
    )
    src = replace_once(
        src,
        """    private fun persist(payload: String) {
        synchronized(lock) {
            runCatching {
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(payload)
                if (!tmp.renameTo(file)) {
                    file.writeText(payload)
                    tmp.delete()
                }
            }
        }
    }""",
        """    private fun persist(target: File, payload: String) {
        synchronized(lock) {
            runCatching {
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(payload)
                if (!tmp.renameTo(target)) {
                    target.writeText(payload)
                    tmp.delete()
                }
            }
        }
    }""",
        "ShortInterestStore:persist",
    )
    return src


MEDIA_LIST_PREFS_KT = """/*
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
        return raw.split("\\u0001").filter { it.isNotBlank() }
    }

    fun setManualOrder(id: String, trackIds: List<String>) {
        prefs.edit().putString(manualKey(id), trackIds.joinToString("\\u0001")).apply()
    }
}
"""


def patch_auth(src: str) -> str:
    src = replace_once(
        src,
        "import com.vztechcore.vztune.data.auth.AccountCacheStore",
        """import com.vztechcore.vztune.data.auth.AccountCacheStore
import com.vztechcore.vztune.data.prefs.store.ActiveAccountScope""",
        "Auth:import ActiveAccountScope",
    )
    src = replace_once(
        src,
        """    private fun bumpGeneration(newKey: String?) {
        generation++
        _sessionGeneration.value = generation.toLong()
        _activeAccountKey.value = newKey
    }""",
        """    private fun bumpGeneration(newKey: String?) {
        ActiveAccountScope.set(newKey)
        generation++
        _sessionGeneration.value = generation.toLong()
        _activeAccountKey.value = newKey
    }""",
        "Auth:bumpGeneration",
    )
    src = replace_once(
        src,
        """                _activeAccountKey.value = activeSaved.id
                return""",
        """                _activeAccountKey.value = activeSaved.id
                ActiveAccountScope.set(activeSaved.id)
                return""",
        "Auth:load_local_saved",
    )
    src = replace_once(
        src,
        """                    _activeAccountKey.value = localFallback.id
                }
                return""",
        """                    _activeAccountKey.value = localFallback.id
                    ActiveAccountScope.set(localFallback.id)
                }
                return""",
        "Auth:load_local_fallback",
    )
    src = replace_once(
        src,
        """            _activeAccountKey.value = resolvedKey
            restoreCookiesToWebView(saved)""",
        """            _activeAccountKey.value = resolvedKey
            ActiveAccountScope.set(resolvedKey)
            restoreCookiesToWebView(saved)""",
        "Auth:load_youtube",
    )
    return src


def main() -> None:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path.cwd()
    if not (root / "data/src/main/kotlin").is_dir() or not (root / "app/src/main/kotlin").is_dir():
        raise SystemExit(f"Diretório inválido do projeto VzTune: {root}")
    print(f"Aplicando Fase 3 (Isolamento Total de Dados Locais) em: {root}")

    write_new_file(
        root,
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/ActiveAccountScope.kt",
        ACTIVE_ACCOUNT_SCOPE_KT,
    )
    write_new_file(
        root,
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/JsonListStore.kt",
        JSON_LIST_STORE_KT,
    )
    write_new_file(
        root,
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/SearchHistoryStore.kt",
        SEARCH_HISTORY_STORE_KT,
    )
    patch_file(
        root,
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/SeenShortsStore.kt",
        patch_seen_shorts_store,
    )
    patch_file(
        root,
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/ShortInterestStore.kt",
        patch_short_interest_store,
    )
    write_new_file(
        root,
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/MediaListPreferencesStore.kt",
        MEDIA_LIST_PREFS_KT,
    )
    patch_file(
        root,
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
        patch_auth,
    )
    print("\nFase 3 aplicada com sucesso! (7 arquivos criados/atualizados)")


if __name__ == "__main__":
    main()