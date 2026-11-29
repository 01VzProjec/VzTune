#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit_shorts.py - VzTune: SHORTS PREFETCH V2 - SO O SISTEMA NOVO
NAO APAGA NADA, SO ADICIONA O SISTEMA NOVO.
So adiciona o sistema novo de cache / prefetch nos Shorts.

Teu esquema:
  Estando no Short 3:
    -2 e -1: KEEP. Ja estao guardados, nao rebaixa se valido por 30 min.
    +1 (teu "short 2"): FULL. Fast-path InnerTube + warm 600KB (~3s) WiFi / 350KB dados.
    +2 (teu "short 1"): PEEK. Fast-path + warm 300KB (~1.5s) 360p, delay 800ms.
  Janela total: [-2, -1, ATUAL, +1, +2]

O que muda (so ShortsViewModel.kt):
  - infoCache ganha timestamp + getValidCached / putCached / pruneCache
  - player usa CacheDataSource + SimpleCache 250MB LRU em vez de DefaultHttpDataSource puro
  - prefetchAround nao chama mais getShortPlaybackInfo pesado (NewPipe + comentarios)
    chama so getShortStreamsFast (1 request InnerTube) + warm dos primeiros bytes
  - onPageSettled reusa cache valido, e se for fast-only busca detalhes depois sem reiniciar video
  - scroll rapido cancela prefetch fora da janela

Uso na raiz do projeto:
  python3 edit_shorts.py --dry
  python3 edit_shorts.py
Se ja tiver aplicado, ele pula e nao duplica.
"""
import os
import sys
import re

ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def read_file(rel):
    path = os.path.join(ROOT, rel)
    if not os.path.exists(path):
        print("ERRO: nao achei " + rel)
        sys.exit(1)
    return path, open(path, encoding="utf-8").read()

def write_file(path, rel, content):
    if DRY:
        print("DRY - nao gravei " + rel)
        return
    open(path, "w", encoding="utf-8", newline="\n").write(content)
    print("GRAVADO: " + rel)

SHORTS_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"

SHORTS_CACHE_BLOCK = """    // ============ SHORTS PREFETCH V2 - JANELA [-2, -1, ATUAL, +1, +2] ============
    // Teu esquema: estando no 3, -1 e -2 ja estao guardados, +1 ja baixa cache cheio, +2 so pega pico.
    // -1, -2: KEEP. Nao re-baixa se valido por 30 min, nao apaga ao trocar de pagina.
    // +1 (teu "short 2"): FULL. Fast-path InnerTube + warm 600KB (~3s) em WiFi, 350KB em dados.
    // +2 (teu "short 1"): PEEK. Fast-path + warm 300KB (~1.5s) em 360p, delay 800ms pra nao roubar banda.
    // Info TTL 30 min: URL googlevideo dura ~6h, 30 min e seguro. Bytes ficam no SimpleCache 250MB LRU.
    private val infoCacheAt = mutableMapOf<String, Long>()
    private val SHORTS_INFO_TTL_MS = 30L * 60L * 1000L
    private val SHORTS_CACHE_BYTES = 250L * 1024L * 1024L

    @OptIn(UnstableApi::class)
    private val shortsCache: SimpleCache by lazy {
        SimpleCache(File(context.cacheDir, "shorts_cache"), LeastRecentlyUsedCacheEvictor(SHORTS_CACHE_BYTES), StandaloneDatabaseProvider(context))
    }

    @OptIn(UnstableApi::class)
    private val cacheDataSourceFactory: CacheDataSource.Factory by lazy {
        CacheDataSource.Factory().setCache(shortsCache).setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
    }

    private fun getValidCached(id: String): YouTubeRepository.ShortPlaybackInfo? {
        val info = infoCache[id] ?: return null
        val at = infoCacheAt[id] ?: return null
        if (System.currentTimeMillis() - at > SHORTS_INFO_TTL_MS) {
            infoCache.remove(id)
            infoCacheAt.remove(id)
            return null
        }
        return info
    }

    private fun putCached(id: String, info: YouTubeRepository.ShortPlaybackInfo) {
        infoCache[id] = info
        infoCacheAt[id] = System.currentTimeMillis()
    }

    private fun isFastOnly(info: YouTubeRepository.ShortPlaybackInfo): Boolean {
        return info.description == null && info.viewCount == null && info.likeCount == null
    }

    private fun pruneCache(current: Int) {
        val keep = (current - 2..current + 2).mapNotNull { items.getOrNull(it)?.id }.toSet()
        val now = System.currentTimeMillis()
        val toRemove = infoCache.keys.filter { id ->
            val expired = (now - (infoCacheAt[id] ?: 0L)) > SHORTS_INFO_TTL_MS
            val far = id !in keep && infoCache.size > 12
            expired || far
        }
        toRemove.forEach { infoCache.remove(it); infoCacheAt.remove(it) }
        val it = prefetchJobs.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val idx = items.indexOfFirst { t -> t.id == e.key }
            val farJob = idx == -1 || idx < current - 2 || idx > current + 2
            if (farJob) {
                e.value.cancel()
                it.remove()
            }
        }
    }

"""

SHORTS_PREFETCH_NEW = """    // SHORTS_PREFETCH_V2
    private fun prefetchAround(index: Int) {
        pruneCache(index)
        // -1 e -2: ja estao guardados, nao faz nada.
        // +1: FULL, +2: PEEK. Nada de getShortPlaybackInfo pesado no prefetch.
        val fullTrack = items.getOrNull(index + 1)
        if (fullTrack != null && getValidCached(fullTrack.id) == null && prefetchJobs[fullTrack.id]?.isActive != true) {
            prefetchJobs[fullTrack.id] = viewModelScope.launch {
                prefetchOne(fullTrack.id, maxBytes = if (isWifi()) 600L * 1024L else 350L * 1024L, delayMs = 0L)
            }
        }
        val peekTrack = items.getOrNull(index + 2)
        if (peekTrack != null && getValidCached(peekTrack.id) == null && prefetchJobs[peekTrack.id]?.isActive != true) {
            prefetchJobs[peekTrack.id] = viewModelScope.launch {
                prefetchOne(peekTrack.id, maxBytes = 300L * 1024L, delayMs = 800L)
            }
        }
    }

    private fun pickPrefetchStream(streams: List<YouTubeRepository.ShortVideoStream>): YouTubeRepository.ShortVideoStream? {
        if (streams.isEmpty()) return null
        return streams.sortedBy { it.height }.firstOrNull { it.height in 360..480 }
            ?: streams.sortedBy { it.height }.firstOrNull { it.height in 240..360 }
            ?: streams.minByOrNull { it.height }
    }

    private suspend fun prefetchOne(videoId: String, maxBytes: Long, delayMs: Long) {
        if (delayMs > 0L) delay(delayMs)
        val fast = musicRepository.getShortStreamsFast(videoId)
        if (fast.isEmpty()) return
        putCached(videoId, YouTubeRepository.ShortPlaybackInfo(streams = fast))
        val pick = pickPrefetchStream(fast) ?: return
        warmPeekBytes(pick, maxBytes)
    }

    @OptIn(UnstableApi::class)
    private suspend fun warmPeekBytes(stream: YouTubeRepository.ShortVideoStream, maxBytes: Long) {
        withContext(Dispatchers.IO) {
            runCatching {
                warmOneUrl(stream.url, maxBytes)
                stream.audioUrl?.let { warmOneUrl(it, maxBytes / 2) }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun warmOneUrl(url: String, maxBytes: Long) {
        if (url.isBlank() || maxBytes <= 0L) return
        var ds: androidx.media3.datasource.DataSource? = null
        try {
            ds = cacheDataSourceFactory.createDataSource()
            val spec = DataSpec(Uri.parse(url))
            ds.open(spec)
            val buf = ByteArray(32 * 1024)
            var readTotal = 0L
            while (readTotal < maxBytes) {
                val n = ds.read(buf, 0, buf.size)
                if (n == -1) break
                readTotal += n
            }
        } catch (_: Exception) {
        } finally {
            runCatching { ds?.close() }
        }
    }

"""

def main():
    print("=== VzTune SHORTS PREFETCH V2 - so sistema novo ===")
    if DRY:
        print("MODO DRY-RUN: nao vou gravar nada")
    print("")
    path, s = read_file(SHORTS_REL)
    if "SHORTS_PREFETCH_V2" in s:
        print("OK - ja aplicado, pulei: " + SHORTS_REL)
        return
    orig = s
    # 1. Imports
    imports_to_add = [
        "import android.net.Uri",
        "import androidx.media3.common.util.UnstableApi",
        "import androidx.media3.datasource.DataSpec",
        "import androidx.media3.datasource.cache.CacheDataSource",
        "import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor",
        "import androidx.media3.datasource.cache.SimpleCache",
        "import androidx.media3.database.StandaloneDatabaseProvider",
        "import kotlinx.coroutines.Dispatchers",
        "import kotlinx.coroutines.delay",
        "import kotlinx.coroutines.withContext",
        "import java.io.File",
    ]
    for imp in imports_to_add:
        if imp not in s:
            anchor = "import androidx.media3.datasource.DefaultHttpDataSource"
            if anchor in s:
                s = s.replace(anchor, anchor + "\n" + imp, 1)
            else:
                m = re.search(r"import .+\n", s)
                if m:
                    s = s[:m.end()] + imp + "\n" + s[m.end():]
            print("OK - import " + imp)
    # 2. Bloco cache
    anchor_info = "    private val infoCache = mutableMapOf<String, YouTubeRepository.ShortPlaybackInfo>()"
    if anchor_info not in s:
        print("ERRO: nao achei infoCache em " + SHORTS_REL)
        sys.exit(1)
    s = s.replace(anchor_info, anchor_info + "\n" + SHORTS_CACHE_BLOCK, 1)
    print("OK - bloco cache TTL 30min + SimpleCache 250MB")
    # 3. Troca prefetchAround
    start = s.find("    private fun prefetchAround")
    if start == -1:
        start = s.find("private fun prefetchAround")
    if start == -1:
        print("ERRO: nao achei prefetchAround")
        sys.exit(1)
    end = s.find("    private fun keyOf", start)
    if end == -1:
        end = s.find("private fun keyOf", start)
    if end == -1:
        print("ERRO: nao achei keyOf depois de prefetchAround")
        sys.exit(1)
    s = s[:start] + SHORTS_PREFETCH_NEW + s[end:]
    print("OK - prefetchAround V2 (+1 FULL, +2 PEEK, -1/-2 KEEP)")
    # 4. onPageSettled usa getValidCached
    if "        val cached = infoCache[track.id]" in s:
        s = s.replace("        val cached = infoCache[track.id]", "        val cached = getValidCached(track.id)", 1)
        print("OK - onPageSettled usa getValidCached")
    elif "val cached = infoCache[track.id]" in s:
        s = s.replace("val cached = infoCache[track.id]", "val cached = getValidCached(track.id)", 1)
        print("OK - onPageSettled usa getValidCached (variacao)")
    else:
        print("AVISO: nao achei val cached = infoCache")
    # 5. cached fast-only busca detalhes depois
    old_cached_block = """        if (cached != null) {
            playStream(pickStream(cached.streams, _state.value.qualityMode), 0L)
            return
        }"""
    new_cached_block = """        if (cached != null) {
            playStream(pickStream(cached.streams, _state.value.qualityMode), 0L)
            if (isFastOnly(cached)) {
                loadJob = viewModelScope.launch {
                    val full2 = musicRepository.getShortPlaybackInfo(track.id)
                    if (full2 != null) {
                        putCached(track.id, full2)
                        if (_state.value.index == index) {
                            _state.update { it.copy(info = full2, isLoading = false) }
                        }
                    }
                }
            }
            return
        }"""
    if old_cached_block in s:
        s = s.replace(old_cached_block, new_cached_block, 1)
        print("OK - cached fast-only busca detalhes depois")
    else:
        pat = re.compile(r"(if \(cached != null\) \{\s*playStream\(pickStream\(cached\.streams[^\n]*\n\s*return\s*\})", re.MULTILINE)
        m = pat.search(s)
        if m:
            old_seg = m.group(1)
            new_seg = old_seg.replace("return", """if (isFastOnly(cached)) {
                loadJob = viewModelScope.launch {
                    val full2 = musicRepository.getShortPlaybackInfo(track.id)
                    if (full2 != null) {
                        putCached(track.id, full2)
                        if (_state.value.index == index) {
                            _state.update { it.copy(info = full2, isLoading = false) }
                        }
                    }
                }
            }
            return""", 1)
            s = s.replace(old_seg, new_seg, 1)
            print("OK - cached fast-only (variacao regex)")
        else:
            print("AVISO: nao apliquei fast-only, play do cache ainda funciona")
    # 6. putCached no full
    if "infoCache[track.id] = full" in s:
        s = s.replace("infoCache[track.id] = full", "putCached(track.id, full)", 1)
        print("OK - putCached full")
    # 7. playStream usa cache
    old_factory = "val factory = ProgressiveMediaSource.Factory(DefaultHttpDataSource.Factory())"
    if old_factory in s:
        s = s.replace(old_factory, "val factory = ProgressiveMediaSource.Factory(cacheDataSourceFactory)", 1)
        print("OK - playStream usa CacheDataSource")
    else:
        print("AVISO: nao achei factory do playStream")
    # 8. OptIn
    if "private fun playStream" in s and "@OptIn(UnstableApi::class)\n    private fun playStream" not in s:
        s = s.replace("    private fun playStream", "    @OptIn(UnstableApi::class)\n    private fun playStream", 1)
        print("OK - @OptIn no playStream")
    if s != orig:
        write_file(path, SHORTS_REL, s)
    print("")
    print("=== FIM ===")
    if DRY:
        print("DRY-RUN ok. Roda sem --dry: python3 edit_shorts.py")
    else:
        print("Aplicado. Testa: abre Shorts no 3, espera 1s, swipe pro +1 sem loading, volta pro -1 na hora.")

if __name__ == "__main__":
    main()
