/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.settings

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val lastSearchTab: String = "ALL",
)
