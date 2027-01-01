/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.music

data class Artist(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
    val source: Source,

    val subscribers: String? = null,
    val verifiedKind: VerifiedKind = VerifiedKind.NONE,
)

data class BrowseRef(
    val browseId: String,
    val params: String? = null,
)

enum class ArtistListKind { SONGS, VIDEOS, ALBUMS, SINGLES, FEATURED }
