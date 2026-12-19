/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.settings

/**
 * Global app settings persisted via AppSettingsStore.
 * Pure domain model — no Android or DataStore types leak here.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val lastSearchTab: String = "ALL",
)
