/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.search

sealed interface SearchResult {
    data class Success(
        val hits: List<SearchHit>,
        val hasMore: Boolean,
    ) : SearchResult

    data class Failure(val message: String) : SearchResult
}
