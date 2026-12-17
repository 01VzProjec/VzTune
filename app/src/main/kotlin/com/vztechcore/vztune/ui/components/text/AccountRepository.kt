// Copyright (C) 2026 VzTechCore
// AccountRepository - unica fonte de verdade da conta YouTube / YT Music.
// Antes: cada tela lia VzAuth.liked / VzAuth.subscriptions direto, que so tinha
// o que o usuario fez NA SESSAO atual. Fechou o app, perdeu tudo. Nunca buscava
// do YouTube o que ja estava curtido / inscrito la.
// Agora: repositorio com cache de 5 minutos em disco + check de 1 item.
// As telas continuam lendo VzAuth.isLiked / isSubscribed, porque o repositorio
// escreve o resultado DE VOLTA nos mapas do VzAuth. Zero mudanca de UI.
package com.vztechcore.vztune.ui.components.text

import kotlinx.coroutines.flow.StateFlow

enum class ConnectionState {
    ONLINE,
    OFFLINE,
    EXPIRED
}

data class AccountPermissions(
    val canLike: Boolean = false,
    val canComment: Boolean = false,
    val canSubscribe: Boolean = false
)

data class AccountState(
    val isLoggedIn: Boolean = false,
    val channelName: String? = null,
    val channelId: String? = null,
    val likedVideoIds: Set<String> = emptySet(),
    val subscribedChannelIds: Set<String> = emptySet(),
    val myCommentedVideoIds: Set<String> = emptySet(),
    val lastSyncMillis: Long = 0L,
    val connection: ConnectionState = ConnectionState.OFFLINE,
    val isSyncing: Boolean = false,
    val lastError: String? = null
) {
    val permissions: AccountPermissions
        get() = AccountPermissions(
            canLike = isLoggedIn,
            canComment = isLoggedIn,
            canSubscribe = isLoggedIn
        )

    fun isLiked(videoId: String?): Boolean {
        if (videoId.isNullOrBlank()) return false
        return videoId in likedVideoIds
    }

    fun isSubscribed(channelId: String?): Boolean {
        if (channelId.isNullOrBlank()) return false
        return channelId in subscribedChannelIds
    }
}

sealed interface AccountResult {
    data object Success : AccountResult
    data object AlreadyFresh : AccountResult
    data object NeedsLogin : AccountResult
    data object NoConnection : AccountResult
    data class Failure(val message: String) : AccountResult
}

interface AccountRepository {
    val account: StateFlow<AccountState>

    fun isLiked(videoId: String?): Boolean
    fun isSubscribed(channelId: String?): Boolean

    /**
     * Sync completo. Respeita cache de 5 minutos, salvo force = true.
     * Nunca apaga o cache se a rede falhar ou o parse voltar vazio.
     */
    suspend fun sync(force: Boolean = false): AccountResult

    /**
     * Check de 1 canal. Fura os 5 minutos. Retorna null se nao deu pra saber
     * (sem login, sem internet, ou o YouTube nao devolveu o botao).
     * Nesse caso a UI mantem o valor do cache, nao vira false.
     */
    suspend fun checkChannel(channelId: String): Boolean?

    /**
     * Check de 1 video. Fura os 5 minutos. Tambem resolve o canal do video
     * e checa a inscricao desse canal. Retorna null se nao deu pra saber.
     */
    suspend fun checkVideo(videoId: String): Boolean?

    /**
     * Curtir / descurtir de verdade via VzAuth (InnerTube + SAPISIDHASH).
     * Otimista no VzAuth, o repositorio persiste depois.
     */
    suspend fun toggleLike(videoId: String, context: android.content.Context): AccountResult

    /**
     * Inscrever / desinscrever de verdade via VzAuth.
     * Aceita channelId (UC...) ou videoId (resolve o canal por dentro).
     */
    suspend fun toggleSubscribe(
        channelIdOrVideoId: String,
        isVideoId: Boolean,
        context: android.content.Context
    ): AccountResult
}
