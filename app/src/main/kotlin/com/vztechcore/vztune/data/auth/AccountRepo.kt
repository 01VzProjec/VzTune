// Copyright (C) 2026 VzTechCore
// AccountRepo v2 - SUBSTITUI o antigo. Singleton que as telas usam.
// Sem Hilt, pra nao quebrar DI. Init em VzTuneApplication apos VzAuth.init.
// Novos metodos:
// - onEnterApp() -> chama em onResume da Main / onStart: se passou intervalo, sync.
// - onEnterPage() -> mesma regra, pra canal / video / playlist.
// - refreshManual() -> botao "Atualizar lista", ignora intervalo.
// - createPlaylist / editPlaylist / etc -> delegam pro repositorio.
package com.vztechcore.vztune.data.auth

import com.vztechcore.vztune.ui.components.auth.SyncSettings
import com.vztechcore.vztune.ui.components.auth.VzAuth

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
    @Volatile private var impl: CookieAccountRepository? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var initialized = false

    fun init(context: Context) {
        if (initialized) return; initialized = true
        val app = context.applicationContext
        val repo = CookieAccountRepository(app, _account); impl = repo
        try { repo.restoreFromCache() } catch (_: Exception) { }
        // Primeira entrada: syncIfNeeded respeita lastSync, nao busca a toa.
        scope.launch { runCatching { repo.syncIfNeeded() } }
    }
    fun isLiked(v: String?) = impl?.isLiked(v) ?: _account.value.isLiked(v)
    fun isSubscribed(c: String?) = impl?.isSubscribed(c) ?: _account.value.isSubscribed(c)
    // Chama quando entrar no app (onResume) ou entrar numa pagina.
    // A regra de 3 min mora dentro do syncIfNeeded, aqui nao tem timer.
    fun onEnterApp() { scope.launch { runCatching { impl?.syncIfNeeded() } } }
    fun onEnterPage() { scope.launch { runCatching { impl?.syncIfNeeded() } } }
    suspend fun sync(force: Boolean = false) = impl?.sync(force) ?: AccountResult.NeedsLogin
    suspend fun syncIfNeeded() = impl?.syncIfNeeded() ?: AccountResult.NeedsLogin
    suspend fun refreshManual() = impl?.refreshManual() ?: AccountResult.NeedsLogin
    suspend fun checkChannel(id: String) = impl?.checkChannel(id)
    suspend fun checkVideo(id: String) = impl?.checkVideo(id)
    suspend fun checkPlaylist(id: String) = impl?.checkPlaylist(id)
    suspend fun createPlaylist(title: String, desc: String = "", privacy: String = "PRIVATE") = impl?.createPlaylist(title, desc, privacy) ?: AccountResult.NeedsLogin
    suspend fun editPlaylist(id: String, title: String? = null, desc: String? = null, privacy: String? = null) = impl?.editPlaylist(id, title, desc, privacy) ?: AccountResult.NeedsLogin
    suspend fun deletePlaylist(id: String) = impl?.deletePlaylist(id) ?: AccountResult.NeedsLogin
    suspend fun addToPlaylist(pid: String, vid: String) = impl?.addToPlaylist(pid, vid) ?: AccountResult.NeedsLogin
    suspend fun removeFromPlaylist(pid: String, vid: String) = impl?.removeFromPlaylist(pid, vid) ?: AccountResult.NeedsLogin
    suspend fun toggleLike(id: String, ctx: Context) = impl?.toggleLike(id, ctx) ?: AccountResult.NeedsLogin
    suspend fun toggleSubscribe(id: String, isVideo: Boolean, ctx: Context) = impl?.toggleSubscribe(id, isVideo, ctx) ?: AccountResult.NeedsLogin
    suspend fun addComment(id: String, text: String, ctx: Context, parentId: String? = null) = impl?.addComment(id, text, ctx, parentId) ?: AccountResult.NeedsLogin
    suspend fun likeComment(id: String, like: Boolean, ctx: Context) = impl?.likeComment(id, like, ctx) ?: AccountResult.NeedsLogin
    fun updateSettings(s: SyncSettings) { impl?.updateSettings(s) }
    fun onSessionChanged() {
        impl?.resetAccountState()
        if (VzAuth.isLoggedIn) scope.launch { runCatching { impl?.sync(force = true) } }
    }
}
