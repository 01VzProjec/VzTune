/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.shorts

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.common.util.UnstableApi
import com.vztechcore.vztune.data.youtube.YouTubeRepository
import java.io.File

/**
 * FIX SHORTS SINGLETON: o cache e o mapa de infos sao UNICOS do app, nao um por ViewModel.
 * Antes: cada ShortsViewModel criava seu proprio SimpleCache("shorts_cache") e seu proprio
 * infoCache. Abrir Shorts, sair e abrir de novo = 2 caches na mesma pasta + info perdida,
 * e o SimpleCache antigo podia travar / corromper o novo (lock da pasta).
 * Agora: 1 SimpleCache + 1 infoCache pra todo o app. ViewModel novo reusa o que ja foi baixado.
 */
@OptIn(UnstableApi::class)
object ShortsCacheHolder {
    private const val CACHE_BYTES = 250L * 1024L * 1024L
    const val INFO_TTL_MS = 30L * 60L * 1000L
    @Volatile private var cache: SimpleCache? = null
    val infoCache = mutableMapOf<String, YouTubeRepository.ShortPlaybackInfo>()
    val infoCacheAt = mutableMapOf<String, Long>()
    @Synchronized
    fun getCache(context: Context): SimpleCache {
        val existing = cache
        if (existing != null) return existing
        val created = SimpleCache(File(context.applicationContext.cacheDir, "shorts_cache"), LeastRecentlyUsedCacheEvictor(CACHE_BYTES), StandaloneDatabaseProvider(context.applicationContext))
        cache = created
        return created
    }
    fun getValidCached(id: String): YouTubeRepository.ShortPlaybackInfo? {
        val info = infoCache[id] ?: return null
        val at = infoCacheAt[id] ?: return null
        if (System.currentTimeMillis() - at > INFO_TTL_MS) { infoCache.remove(id); infoCacheAt.remove(id); return null }
        return info
    }
    fun putCached(id: String, info: YouTubeRepository.ShortPlaybackInfo) { infoCache[id] = info; infoCacheAt[id] = System.currentTimeMillis() }
    fun clearFor(id: String) { infoCache.remove(id); infoCacheAt.remove(id) }
    fun clearAllForIds(ids: Collection<String>) {
        ids.forEach { id ->
            infoCache.remove(id)
            infoCacheAt.remove(id)
        }
    }
    fun prune(currentIds: Set<String>) {
        val now = System.currentTimeMillis()
        val toRemove = infoCache.keys.filter { id -> val expired = (now - (infoCacheAt[id] ?: 0L)) > INFO_TTL_MS; val far = id !in currentIds && infoCache.size > 12; expired || far }
        toRemove.forEach { infoCache.remove(it); infoCacheAt.remove(it) }
    }
}
