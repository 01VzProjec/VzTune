/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.ytmusic

import java.text.Normalizer

internal object ArtistResolver {

    fun normalize(raw: String): String {
        var s = raw.trim().lowercase()
        s = s.removeSuffix(" - topic").removeSuffix("- topic").trim()
        s = Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        s = s.replace(Regex("[^a-z0-9 ]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    fun isTopicName(raw: String): Boolean =
        raw.contains(" - topic", ignoreCase = true) || raw.trim().endsWith("topic", ignoreCase = true)

    fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLength = lhs.length
        val rhsLength = rhs.length
        var cost = IntArray(lhsLength + 1) { it }
        var newCost = IntArray(lhsLength + 1) { 0 }
        for (i in 1..rhsLength) {
            newCost[0] = i
            for (j in 1..lhsLength) {
                val editCost = if (lhs[j - 1] == rhs[i - 1]) 0 else 1
                val costReplace = cost[j - 1] + editCost
                val costInsert = cost[j] + 1
                val costDelete = newCost[j - 1] + 1
                newCost[j] = minOf(costInsert, costDelete, costReplace)
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[lhsLength]
    }

    fun distance(query: String, candidateName: String): Int =
        levenshtein(normalize(query), normalize(candidateName))

    fun titlesMatch(catalogTitle: String, targetTitle: String): Boolean {
        val a = normalize(catalogTitle)
        val b = normalize(targetTitle)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true

        if (a.contains(b) || b.contains(a)) return true

        val maxDist = maxOf(2, b.length / 5)
        return levenshtein(a, b) <= maxDist
    }

    fun playlistContains(
        featured: List<com.vztechcore.vztune.core.domain.music.Playlist>,
        playlistId: String?,
        playlistTitle: String?,
    ): Boolean {
        if (!playlistId.isNullOrBlank()) {
            if (featured.any { it.id == playlistId }) return true
        }
        if (!playlistTitle.isNullOrBlank()) {
            if (featured.any { titlesMatch(it.title, playlistTitle) }) return true
        }
        return false
    }

    fun catalogContains(
        topSongTitles: List<String>,
        videoTitles: List<String>,
        albumTitles: List<String>,
        singleTitles: List<String>,
        trackTitle: String?,
        albumTitle: String?,
    ): Boolean {
        if (!trackTitle.isNullOrBlank()) {
            val hit = (topSongTitles + videoTitles).any { titlesMatch(it, trackTitle) }
            if (hit) return true
        }
        if (!albumTitle.isNullOrBlank()) {
            val hit = (albumTitles + singleTitles).any { titlesMatch(it, albumTitle) }
            if (hit) return true
        }
        return false
    }
}
