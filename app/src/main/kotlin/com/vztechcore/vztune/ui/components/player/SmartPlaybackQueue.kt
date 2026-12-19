/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.player

import com.vztechcore.vztune.core.domain.music.*
import java.text.Normalizer
import java.util.Locale

internal object SmartPlaybackQueue {
    private val accents = Regex("\\p{M}+")
    private val delimiters = Regex("[^\\p{L}\\p{N}]+")
    private val collaborators = Regex("\\s*(?:,|;|&|\\bfeat\\.?|\\bft\\.?)\\s*")
    private val generic = setOf("video", "videos", "musica", "music", "oficial", "official", "audio", "shorts", "episodio", "remastered", "versao", "desconhecido", "unknown", "artista desconhecido", "canal desconhecido", "unknown artist")
    private fun norm(s: String) = accents.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").trim().lowercase(Locale.ROOT)
    private fun tokens(s: String) = delimiters.split(norm(s)).filter { it.length >= 4 && it !in generic && it.any(Char::isLetter) }.toSet()
    fun build(seed: Track, candidates: List<Track>): List<Track> {
        val kind = seed.libraryMediaKind()
        if (kind == LibraryMediaKind.SHORT) return listOf(seed)
        val creator = norm(seed.artist)
        val artists = collaborators.split(creator).filter { it.isNotBlank() && it !in generic }.toSet()
        val title = tokens(seed.title)
        val album = norm(seed.album.orEmpty())
        return listOf(seed) + candidates.asSequence().filter { it.id.isNotBlank() && it.id != seed.id && it.libraryMediaKind() == kind }
            .mapNotNull { track ->
                val owner = norm(track.artist)
                val sameCreator = creator.isNotBlank() && creator !in generic && creator == owner
                val sameArtist = kind == LibraryMediaKind.MUSIC && collaborators.split(owner).any { it in artists }
                val sameAlbum = sameArtist && album.isNotBlank() && album == norm(track.album.orEmpty())
                val shared = title.intersect(tokens(track.title))
                val topic = shared.size >= 2 || shared.any { it.length >= 6 }
                val score = (if (sameCreator) 32 else if (sameArtist) 24 else 0) +
                    (if (sameAlbum) 20 else 0) + (if (topic) 18 + shared.size * 3 else 0)
                if (score > 0) track to score else null
            }.sortedByDescending { it.second }.distinctBy { it.first.id }.take(24).map { it.first }.toList()
    }
}
