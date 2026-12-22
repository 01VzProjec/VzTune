/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.models

import com.vztechcore.vztune.core.domain.music.VerifiedKind
import kotlinx.serialization.Serializable

@Serializable
data class FollowedArtist(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
    // Canal do YouTube seguido abre como canal, nao como artista do YT Music.
    // Default false = compat com os salvos antigos (sem esse campo).
    val isYouTubeChannel: Boolean = false,
    val handle: String? = null,
    val subscriberLabel: String? = null,
    val verifiedKind: VerifiedKind = VerifiedKind.NONE,
)
