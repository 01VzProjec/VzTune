/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.library.list

import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import com.vztechcore.vztune.data.prefs.store.SavedShortSound
import com.vztechcore.vztune.data.prefs.store.VzCachePolicy
import com.vztechcore.vztune.ui.screens.library.LibraryShortcut
import com.vztechcore.vztune.ui.screens.library.SubscriptionOrigin

data class LibrarySubscription(val artist: FollowedArtist, val local: Boolean, val origins: Set<SubscriptionOrigin> = emptySet())

data class LibraryListUiState(
    val shortcut: LibraryShortcut,
    val tracks: List<Track> = emptyList(),
    val artists: List<FollowedArtist> = emptyList(),
    val subscriptions: List<LibrarySubscription> = emptyList(),
    val youtubeConnected: Boolean = false,
    val counts: Map<String, Int> = emptyMap(),
    val cachedBytes: Map<String, Long> = emptyMap(),
    val policy: VzCachePolicy = VzCachePolicy(),
    val sounds: List<SavedShortSound> = emptyList(),
) {
    val isArtistList: Boolean get() = shortcut == LibraryShortcut.FOLLOWED
    val emptyMessage: String get() = when (shortcut) {
        LibraryShortcut.FAVORITES -> "Você ainda não tem favoritos neste filtro."
        LibraryShortcut.MOST_PLAYED -> "Ainda não há reproduções neste filtro."
        LibraryShortcut.FOLLOWED -> "Nenhuma inscrição neste filtro."
        LibraryShortcut.DOWNLOADS -> "Nenhum download concluído neste filtro."
        LibraryShortcut.CACHE -> "Nenhum conteúdo em cache neste filtro."
        LibraryShortcut.SOUNDS -> "Nenhum som salvo. Os sons dos Shorts terão sua própria lista aqui."
    }
}
