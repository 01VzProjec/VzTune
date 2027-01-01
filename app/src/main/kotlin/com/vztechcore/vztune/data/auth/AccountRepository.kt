// Copyright (C) 2026 VzTechCore
// AccountRepository v2 - SUBSTITUI o arquivo antigo com o mesmo nome.
// Mudancas desta versao:
// - Sem cache de 5 min fixo. Agora usa lastSyncMillis + intervalo configuravel (padrao 3 min).
// - Sem polling de 10 em 10 min. Sem timer. Sem busca em segundo plano.
// - Regra nova: em toda entrada (app ou pagina) checa agora - lastSync.
//   Se passou o intervalo, faz busca LEVE (assinatura) e so baixa o que mudou.
// - Conta completa: curtidos YT + Music, playlists criadas, comentarios, inscritos,
//   videos publicados + infos, tags.
// - Playlist criar / editar / apagar / adicionar / remover, tudo por cookie + InnerTube.
// - Sem chave do VzTube, sem servidor, sem OAuth. Publicar / editar VIDEO fica pra v2 com chave propria do usuario.
package com.vztechcore.vztune.data.auth

import com.vztechcore.vztune.ui.components.auth.SyncSettings

import kotlinx.coroutines.flow.StateFlow

enum class ConnectionState { ONLINE, OFFLINE, EXPIRED }

data class AccountPermissions(
    val canLike: Boolean = false,
    val canComment: Boolean = false,
    val canSubscribe: Boolean = false,
    val canCreatePlaylist: Boolean = false,
    val canEditPlaylist: Boolean = false
)

data class PlaylistInfo(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val privacy: String = "PRIVATE", // PUBLIC, UNLISTED, PRIVATE
    val videoCount: Int = 0,
    val videoIds: List<String> = emptyList(),
    val thumbnailUrl: String? = null,
    val isMine: Boolean = true
)

data class PublishedVideoInfo(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val privacy: String = "",
    val viewCount: Long = 0L,
    val publishedAt: String = "",
    val duration: String = "",
    val tags: List<String> = emptyList(),
    val thumbnailUrl: String? = null,
    val likeCount: Long = 0L
)

data class MyCommentInfo(
    val videoId: String = "",
    val videoTitle: String = "",
    val text: String = "",
    val commentedAt: String = ""
)

data class SubscribedChannel(
    val id: String = "",
    val name: String = "",
    val avatarUrl: String? = null
)

data class AccountState(
    val isLoggedIn: Boolean = false,
    val channelName: String? = null,
    val channelId: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val likedVideoIds: Set<String> = emptySet(), // YouTube
    val likedMusicIds: Set<String> = emptySet(), // YT Music
    val subscribedChannelIds: Set<String> = emptySet(),
    val subscribedChannels: List<SubscribedChannel> = emptyList(),
    val myCommentedVideoIds: Set<String> = emptySet(),
    val myComments: List<MyCommentInfo> = emptyList(),
    val myPlaylists: List<PlaylistInfo> = emptyList(),
    val myPublishedVideos: List<PublishedVideoInfo> = emptyList(),
    val allTags: Set<String> = emptySet(),
    val lastSyncMillis: Long = 0L,
    val syncSettings: SyncSettings = SyncSettings(),
    val connection: ConnectionState = ConnectionState.OFFLINE,
    val isSyncing: Boolean = false,
    val lastError: String? = null
) {
    val permissions: AccountPermissions
        get() = AccountPermissions(
            canLike = isLoggedIn, canComment = isLoggedIn, canSubscribe = isLoggedIn,
            canCreatePlaylist = isLoggedIn, canEditPlaylist = isLoggedIn
        )
    fun isLiked(videoId: String?): Boolean = !videoId.isNullOrBlank() && videoId in likedVideoIds
    fun isLikedMusic(videoId: String?): Boolean = !videoId.isNullOrBlank() && videoId in likedMusicIds
    fun isSubscribed(channelId: String?): Boolean = !channelId.isNullOrBlank() && channelId in subscribedChannelIds
    fun lastSyncText(): String {
        if (lastSyncMillis <= 0L) return "Nunca atualizado"
        val diffMin = ((System.currentTimeMillis() - lastSyncMillis) / 60000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "Atualizado agora"
            diffMin == 1L -> "Atualizado ha 1 min"
            else -> "Atualizado ha $diffMin min"
        }
    }
    // Deve sincronizar? Regra central do app inteiro.
    // true se: logado + automatico ligado + passou o intervalo desde o ultimo sync.
    fun shouldSync(now: Long = System.currentTimeMillis()): Boolean {
        if (!isLoggedIn) return false
        if (!syncSettings.autoSyncEnabled) return false
        if (lastSyncMillis <= 0L) return true
        return (now - lastSyncMillis) >= syncSettings.intervalMillis
    }
}

sealed interface AccountResult {
    data object Success : AccountResult
    data object AlreadyFresh : AccountResult
    data object NeedsLogin : AccountResult
    data object NoConnection : AccountResult
    data object AutoSyncDisabled : AccountResult
    data class Failure(val message: String) : AccountResult
}

interface AccountRepository {
    val account: StateFlow<AccountState>
    fun isLiked(videoId: String?): Boolean
    fun isSubscribed(channelId: String?): Boolean
    // Sync leve + diff: so baixa o que mudou. Respeita lastSync, salvo force=true.
    suspend fun sync(force: Boolean = false): AccountResult
    // Atalho usado em toda entrada de tela: se passou o intervalo, sync(). Senao AlreadyFresh.
    suspend fun syncIfNeeded(): AccountResult
    // Botao "Atualizar lista" - ignora intervalo e automatico desligado.
    suspend fun refreshManual(): AccountResult
    suspend fun checkChannel(channelId: String): Boolean?
    suspend fun checkVideo(videoId: String): Boolean?
    suspend fun checkPlaylist(playlistId: String): PlaylistInfo?
    // Playlists - cookie + InnerTube
    suspend fun createPlaylist(title: String, description: String = "", privacy: String = "PRIVATE"): AccountResult
    suspend fun editPlaylist(playlistId: String, title: String? = null, description: String? = null, privacy: String? = null): AccountResult
    suspend fun deletePlaylist(playlistId: String): AccountResult
    suspend fun addToPlaylist(playlistId: String, videoId: String): AccountResult
    suspend fun removeFromPlaylist(playlistId: String, videoId: String): AccountResult
    suspend fun toggleLike(videoId: String, context: android.content.Context): AccountResult
    suspend fun toggleSubscribe(channelIdOrVideoId: String, isVideoId: Boolean, context: android.content.Context): AccountResult
    suspend fun addComment(videoId: String, text: String, context: android.content.Context, parentId: String? = null): AccountResult
    suspend fun likeComment(commentId: String, like: Boolean, context: android.content.Context): AccountResult
}
