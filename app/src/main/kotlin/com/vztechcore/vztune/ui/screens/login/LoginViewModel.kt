// Copyright (C) 2026 VzTechCore - Vtzin x
// ViewModel for LoginScreen: WebView cookies, manual paste,
// account switch / logout, and Library sync via LibraryAccountBridge.
// Does NOT touch VzAuth (OAuth) - both logins can coexist.
package com.vztechcore.vztune.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.data.auth.NotLoggedInException
import com.vztechcore.vztune.data.auth.YouTubeActionsRepository
import com.vztechcore.vztune.data.auth.YouTubeAuthRepository
import com.vztechcore.vztune.ui.screens.library.LibraryAccountBridge
import com.vztechcore.vztune.ui.screens.library.LibraryAccountSnapshot
import com.vztechcore.vztune.ui.screens.library.LibraryPlaylistItem
import com.vztechcore.vztune.ui.screens.library.LibraryRemoteSubscription
import com.vztechcore.vztune.ui.screens.library.SubscriptionOrigin
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val auth: YouTubeAuthRepository,
    private val actions: YouTubeActionsRepository,
    private val bridge: LibraryAccountBridge,
) : ViewModel() {

    private val local = MutableStateFlow(LoginUiState(autoSync = auth.isAutoSyncEnabled()))

    val uiState: StateFlow<LoginUiState> = combine(
        auth.accounts,
        auth.activeAccount,
        local,
    ) { accounts, active, base ->
        base.copy(accounts = accounts, activeAccount = active)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoginUiState())

    private fun update(transform: (LoginUiState) -> LoginUiState) {
        local.value = transform(local.value)
    }

    fun openWebView() = update { it.copy(showWebView = true, errorMessage = null, successMessage = null) }
    fun closeWebView() = update { it.copy(showWebView = false) }
    fun toggleManual() = update { it.copy(showManual = !it.showManual) }
    fun onManualCookiesChanged(value: String) = update { it.copy(manualCookies = value) }
    fun dismissMessage() = update { it.copy(errorMessage = null, successMessage = null) }

    fun setAutoSync(enabled: Boolean) {
        auth.setAutoSyncEnabled(enabled)
        update { it.copy(autoSync = enabled) }
    }

    /** Called once when the WebView reports a cookie jar with SAPISID. */
    fun onCookiesFromWebView(rawCookies: String) {
        if (rawCookies.isBlank()) return
        // Avoid double-login when onPageFinished fires twice.
        if (local.value.isLoading) return
        viewModelScope.launch {
            update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                val account = auth.loginWithCookies(rawCookies)
                update {
                    it.copy(
                        isLoading = false,
                        showWebView = false,
                        manualCookies = "",
                        successMessage = "Entrou como ${account.displayName()}.",
                    )
                }
                syncLibraryIfEnabled(showMessage = false)
            } catch (e: Exception) {
                update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Nao foi possivel entrar. Tente de novo.",
                    )
                }
            }
        }
    }

    fun submitManualCookies() {
        val raw = local.value.manualCookies
        if (raw.isBlank()) {
            update { it.copy(errorMessage = "Cole os cookies primeiro.") }
            return
        }
        viewModelScope.launch {
            update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                val account = auth.loginWithCookies(raw)
                update {
                    it.copy(
                        isLoading = false,
                        showManual = false,
                        manualCookies = "",
                        successMessage = "Entrou como ${account.displayName()}.",
                    )
                }
                syncLibraryIfEnabled(showMessage = false)
            } catch (e: Exception) {
                update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Cookie invalido.",
                    )
                }
            }
        }
    }

    fun switchAccount(id: String) {
        viewModelScope.launch {
            auth.switchAccount(id)
            update { it.copy(successMessage = "Conta trocada.") }
            syncLibraryIfEnabled(showMessage = false)
        }
    }

    fun logout(id: String) {
        viewModelScope.launch {
            auth.logout(id)
            if (auth.currentActive() == null) bridge.publish(null)
            update { it.copy(successMessage = "Saiu da conta. Cookies apagados deste celular.") }
        }
    }

    fun logoutAll() {
        viewModelScope.launch {
            auth.logoutAll()
            bridge.publish(null)
            update { it.copy(successMessage = "Saiu de todas as contas.") }
        }
    }

    fun syncLibrary() = syncLibraryIfEnabled(showMessage = true)

    private fun syncLibraryIfEnabled(showMessage: Boolean) {
        if (!local.value.autoSync && !showMessage) return
        viewModelScope.launch {
            update { it.copy(isSyncing = true, errorMessage = null) }
            try {
                val data = actions.fetchLibraryData()
                bridge.publish(
                    LibraryAccountSnapshot(
                        subscriptions = data.subscriptions.map {
                            LibraryRemoteSubscription(it, setOf(SubscriptionOrigin.YOUTUBE))
                        },
                        youtubePlaylists = data.youtubePlaylists.map {
                            LibraryPlaylistItem(
                                id = it.id,
                                title = it.title,
                                subtitle = it.subtitle,
                                imageUrl = it.thumbnailUrl,
                                mosaic = emptyList(),
                                isAlbum = false,
                                sourceName = it.sourceName,
                            )
                        },
                        vzTubePlaylists = emptyList(),
                    ),
                )
                val time = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())
                update {
                    it.copy(
                        isSyncing = false,
                        lastSyncLabel = "Sincronizado as $time",
                        successMessage = if (showMessage) "Biblioteca sincronizada." else it.successMessage,
                    )
                }
            } catch (e: NotLoggedInException) {
                update { it.copy(isSyncing = false, errorMessage = e.message) }
            } catch (e: Exception) {
                update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = "Nao deu para sincronizar: ${e.message ?: "erro desconhecido"}",
                    )
                }
            }
        }
    }
}
