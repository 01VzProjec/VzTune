/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

enum class SearchLinkMode(val label: String) {
    VIDEO("Vídeos"),
    SONG("Músicas"),
    SHORT("Shorts"),
}

sealed interface SearchLink {
    data class Playlist(
        val listId: String,
        val isMusicDomain: Boolean,
    ) : SearchLink

    data class Channel(
        val rawId: String,
        val isMusicDomain: Boolean,
        val needsResolve: Boolean,
    ) : SearchLink

    data class Video(
        val videoId: String,
    ) : SearchLink

    data class Song(
        val videoId: String,
    ) : SearchLink

    data class Short(
        val videoId: String,
    ) : SearchLink
}

private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val ALLOWED_HOSTS = setOf("youtube.com", "music.youtube.com", "youtu.be")
private val RAW_HOST_PREFIXES = listOf(
    "www.youtube.com",
    "m.youtube.com",
    "music.youtube.com",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
    "youtube.com",
    "youtu.be",
)

fun looksLikeSearchLink(input: String): Boolean {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return false
    val lower = trimmed.lowercase()
    if (lower.startsWith("http://") || lower.startsWith("https://")) return true
    if (lower.startsWith("www.")) return true
    return RAW_HOST_PREFIXES.any { prefix ->
        lower == prefix ||
            lower.startsWith("$prefix/") ||
            lower.startsWith("$prefix?") ||
            lower.startsWith("$prefix#")
    }
}

fun parseSearchLink(input: String): SearchLink? {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null

    val lower = trimmed.lowercase()
    val withScheme = when {
        lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
        "://" in trimmed -> return null
        looksLikeSearchLink(trimmed) -> "https://$trimmed"
        else -> return null
    }

    val withoutFragment = withScheme.substringBefore('#')
    val schemeSep = withoutFragment.indexOf("://")
    if (schemeSep <= 0) return null

    val scheme = withoutFragment.substring(0, schemeSep).lowercase()
    if (scheme != "http" && scheme != "https") return null

    val rest = withoutFragment.substring(schemeSep + 3)
    val pathStart = rest.indexOfFirst { it == '/' || it == '?' }
    val authority = if (pathStart >= 0) rest.substring(0, pathStart) else rest
    val pathAndQuery = if (pathStart >= 0) rest.substring(pathStart) else ""

    if (authority.isEmpty() || '@' in authority) return null
    val rawHost = authority.substringBefore(':').lowercase()
    val normalizedHost = normalizeHost(rawHost)
    if (normalizedHost !in ALLOWED_HOSTS) return null

    val rawPath = pathAndQuery.substringBefore('?')
    val rawQuery = if ('?' in pathAndQuery) pathAndQuery.substringAfter('?') else ""
    val queryParams = parseQueryParams(rawQuery)
    val segments = rawPath.split('/').filter { it.isNotEmpty() }

    // Validate `v` strictly whenever present (case-insensitive key matching).
    val hasVideoParam = queryParams.containsKey("v")
    val videoParam = queryParams["v"]
    if (hasVideoParam && (videoParam == null || !VIDEO_ID_REGEX.matches(videoParam))) {
        return null
    }

    val listId = queryParams["list"]?.takeIf { it.isNotBlank() && it.none(Char::isWhitespace) }

    if (normalizedHost == "youtu.be") {
        // Limitation: youtu.be/<id> URLs do not distinguish Shorts from standard videos.
        if (segments.size != 1) return null
        val id = segments[0]
        if (!VIDEO_ID_REGEX.matches(id)) return null
        return SearchLink.Video(videoId = id)
    }

    val isMusicDomain = normalizedHost == "music.youtube.com"
    val first = segments.firstOrNull()?.lowercase() ?: return null

    return when {
        first == "watch" -> when {
            videoParam != null -> {
                if (isMusicDomain) SearchLink.Song(videoId = videoParam)
                else SearchLink.Video(videoId = videoParam)
            }
            listId != null -> SearchLink.Playlist(listId = listId, isMusicDomain = isMusicDomain)
            else -> null
        }

        first == "shorts" -> {
            val id = segments.getOrNull(1) ?: return null
            if (!VIDEO_ID_REGEX.matches(id)) return null
            SearchLink.Short(videoId = id)
        }

        first == "playlist" -> {
            if (listId == null) return null
            SearchLink.Playlist(listId = listId, isMusicDomain = isMusicDomain)
        }

        first == "channel" -> {
            val rawId = segments.getOrNull(1)?.takeIf { it.startsWith("UC") && it.length > 2 } ?: return null
            SearchLink.Channel(rawId = rawId, isMusicDomain = isMusicDomain, needsResolve = false)
        }

        segments[0].startsWith("@") -> {
            val handle = segments[0].takeIf { it.length > 1 } ?: return null
            SearchLink.Channel(rawId = handle, isMusicDomain = isMusicDomain, needsResolve = true)
        }

        first == "c" || first == "user" -> {
            val name = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            SearchLink.Channel(rawId = "${segments[0]}/$name", isMusicDomain = isMusicDomain, needsResolve = true)
        }

        isMusicDomain && (first == "artist" || first == "browse") -> {
            val rawId = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            SearchLink.Channel(
                rawId = rawId,
                isMusicDomain = true,
                needsResolve = !rawId.startsWith("UC"),
            )
        }

        else -> null
    }
}

private fun normalizeHost(rawHost: String): String {
    var host = rawHost
    while (host.startsWith("www.") || host.startsWith("m.")) {
        host = when {
            host.startsWith("www.") -> host.removePrefix("www.")
            else -> host.removePrefix("m.")
        }
    }
    return if (host == "youtube-nocookie.com") "youtube.com" else host
}

private fun parseQueryParams(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val result = LinkedHashMap<String, String>()
    for (part in rawQuery.split('&')) {
        if (part.isEmpty()) continue
        val eq = part.indexOf('=')
        val rawKey = if (eq >= 0) part.substring(0, eq) else part
        val rawVal = if (eq >= 0) part.substring(eq + 1) else ""
        val key = percentDecode(rawKey).lowercase()
        val value = percentDecode(rawVal)
        result.putIfAbsent(key, value)
    }
    return result
}

private fun percentDecode(value: String): String {
    if ('%' !in value && '+' !in value) return value
    val bytes = ByteArray(value.length)
    var out = 0
    var i = 0
    while (i < value.length) {
        val c = value[i]
        when {
            c == '+' -> {
                bytes[out++] = ' '.code.toByte()
                i++
            }
            c == '%' && i + 2 < value.length -> {
                val hi = value[i + 1].digitToIntOrNull(16)
                val lo = value[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    bytes[out++] = ((hi shl 4) or lo).toByte()
                    i += 3
                } else {
                    bytes[out++] = c.code.toByte()
                    i++
                }
            }
            else -> {
                val encoded = c.toString().toByteArray(Charsets.UTF_8)
                for (b in encoded) {
                    if (out < bytes.size) bytes[out++] = b
                }
                i++
            }
        }
    }
    return String(bytes, 0, out, Charsets.UTF_8)
}
