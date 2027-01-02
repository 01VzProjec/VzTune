/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ActiveAccountScope {
    const val DEFAULT_LOCAL_ID = "local_default"
    const val INCOGNITO_ID = "incognito"

    private val sanitizeRegex = Regex("[^A-Za-z0-9_-]")

    private val _accountId = MutableStateFlow(DEFAULT_LOCAL_ID)
    val accountId: StateFlow<String> = _accountId.asStateFlow()

    val currentId: String
        get() = _accountId.value

    fun set(rawId: String?) {
        val clean = rawId?.trim().orEmpty().replace(sanitizeRegex, "_")
        _accountId.value = if (clean.isBlank()) INCOGNITO_ID else clean
    }

    fun setIncognito() {
        _accountId.value = INCOGNITO_ID
    }
}
