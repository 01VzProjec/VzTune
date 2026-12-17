// Copyright (C) 2026 VzTechCore
// AccountRepo - singleton que as telas / ViewModels usam.
// Nao e Hilt: e um object, pra nao precisar de modulo novo e nao quebrar DI.
// Inicializado em VzTuneApplication.onCreate, depois de VzAuth.init(this).
// Se alguma tela chamar antes do init, devolve estado vazio, nao crasha.
package com.vztechcore.vztune.ui.components.text

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object AccountRepo {
    private val _account = MutableStateFlow(AccountState())
    val account: StateFlow<AccountState> = _account.asStateFlow()

    @Volatile
    private var impl: CookieAccountRepository? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        val repo = CookieAccountRepository(app, _account)
        impl = repo
        // 1) Restaura cache do disco na hora, UI ja abre certa.
        try { repo.restoreFromCache() } catch (_: Exception) { }
        // 2) Sync em background, respeitando TTL de 5 min.
        scope.launch {
            runCatching { repo.sync(force = false) }
        }
    }

    fun isLiked(videoId: String?): Boolean {
        return impl?.isLiked(videoId) ?: _account.value.isLiked(videoId)
    }

    fun isSubscribed(channelId: String?): Boolean {
        return impl?.isSubscribed(channelId) ?: _account.value.isSubscribed(channelId)
    }

    suspend fun sync(force: Boolean = false): AccountResult {
        val r = impl ?: return AccountResult.NeedsLogin
        return r.sync(force)
    }

    suspend fun checkChannel(channelId: String): Boolean? {
        val r = impl ?: return null
        return r.checkChannel(channelId)
    }

    suspend fun checkVideo(videoId: String): Boolean? {
        val r = impl ?: return null
        return r.checkVideo(videoId)
    }

    suspend fun toggleLike(videoId: String, context: Context): AccountResult {
        val r = impl ?: return AccountResult.NeedsLogin
        return r.toggleLike(videoId, context)
    }

    suspend fun toggleSubscribe(
        channelIdOrVideoId: String,
        isVideoId: Boolean,
        context: Context
    ): AccountResult {
        val r = impl ?: return AccountResult.NeedsLogin
        return r.toggleSubscribe(channelIdOrVideoId, isVideoId, context)
    }

    /**
     * Chamado quando o usuario troca de conta / desloga / loga de novo.
     * Limpa o StateFlow e forca sync na proxima chamada.
     */
    fun onSessionChanged() {
        scope.launch {
            runCatching {
                impl?.sync(force = true)
            }
        }
    }
}
