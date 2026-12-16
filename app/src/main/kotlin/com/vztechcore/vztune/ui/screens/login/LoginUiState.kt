// Copyright (C) 2026 VzTechCore - Vtzin x
// UI state for the YouTube login / accounts / settings screen.
package com.vztechcore.vztune.ui.screens.login

import com.vztechcore.vztune.data.auth.YouTubeAccount

data class LoginUiState(
    val accounts: List<YouTubeAccount> = emptyList(),
    val activeAccount: YouTubeAccount? = null,
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val showWebView: Boolean = false,
    val showManual: Boolean = false,
    val manualCookies: String = "",
    val autoSync: Boolean = true,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val lastSyncLabel: String? = null,
) {
    val isLoggedIn: Boolean get() = activeAccount != null
}
