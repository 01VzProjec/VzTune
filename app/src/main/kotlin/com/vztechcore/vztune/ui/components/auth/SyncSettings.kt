/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.auth

import android.content.Context

data class SyncSettings(
    val autoSyncEnabled: Boolean = true,
    val intervalMinutes: Int = 3,
    val showLastSync: Boolean = true
) {
    val intervalMillis: Long get() = intervalMinutes.coerceIn(1, 60).toLong() * 60L * 1000L
    companion object {
        const val DEFAULT_INTERVAL_MINUTES = 3
    }
}

object SyncSettingsStore {
    private const val PREFS = "vztune_sync_settings"
    private const val KEY_AUTO = "auto_sync_enabled"
    private const val KEY_INTERVAL = "interval_minutes"

    fun load(context: Context): SyncSettings {
        return try {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            SyncSettings(
                autoSyncEnabled = p.getBoolean(KEY_AUTO, true),
                intervalMinutes = p.getInt(KEY_INTERVAL, SyncSettings.DEFAULT_INTERVAL_MINUTES).coerceIn(1, 60)
            )
        } catch (_: Exception) { SyncSettings() }
    }

    fun save(context: Context, settings: SyncSettings) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_AUTO, settings.autoSyncEnabled)
                .putInt(KEY_INTERVAL, settings.intervalMinutes.coerceIn(1, 60))
                .apply()
        } catch (_: Exception) { }
    }
}
