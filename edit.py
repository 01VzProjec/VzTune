#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit.py - FIX AUDIO ORIGINAL PT-BR + TITULOS PT-BR
Problema: videos e Shorts do JazzGhost, Athos e outros canais BR tavam vindo com audio dublado em ingles
e titulo as vezes em ingles, mesmo o canal sendo brasileiro.

Causa raiz (achei no dump):
  - getStreamUrl e getAudioStreamInfo pegavam o audio pelo MAIOR BITRATE, sem olhar lingua.
    A dublagem em ingles muitas vezes tem bitrate maior, entao ela vencia.
  - extractFromUrl (fallback NewPipe) fazia a mesma coisa: maxBy bitrate.
  - pickBestAudio e pickInnerTubeAudio ja tinham uma ideia de score, mas fraco (4 pontos)
    e so usado nos Shorts, nao no player principal.
  - InnerTube usava hl="pt" em vez de hl="pt-BR" e NewPipeDownloader nao mandava Accept-Language,
    entao alguns titulos vinham traduzidos pra ingles.

O que esse edit.py faz:
  1. Cria 2 helpers em YouTubeRepository: scoreInnerTubeAudioFormat + scoreNewPipeAudio
     - ORIGINAL +100, portugues +80, id pt +60, default +20, id 0 +20
     - English / dublado sem ser original: -80 / -60 / -40
     - Bitrate so desempatar, nunca decidir sozinho
  2. Usa esse score em getStreamUrl (InnerTube), getAudioStreamInfo (InnerTube + NewPipe),
     extractFromUrl, pickBestAudio e pickInnerTubeAudio (Shorts)
  3. Troca hl "pt" -> "pt-BR" em Innertube.kt e InnerTubeYouTube.kt
  4. Adiciona Accept-Language pt-BR no NewPipeDownloader
  5. Nao apaga nenhum arquivo, nao mexe em UI, nao muda funcao de download

Uso:
  python3 edit.py --dry  -> so mostra, nao muda nada
  python3 edit.py         -> aplica de verdade
"""

import os
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def apply_file(rel, replacements):
    path = os.path.join(ROOT, rel)
    if not os.path.exists(path):
        print("ERRO: nao achei " + rel)
        sys.exit(1)
    s = open(path, encoding="utf-8").read()
    orig = s
    for name, old, new in replacements:
        cnt = s.count(old)
        if cnt == 0:
            print("ERRO: trecho nao achado em " + rel + " : " + name)
            print("  -> ja aplicado ou arquivo mudou. Abortando pra nao quebrar.")
            sys.exit(1)
        if cnt != 1:
            print("ERRO: trecho achado " + str(cnt) + "x em " + rel + " : " + name + " (esperado 1)")
            sys.exit(1)
        s = s.replace(old, new)
        print("OK - " + rel + " : " + name)
    if s == orig:
        print("AVISO: nada mudou em " + rel)
        return
    if DRY:
        print("DRY - nao gravei " + rel)
        return
    open(path, "w", encoding="utf-8", newline="\n").write(s)
    print("GRAVADO: " + rel)

# ============ 1. YouTubeRepository.kt ============
YT_REPO = "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt"

HELPERS_OLD = "    // ================= STREAM RESOLUTION =================\n"
HELPERS_NEW = """    // ================= FIX AUDIO ORIGINAL PT-BR =================
    // JazzGhost, Athos e outros canais BR tem 2 faixas: original PT e dublada EN.
    // Antes: escolhia pelo maior bitrate, e a dublagem EN vencia.
    // Agora: score por lingua e original, bitrate so desempatar.
    // Score: ORIGINAL +100, portugues +80, id pt +60, default +20, id 0 +20, id .4 +10
    // Penalidade: english/ingles -80, id en -60, dub sem original -40
    private fun scoreInnerTubeAudioFormat(track: org.json.JSONObject?): Int {
        if (track == null) return 0
        val id = track.optString("id").orEmpty().lowercase()
        val display = track.optString("displayName").orEmpty().lowercase()
        val isDefault = track.optBoolean("audioIsDefault", false)
        var score = 0
        if (display.contains("original")) score += 100
        if (display.contains("portugu")) score += 80
        if (id.startsWith("pt")) score += 60
        if (id == "0" || id == "pt-br" || id == "pt") score += 20
        if (isDefault) score += 20
        if (id.endsWith(".4")) score += 10
        if (display.contains("english") || display.contains("ingles")) score -= 80
        if (id.startsWith("en")) score -= 60
        if (display.contains("dub") && !display.contains("original")) score -= 40
        return score
    }

    private fun scoreNewPipeAudio(s: AudioStream): Int {
        var v = 0
        val type = runCatching { s.audioTrackType?.name }.getOrNull().orEmpty()
        val lang = runCatching { s.audioLocale?.language }.getOrNull().orEmpty().lowercase()
        val trackId = runCatching { s.audioTrackId }.getOrNull().orEmpty().lowercase()
        if (type == "ORIGINAL") v += 100
        if (lang == "pt" || lang.startsWith("pt")) v += 80
        if (trackId.startsWith("pt")) v += 60
        if (lang == "en" || trackId.startsWith("en")) v -= 80
        if (type == "DUBBED" || type == "DESCRIPTIVE") v -= 40
        return v
    }

    // ================= STREAM RESOLUTION =================
"""

GETSTREAM_OLD = """            var bestUrl: String? = null
            var bestBitrate = -1L
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.contains("audio")) continue
                    val bitrate = f.optLong("bitrate", 0)
                    val url = f.optString("url").takeIf { it.isNotBlank() }
                    if (url != null && bitrate > bestBitrate) {
                        bestBitrate = bitrate
                        bestUrl = url
                    }
                }
            }"""
GETSTREAM_NEW = """            var bestUrl: String? = null
            var bestScore = -1000
            var bestBitrate = -1L
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.contains("audio")) continue
                    val bitrate = f.optLong("bitrate", 0)
                    val url = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val score = scoreInnerTubeAudioFormat(f.optJSONObject("audioTrack"))
                    if (score > bestScore || (score == bestScore && bitrate > bestBitrate)) {
                        bestScore = score
                        bestBitrate = bitrate
                        bestUrl = url
                    }
                }
            }"""

AUDIOINFO_IT_OLD = """            var bestItag: String? = null
            var bestMime: String? = null
            var bestBitrate5 = -1L
            if (adaptive5 != null) {
                for (i in 0 until adaptive5.length()) {
                    val f = adaptive5.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.contains("audio")) continue
                    val bitrate = f.optLong("bitrate", 0)
                    if (bitrate > bestBitrate5) {
                        bestBitrate5 = bitrate
                        bestItag = f.optString("itag").takeIf { it.isNotBlank() }
                        bestMime = mime
                    }
                }
            }"""
AUDIOINFO_IT_NEW = """            var bestItag: String? = null
            var bestMime: String? = null
            var bestScore5 = -1000
            var bestBitrate5 = -1L
            if (adaptive5 != null) {
                for (i in 0 until adaptive5.length()) {
                    val f = adaptive5.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.contains("audio")) continue
                    val bitrate = f.optLong("bitrate", 0)
                    val score5 = scoreInnerTubeAudioFormat(f.optJSONObject("audioTrack"))
                    if (score5 > bestScore5 || (score5 == bestScore5 && bitrate > bestBitrate5)) {
                        bestScore5 = score5
                        bestBitrate5 = bitrate
                        bestItag = f.optString("itag").takeIf { it.isNotBlank() }
                        bestMime = mime
                    }
                }
            }"""

EXTRACT_OLD = """        val audioStreams = extractor.audioStreams
        val bestAudio: AudioStream? = audioStreams
            .filter { it.averageBitrate > 0 }
            .maxByOrNull { it.averageBitrate }
            ?: audioStreams.firstOrNull()"""
EXTRACT_NEW = """        val audioStreams = extractor.audioStreams
        val bestAudio: AudioStream? = audioStreams
            .filter { !it.content.isNullOrBlank() }
            .sortedWith(compareByDescending<AudioStream> { scoreNewPipeAudio(it) }.thenByDescending { it.averageBitrate })
            .firstOrNull()
            ?: audioStreams.firstOrNull()"""

AUDIOINFO_NP_OLD = """            val audio = extractor.audioStreams
                .filter { it.averageBitrate > 0 }
                .maxByOrNull { it.averageBitrate }
                ?: extractor.audioStreams.firstOrNull()"""
AUDIOINFO_NP_NEW = """            val audio = extractor.audioStreams
                .filter { !it.content.isNullOrBlank() }
                .sortedWith(compareByDescending<AudioStream> { scoreNewPipeAudio(it) }.thenByDescending { it.averageBitrate })
                .firstOrNull()
                ?: extractor.audioStreams.firstOrNull()"""

PICKBEST_OLD = """        fun score(s: AudioStream): Int {
            var v = 0
            if (runCatching { s.audioTrackType?.name }.getOrNull() == "ORIGINAL") v += 4
            if (runCatching { s.audioLocale?.language }.getOrNull() == "pt") v += 4
            if (runCatching { s.audioTrackId }.getOrNull().orEmpty().startsWith("pt")) v += 2
            return v
        }"""
PICKBEST_NEW = """        fun score(s: AudioStream): Int {
            return scoreNewPipeAudio(s)
        }"""

PICK_IT_OLD = """            val track = f.optJSONObject("audioTrack")
            val id = track?.optString("id").orEmpty()
            var score = 0
            if (id.startsWith("pt")) score += 4
            if (track?.optBoolean("audioIsDefault", false) == true) score += 2
            if (id.endsWith(".4")) score += 2"""
PICK_IT_NEW = """            val track = f.optJSONObject("audioTrack")
            val score = scoreInnerTubeAudioFormat(track)"""

# ============ 2. InnerTube hl fix ============
HL_OLD = 'put("hl", "pt")'
HL_NEW = 'put("hl", "pt-BR")'

# ============ 3. NewPipeDownloader Accept-Language ============
NP_DOWN_OLD = """        val requestBuilder = okhttp3.Request.Builder()
            .method(request.httpMethod(), requestBody)
            .url(request.url())
            .addHeader("User-Agent", USER_AGENT)"""
NP_DOWN_NEW = """        val requestBuilder = okhttp3.Request.Builder()
            .method(request.httpMethod(), requestBody)
            .url(request.url())
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.1")"""

def main():
    print("=== VzTune FIX Audio Original PT-BR ===")
    if DRY:
        print("MODO DRY-RUN: nao vou gravar nada")
    print("")
    apply_file(YT_REPO, [
        ("helpers score audio", HELPERS_OLD, HELPERS_NEW),
        ("getStreamUrl usa score", GETSTREAM_OLD, GETSTREAM_NEW),
        ("getAudioStreamInfo InnerTube usa score", AUDIOINFO_IT_OLD, AUDIOINFO_IT_NEW),
        ("extractFromUrl usa score", EXTRACT_OLD, EXTRACT_NEW),
        ("getAudioStreamInfo NewPipe usa score", AUDIOINFO_NP_OLD, AUDIOINFO_NP_NEW),
        ("pickBestAudio usa score novo", PICKBEST_OLD, PICKBEST_NEW),
        ("pickInnerTubeAudio usa score novo", PICK_IT_OLD, PICK_IT_NEW),
    ])
    print("")
    apply_file("data/src/main/kotlin/com/vztechcore/vztune/data/innertube/Innertube.kt", [
        ("hl pt -> pt-BR YT Music", HL_OLD, HL_NEW),
    ])
    apply_file("data/src/main/kotlin/com/vztechcore/vztune/data/innertube/InnerTubeYouTube.kt", [
        ("hl pt -> pt-BR YouTube", HL_OLD, HL_NEW),
    ])
    apply_file("data/src/main/kotlin/com/vztechcore/vztune/data/youtube/NewPipeDownloader.kt", [
        ("Accept-Language pt-BR", NP_DOWN_OLD, NP_DOWN_NEW),
    ])
    print("")
    print("=== FIM ===")
    if DRY:
        print("DRY-RUN ok. Roda sem --dry pra aplicar: python3 edit.py")
    else:
        print("Aplicado. Agora limpa cache do app e testa um video do JazzGhost e um Short do Athos.")
        print("Se ainda vier dublado, me manda o videoId que eu vejo o log do audioTrack.")

if __name__ == "__main__":
    main()
