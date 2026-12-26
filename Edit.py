#!/usr/bin/env python3
"""
edit_v3.py - Reduces YT Music request bursts and adds a 24-hour suggestion cache
for VzTune without changing UI layout or the 120ms autocomplete debounce.

Run from the VzTune project root:
    python3 edit_v3.py

Idempotent: safe to run multiple times.
"""

from __future__ import annotations

import os
import sys
from pathlib import Path
from typing import Callable, List, Tuple


ROOT = Path.cwd()

TARGET_FILES = {
    "innertube": Path("data/src/main/kotlin/com/vztechcore/vztune/data/innertube/Innertube.kt"),
    "caches": Path("data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicCaches.kt"),
    "ytmusic_repo": Path("data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicRepository.kt"),
    "music_repo": Path("data/src/main/kotlin/com/vztechcore/vztune/data/music/MusicRepository.kt"),
    "search_vm": Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchViewModel.kt"),
}


def replace_once(content: str, old: str, new: str, label: str) -> str:
    if old not in content:
        raise ValueError(f"Expected snippet not found for: {label}")
    if content.count(old) != 1:
        raise ValueError(f"Expected snippet matched multiple times ({content.count(old)}) for: {label}")
    return content.replace(old, new, 1)


def patch_innertube(text: str) -> Tuple[str, str]:
    marker = "private const val RATE_LIMIT_WAVE_WINDOW_MS = 3_000L"
    if marker in text:
        return text, "ALREADY_APPLIED"

    text = replace_once(
        text,
        "    private const val RATE_LIMIT_MAX_COOLDOWN_MS = 60_000L\n",
        "    private const val RATE_LIMIT_MAX_COOLDOWN_MS = 60_000L\n"
        "    private const val RATE_LIMIT_WAVE_WINDOW_MS = 3_000L\n",
        "Innertube rate-limit wave constant",
    )
    text = replace_once(
        text,
        "    @Volatile\n"
        "    private var lastBlockedHttpCode: Int = 0\n",
        "    @Volatile\n"
        "    private var lastBlockedHttpCode: Int = 0\n\n"
        "    @Volatile\n"
        "    private var lastBlockRegisteredMs: Long = 0L\n",
        "Innertube lastBlockRegisteredMs field",
    )
    text = replace_once(
        text,
        "            val note = if (!serverDetail.isNullOrBlank()) \"${mapped.kind.name} | $serverDetail\" else mapped.kind.name\n",
        "            val label = if (isBotBlock(serverDetail)) \"BOT_BLOCK\" else mapped.kind.name\n"
        "            val note = if (!serverDetail.isNullOrBlank()) \"$label | $serverDetail\" else label\n",
        "Innertube BOT_BLOCK diagnostic label",
    )
    text = replace_once(
        text,
        "    private fun registerRateLimit(code: Int) {\n"
        "        val count = consecutiveRateLimits + 1\n"
        "        consecutiveRateLimits = count\n"
        "        lastBlockedHttpCode = code\n"
        "        val cooldown = minOf(RATE_LIMIT_MAX_COOLDOWN_MS, RATE_LIMIT_BASE_COOLDOWN_MS * count)\n"
        "        rateLimitUntilMs = System.currentTimeMillis() + cooldown\n"
        "    }\n\n"
        "    private fun resetRateLimit() {\n"
        "        if (consecutiveRateLimits != 0 || rateLimitUntilMs != 0L || lastBlockedHttpCode != 0) {\n"
        "            consecutiveRateLimits = 0\n"
        "            rateLimitUntilMs = 0L\n"
        "            lastBlockedHttpCode = 0\n"
        "        }\n"
        "    }\n",
        "    private fun isBotBlock(serverDetail: String?): Boolean {\n"
        "        if (serverDetail.isNullOrBlank()) return false\n"
        "        val lower = serverDetail.lowercase(Locale.US)\n"
        "        return lower.contains(\"we're sorry\") ||\n"
        "            lower.contains(\"automated queries\") ||\n"
        "            lower.contains(\"unusual traffic\") ||\n"
        "            lower.contains(\"sorry...\")\n"
        "    }\n\n"
        "    private fun registerRateLimit(code: Int) {\n"
        "        val now = System.currentTimeMillis()\n"
        "        val isNewWave = now >= rateLimitUntilMs || (now - lastBlockRegisteredMs) >= RATE_LIMIT_WAVE_WINDOW_MS\n"
        "        val count = if (isNewWave) consecutiveRateLimits + 1 else consecutiveRateLimits.coerceAtLeast(1)\n"
        "        consecutiveRateLimits = count\n"
        "        lastBlockedHttpCode = code\n"
        "        lastBlockRegisteredMs = now\n"
        "        val cooldown = minOf(RATE_LIMIT_MAX_COOLDOWN_MS, RATE_LIMIT_BASE_COOLDOWN_MS * count)\n"
        "        rateLimitUntilMs = now + cooldown\n"
        "    }\n\n"
        "    private fun resetRateLimit() {\n"
        "        if (consecutiveRateLimits != 0 || rateLimitUntilMs != 0L || lastBlockedHttpCode != 0 || lastBlockRegisteredMs != 0L) {\n"
        "            consecutiveRateLimits = 0\n"
        "            rateLimitUntilMs = 0L\n"
        "            lastBlockedHttpCode = 0\n"
        "            lastBlockRegisteredMs = 0L\n"
        "        }\n"
        "    }\n",
        "Innertube wave-debounced registerRateLimit",
    )
    return text, "UPDATED"


def patch_caches(text: str) -> Tuple[str, str]:
    marker = "val suggestionsCache = TtlCache<String, List<String>>"
    if marker in text:
        return text, "ALREADY_APPLIED"

    text = replace_once(
        text,
        "    val playlistCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 3 * 60 * 1000L)\n",
        "    val playlistCache = TtlCache<String, JSONObject>(maxEntries = 40, ttlMs = 3 * 60 * 1000L)\n"
        "    val suggestionsCache = TtlCache<String, List<String>>(maxEntries = 250, ttlMs = 24L * 60 * 60 * 1000L)\n",
        "YTMusicCaches suggestionsCache",
    )
    return text, "UPDATED"


def patch_ytmusic_repo(text: str) -> Tuple[str, str]:
    marker_sug = "YTMusicCaches.suggestionsCache"
    marker_art = '"ARTISTS|${query.trim().lowercase()}"'
    if marker_sug in text and marker_art in text:
        return text, "ALREADY_APPLIED"

    if marker_sug not in text:
        old_suggestions = (
            "    suspend fun suggestions(query: String): SearchSuggestions =\n"
            "        withContext(Dispatchers.IO) {\n"
            "            if (query.isBlank()) return@withContext SearchSuggestions()\n\n"
            "            coroutineScope {\n"
            "                val queriesDeferred = async {\n"
            "                    runCatching {\n"
            "                        val json = InnerTube.searchSuggestions(query)\n"
            "                        YTMusicSearchParser.parseSuggestions(json)\n"
            "                    }.getOrDefault(emptyList())\n"
            "                }\n\n"
            "                val songsDeferred = async {\n"
            "                    runCatching {\n"
            "                        val limit = when {\n"
            "                            query.length <= 2 -> 3\n"
            "                            query.length == 3 -> 4\n"
            "                            else -> 5\n"
            "                        }\n\n"
            "                        val json = InnerTube.search(query, SearchFilter.SONGS.params)\n"
            "                        val parsed = YTMusicSearchParser.parseSearchResults(json)\n"
            "                        parsed.mapNotNull { YTMusicSearchParser.toHit(it, SearchFilter.SONGS) }\n"
            "                            .filterIsInstance<SearchHit.SongHit>()\n"
            "                            .take(limit)\n"
            "                            .map { it.track }\n"
            "                    }.getOrDefault(emptyList())\n"
            "                }\n\n"
            "                SearchSuggestions(\n"
            "                    songs = songsDeferred.await(),\n"
            "                    queries = queriesDeferred.await()\n"
            "                )\n"
            "            }\n"
            "        }\n"
        )
        new_suggestions = (
            "    suspend fun suggestions(query: String): SearchSuggestions =\n"
            "        withContext(Dispatchers.IO) {\n"
            "            val trimmed = query.trim()\n"
            "            if (trimmed.isEmpty()) return@withContext SearchSuggestions()\n\n"
            "            val cacheKey = trimmed.lowercase()\n"
            "            YTMusicCaches.suggestionsCache.get(cacheKey)?.let { cachedQueries ->\n"
            "                return@withContext SearchSuggestions(songs = emptyList(), queries = cachedQueries)\n"
            "            }\n\n"
            "            // Only query autocomplete endpoint; skip hidden SONGS search to avoid burst 403 blocks.\n"
            "            val queries = runCatching {\n"
            "                val json = InnerTube.searchSuggestions(trimmed)\n"
            "                YTMusicSearchParser.parseSuggestions(json)\n"
            "            }.getOrDefault(emptyList())\n\n"
            "            if (queries.isNotEmpty()) {\n"
            "                YTMusicCaches.suggestionsCache.put(cacheKey, queries)\n"
            "            }\n\n"
            "            SearchSuggestions(\n"
            "                songs = emptyList(),\n"
            "                queries = queries,\n"
            "            )\n"
            "        }\n"
        )
        text = replace_once(text, old_suggestions, new_suggestions, "YTMusicRepository suggestions")

    if marker_art not in text:
        old_artists = (
            "    suspend fun searchArtists(query: String): List<Artist> = withContext(Dispatchers.IO) {\n"
            "        val out = mutableListOf<Artist>()\n"
            "        runCatching {\n"
            "            val json = InnerTube.search(query, SearchFilter.ARTISTS.params)\n"
            "            YTMusicArtistParser.extractArtistsFromSearch(json, out)\n"
            "        }\n"
            "        mergeChannelSearchVerification(out).distinctBy { it.id }.filter { !it.thumbnailUrl.isNullOrBlank() }.take(30)\n"
            "    }\n"
        )
        new_artists = (
            "    suspend fun searchArtists(query: String): List<Artist> = withContext(Dispatchers.IO) {\n"
            "        val out = mutableListOf<Artist>()\n"
            "        val cacheKey = \"ARTISTS|${query.trim().lowercase()}\"\n"
            "        runCatching {\n"
            "            val cached = YTMusicCaches.searchCache.get(cacheKey)\n"
            "            val json = cached ?: InnerTube.search(query, SearchFilter.ARTISTS.params).also {\n"
            "                YTMusicCaches.searchCache.put(cacheKey, it)\n"
            "            }\n"
            "            YTMusicArtistParser.extractArtistsFromSearch(json, out)\n"
            "        }\n"
            "        mergeChannelSearchVerification(out).distinctBy { it.id }.filter { !it.thumbnailUrl.isNullOrBlank() }.take(30)\n"
            "    }\n"
        )
        text = replace_once(text, old_artists, new_artists, "YTMusicRepository searchArtists cache")

    return text, "UPDATED"


def patch_music_repo(text: str) -> Tuple[str, str]:
    marker = "val ytmArtists = ytmPage.items.filterIsInstance<SearchHit.ArtistHit>()"
    if marker in text:
        return text, "ALREADY_APPLIED"

    old_block = (
        "        val topArtistsDeferred = if (!state.topArtistsLoaded && !loadMore) {\n"
        "            async { runCatching { ytMusicRepository.searchArtists(query) }.getOrDefault(emptyList()).take(3) }\n"
        "        } else null\n"
        "        val ytDeferred = async { youTubeRepository.searchVideos(query, loadMore, pageSize, searchId = \"$query|ALL\") }\n"
        "        val ytmDeferred = async {\n"
        "            if (!loadMore || state.ytmHasMore) ytMusicRepository.search(query, SearchFilter.ALL, state.ytmContinuation, onNetworkEvent)\n"
        "            else YTMusicRepository.SearchPage(emptyList(), null)\n"
        "        }\n"
        "        val ytPage = ytDeferred.await()\n"
        "        val ytmPage = ytmDeferred.await()\n"
        "        val topArtists = topArtistsDeferred?.await().orEmpty()\n"
        "        state.ytHasMore = ytPage.hasMore\n"
        "        if (!ytmPage.failed) {\n"
        "            state.ytmContinuation = ytmPage.continuation\n"
        "            state.ytmHasMore = ytmPage.continuation != null\n"
        "        }\n"
        "        val merged = mutableListOf<SearchHit>()\n"
        "        if (topArtists.isNotEmpty()) {\n"
        "            topArtists.forEach { merged += SearchHit.ArtistHit(it) }\n"
        "            state.topArtistsLoaded = true\n"
        "        }\n"
        "        \n"
        "        val ytmTracksOnly = ytmPage.items.filterIsInstance<SearchHit.SongHit>()\n"
        "        val ytmAlbums = ytmPage.items.filterIsInstance<SearchHit.AlbumHit>()\n"
        "        val ytmPlaylists = ytmPage.items.filterIsInstance<SearchHit.PlaylistHit>()\n\n\n"
        "        merged += interleave(ytPage.items, ytmTracksOnly.take(pageSize))\n\n"
        "        if (!loadMore) {\n"
        "            merged += validateAlbums(ytmAlbums.take(3))\n"
        "            merged += ytmPlaylists.take(3)\n"
        "        }\n"
    )
    new_block = (
        "        val ytDeferred = async { youTubeRepository.searchVideos(query, loadMore, pageSize, searchId = \"$query|ALL\") }\n"
        "        val ytmDeferred = async {\n"
        "            if (!loadMore || state.ytmHasMore) ytMusicRepository.search(query, SearchFilter.ALL, state.ytmContinuation, onNetworkEvent)\n"
        "            else YTMusicRepository.SearchPage(emptyList(), null)\n"
        "        }\n"
        "        val ytPage = ytDeferred.await()\n"
        "        val ytmPage = ytmDeferred.await()\n"
        "        state.ytHasMore = ytPage.hasMore\n"
        "        if (!ytmPage.failed) {\n"
        "            state.ytmContinuation = ytmPage.continuation\n"
        "            state.ytmHasMore = ytmPage.continuation != null\n"
        "        }\n"
        "        val ytmArtists = ytmPage.items.filterIsInstance<SearchHit.ArtistHit>().map { it.artist }.distinctBy { it.id }.take(3)\n"
        "        val topArtists = if (!state.topArtistsLoaded && !loadMore) {\n"
        "            if (ytmArtists.isNotEmpty() || ytmPage.failed) ytmArtists\n"
        "            else runCatching { ytMusicRepository.searchArtists(query) }.getOrDefault(emptyList()).take(3)\n"
        "        } else {\n"
        "            emptyList()\n"
        "        }\n"
        "        val merged = mutableListOf<SearchHit>()\n"
        "        if (topArtists.isNotEmpty()) {\n"
        "            topArtists.forEach { merged += SearchHit.ArtistHit(it) }\n"
        "            state.topArtistsLoaded = true\n"
        "        }\n"
        "        val ytmTracksOnly = ytmPage.items.filterIsInstance<SearchHit.SongHit>()\n"
        "        val ytmAlbums = ytmPage.items.filterIsInstance<SearchHit.AlbumHit>()\n"
        "        val ytmPlaylists = ytmPage.items.filterIsInstance<SearchHit.PlaylistHit>()\n\n"
        "        merged += interleave(ytPage.items, ytmTracksOnly.take(pageSize))\n\n"
        "        if (!loadMore) {\n"
        "            // Skip extra browseAlbum() validation bursts on the ALL tab.\n"
        "            merged += ytmAlbums.take(3)\n"
        "            merged += ytmPlaylists.take(3)\n"
        "        }\n"
    )
    text = replace_once(text, old_block, new_block, "MusicRepository searchAll burst reduction")
    return text, "UPDATED"


def patch_search_vm(text: str) -> Tuple[str, str]:
    marker = "vztune_suggestions_cache.json"
    if marker in text:
        return text, "ALREADY_APPLIED"

    text = replace_once(
        text,
        "import android.content.Context\n",
        "import android.content.Context\n"
        "import java.io.File\n"
        "import org.json.JSONArray\n"
        "import org.json.JSONObject\n",
        "SearchViewModel imports",
    )

    old_cache_field = (
        "    private val suggestionCache = LinkedHashMap<String, Pair<SearchSuggestions, Map<String, Set<Source>>>>()\n"
    )
    new_cache_field = (
        "    private data class CachedSuggestion(\n"
        "        val suggestions: SearchSuggestions,\n"
        "        val sources: Map<String, Set<Source>>,\n"
        "        val expiresAtMs: Long,\n"
        "    )\n\n"
        "    private val suggestionDiskLock = Any()\n"
        "    private val suggestionCacheFile by lazy { File(context.cacheDir, SUGGESTION_CACHE_FILE) }\n"
        "    private val suggestionCache = object : LinkedHashMap<String, CachedSuggestion>(SUGGESTION_CACHE_MAX_ENTRIES, 0.75f, true) {\n"
        "        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSuggestion>?): Boolean =\n"
        "            size > SUGGESTION_CACHE_MAX_ENTRIES\n"
        "    }\n"
    )
    text = replace_once(text, old_cache_field, new_cache_field, "SearchViewModel suggestionCache field")

    text = replace_once(
        text,
        "    init {\n",
        "    init {\n"
        "        viewModelScope.launch(Dispatchers.IO) { loadSuggestionCacheFromDisk() }\n",
        "SearchViewModel loadSuggestionCacheFromDisk in init",
    )

    old_lookup = (
        "        val saved = suggestionCache[k]\n"
        "        _uiState.update { it.copy(suggestions = saved?.first ?: SearchSuggestions(queries = if (trimmed.isEmpty()) emptyList() else local),\n"
        "            suggestionSources = saved?.second.orEmpty()) }\n"
    )
    new_lookup = (
        "        val saved = getCachedSuggestion(k)\n"
        "        _uiState.update { it.copy(suggestions = saved?.suggestions ?: SearchSuggestions(queries = if (trimmed.isEmpty()) emptyList() else local),\n"
        "            suggestionSources = saved?.sources.orEmpty()) }\n"
    )
    text = replace_once(text, old_lookup, new_lookup, "SearchViewModel getCachedSuggestion lookup")

    old_save = (
        "                suggestionCache[k] = current.suggestions to current.suggestionSources\n"
        "                if (suggestionCache.size > 40) suggestionCache.remove(suggestionCache.keys.first())\n"
    )
    new_save = (
        "                putCachedSuggestion(k, current.suggestions, current.suggestionSources)\n"
    )
    text = replace_once(text, old_save, new_save, "SearchViewModel putCachedSuggestion save")

    old_clear = (
        "    fun onClearHistory() { viewModelScope.launch { visits.clear(); suggestionCache.clear(); historyStore.clear() } }\n"
    )
    new_clear = (
        "    fun onClearHistory() {\n"
        "        viewModelScope.launch {\n"
        "            visits.clear()\n"
        "            synchronized(suggestionCache) { suggestionCache.clear() }\n"
        "            withContext(Dispatchers.IO) {\n"
        "                synchronized(suggestionDiskLock) { runCatching { suggestionCacheFile.delete() } }\n"
        "            }\n"
        "            historyStore.clear()\n"
        "        }\n"
        "    }\n\n"
        "    private fun getCachedSuggestion(key: String): CachedSuggestion? = synchronized(suggestionCache) {\n"
        "        val entry = suggestionCache[key] ?: return null\n"
        "        if (System.currentTimeMillis() >= entry.expiresAtMs) {\n"
        "            suggestionCache.remove(key)\n"
        "            return null\n"
        "        }\n"
        "        entry\n"
        "    }\n\n"
        "    private fun putCachedSuggestion(\n"
        "        key: String,\n"
        "        suggestions: SearchSuggestions,\n"
        "        sources: Map<String, Set<Source>>,\n"
        "    ) {\n"
        "        val entry = CachedSuggestion(\n"
        "            suggestions = suggestions.copy(songs = emptyList()),\n"
        "            sources = sources,\n"
        "            expiresAtMs = System.currentTimeMillis() + SUGGESTION_CACHE_TTL_MS,\n"
        "        )\n"
        "        val snapshot = synchronized(suggestionCache) {\n"
        "            suggestionCache[key] = entry\n"
        "            ArrayList(suggestionCache.entries.map { it.key to it.value })\n"
        "        }\n"
        "        viewModelScope.launch(Dispatchers.IO) { saveSuggestionCacheToDisk(snapshot) }\n"
        "    }\n\n"
        "    private fun loadSuggestionCacheFromDisk() {\n"
        "        val raw = synchronized(suggestionDiskLock) {\n"
        "            runCatching {\n"
        "                if (!suggestionCacheFile.exists()) return\n"
        "                suggestionCacheFile.readText()\n"
        "            }.getOrNull() ?: return\n"
        "        }\n"
        "        val now = System.currentTimeMillis()\n"
        "        val loaded = runCatching {\n"
        "            val root = JSONObject(raw)\n"
        "            val items = mutableListOf<Pair<String, CachedSuggestion>>()\n"
        "            val keys = root.keys()\n"
        "            while (keys.hasNext()) {\n"
        "                val key = keys.next()\n"
        "                val obj = root.optJSONObject(key) ?: continue\n"
        "                val expiresAt = obj.optLong(\"exp\", 0L)\n"
        "                if (expiresAt <= now) continue\n"
        "                val queriesArr = obj.optJSONArray(\"q\") ?: continue\n"
        "                val queries = buildList {\n"
        "                    for (i in 0 until queriesArr.length()) {\n"
        "                        val q = queriesArr.optString(i)\n"
        "                        if (q.isNotBlank()) add(q)\n"
        "                    }\n"
        "                }\n"
        "                if (queries.isEmpty()) continue\n"
        "                val srcObj = obj.optJSONObject(\"s\")\n"
        "                val sources = mutableMapOf<String, Set<Source>>()\n"
        "                if (srcObj != null) {\n"
        "                    val srcKeys = srcObj.keys()\n"
        "                    while (srcKeys.hasNext()) {\n"
        "                        val sk = srcKeys.next()\n"
        "                        val sArr = srcObj.optJSONArray(sk) ?: continue\n"
        "                        val set = buildSet {\n"
        "                            for (j in 0 until sArr.length()) {\n"
        "                                runCatching { Source.valueOf(sArr.optString(j)) }.getOrNull()?.let(::add)\n"
        "                            }\n"
        "                        }\n"
        "                        if (set.isNotEmpty()) sources[sk] = set\n"
        "                    }\n"
        "                }\n"
        "                items += key to CachedSuggestion(SearchSuggestions(queries = queries), sources, expiresAt)\n"
        "            }\n"
        "            items.takeLast(SUGGESTION_CACHE_MAX_ENTRIES)\n"
        "        }.getOrNull() ?: return\n"
        "        synchronized(suggestionCache) {\n"
        "            loaded.forEach { (k, v) -> suggestionCache.putIfAbsent(k, v) }\n"
        "        }\n"
        "    }\n\n"
        "    private fun saveSuggestionCacheToDisk(entries: List<Pair<String, CachedSuggestion>>) {\n"
        "        val now = System.currentTimeMillis()\n"
        "        val payload = runCatching {\n"
        "            val root = JSONObject()\n"
        "            entries.takeLast(SUGGESTION_CACHE_MAX_ENTRIES).forEach { (key, entry) ->\n"
        "                if (entry.expiresAtMs <= now || entry.suggestions.queries.isEmpty()) return@forEach\n"
        "                val obj = JSONObject()\n"
        "                obj.put(\"exp\", entry.expiresAtMs)\n"
        "                val qArr = JSONArray()\n"
        "                entry.suggestions.queries.forEach { qArr.put(it) }\n"
        "                obj.put(\"q\", qArr)\n"
        "                val sObj = JSONObject()\n"
        "                entry.sources.forEach { (sk, set) ->\n"
        "                    val sArr = JSONArray()\n"
        "                    set.forEach { sArr.put(it.name) }\n"
        "                    sObj.put(sk, sArr)\n"
        "                }\n"
        "                obj.put(\"s\", sObj)\n"
        "                root.put(key, obj)\n"
        "            }\n"
        "            root.toString()\n"
        "        }.getOrNull() ?: return\n"
        "        synchronized(suggestionDiskLock) {\n"
        "            runCatching {\n"
        "                val tmp = File(suggestionCacheFile.parentFile, \"${suggestionCacheFile.name}.tmp\")\n"
        "                tmp.writeText(payload)\n"
        "                if (!tmp.renameTo(suggestionCacheFile)) {\n"
        "                    suggestionCacheFile.writeText(payload)\n"
        "                    tmp.delete()\n"
        "                }\n"
        "            }\n"
        "        }\n"
        "    }\n\n"
        "    private companion object {\n"
        "        const val SUGGESTION_CACHE_FILE = \"vztune_suggestions_cache.json\"\n"
        "        const val SUGGESTION_CACHE_MAX_ENTRIES = 250\n"
        "        const val SUGGESTION_CACHE_TTL_MS = 24L * 60 * 60 * 1000L\n"
        "    }\n"
    )
    text = replace_once(text, old_clear, new_clear, "SearchViewModel disk cache helpers")
    return text, "UPDATED"


def apply_patch(key: str, patch_fn: Callable[[str], Tuple[str, str]]) -> str:
    rel = TARGET_FILES[key]
    path = ROOT / rel
    if not path.is_file():
        print(f"[MISSING] {rel}", file=sys.stderr)
        return "MISSING"
    original = path.read_text(encoding="utf-8")
    updated, status = patch_fn(original)
    if status == "UPDATED":
        path.write_text(updated, encoding="utf-8", newline="\n")
    print(f"[{status}] {rel}")
    return status


def main() -> int:
    # Ensure we are inside the project root before touching any file.
    missing = [str(p) for p in TARGET_FILES.values() if not (ROOT / p).is_file()]
    if missing:
        print("Error: run this script from the VzTune project root.", file=sys.stderr)
        for p in missing:
            print(f"  Missing: {p}", file=sys.stderr)
        return 1

    plan: List[Tuple[str, Callable[[str], Tuple[str, str]]]] = [
        ("innertube", patch_innertube),
        ("caches", patch_caches),
        ("ytmusic_repo", patch_ytmusic_repo),
        ("music_repo", patch_music_repo),
        ("search_vm", patch_search_vm),
    ]

    for key, fn in plan:
        try:
            apply_patch(key, fn)
        except ValueError as exc:
            print(f"[FAILED] {TARGET_FILES[key]}: {exc}", file=sys.stderr)
            return 2

    print("Done. All v3 patches applied cleanly.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())