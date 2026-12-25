/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import com.vztechcore.vztune.core.domain.music.VerifiedKind
import com.vztechcore.vztune.core.domain.music.mergeVerification
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import com.vztechcore.vztune.data.prefs.models.FollowedArtist

@Singleton
class FollowedArtistsStore @Inject constructor(
    @ApplicationContext context: Context,
) : JsonListStore<FollowedArtist>(
    context = context,
    storeName = "vztune_followed_artists",
    keyName = "artists",
    serializer = FollowedArtist.serializer(),
    idOf = { it.id },
) {
    fun isFollowing(artistId: String) = contains(artistId)

    suspend fun mergeVerifications(kinds: Map<String, VerifiedKind>) = edit { current ->
        current.map { artist ->
            val kind = kinds[artist.id] ?: return@map artist
            artist.copy(verifiedKind = artist.verifiedKind.mergeVerification(kind))
        }
    }
}
