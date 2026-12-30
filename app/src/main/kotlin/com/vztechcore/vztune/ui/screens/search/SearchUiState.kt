/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search

import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.core.domain.search.SearchFilter
import com.vztechcore.vztune.core.domain.search.SearchHit
import com.vztechcore.vztune.core.domain.search.SearchSuggestions

data class SearchUiState(
    val query: String = "",
    val isFocused: Boolean = false,
    val selectedFilter: SearchFilter = SearchFilter.ALL,
    val hits: List<SearchHit> = emptyList(),
    val history: List<String> = emptyList(),
    // Tracks played from the Search screen, most recent first.
    val recentTracks: List<Track> = emptyList(),
    val suggestions: SearchSuggestions = SearchSuggestions(),
    val suggestionSources: Map<String, Set<com.vztechcore.vztune.core.domain.music.Source>> = emptyMap(),
    val relatedQueries: List<String> = emptyList(),
    val profileVisits: List<SearchProfileVisit> = emptyList(),
    val historyQueryTimes: Map<String, Long> = emptyMap(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasSearched: Boolean = false,
    val hasMore: Boolean = false,
    val isBuildingQueue: Boolean = false,
    val errorMessage: String? = null,
    val extrasQuery: String = "",
    val extrasLoading: Boolean = false,
    val accounts: List<SearchHit.ArtistHit> = emptyList(),
    val shorts: List<SearchHit.ShortHit> = emptyList(),
    val featured: SearchFeaturedProfile? = null,
    val linkMode: SearchLinkMode? = null,
) {
    val isEmptyResult: Boolean
        get() = hasSearched && !isLoading && errorMessage == null &&
            hits.isEmpty() && query.isNotBlank()

    // Home of the Search screen: recent tracks + search history (focused or not).
    val showHomeState: Boolean
        get() = query.isBlank() && !hasSearched

    val showSuggestionsState: Boolean
        get() = !hasSearched && query.isNotBlank() && !isLoading
}

data class SearchFeaturedProfile(
    val hit: SearchHit.ArtistHit,
    val visit: SearchProfileVisit,
    val handle: String?,
    val total: String?,
    val recent: List<SearchHit>,
    val subscriptionChannelId: String? = null,
)
