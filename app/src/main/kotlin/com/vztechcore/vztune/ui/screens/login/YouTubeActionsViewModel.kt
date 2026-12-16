// Copyright (C) 2026 VzTechCore - Vtzin x
// Small ViewModel any screen can inject to run an authenticated
// action (like / subscribe / comment / playlist) without copying
// coroutine + error handling into every screen.
package com.vztechcore.vztune.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vztechcore.vztune.data.auth.NotLoggedInException
import com.vztechcore.vztune.data.auth.VideoRating
import com.vztechcore.vztune.data.auth.YouTubeActionsRepository
import com.vztechcore.vztune.data.auth.YouTubeAuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class YouTubeActionUiState(
    val busyAction: String? = null,
    val message: String? = null,
    val needsLogin: Boolean = false,
)

@HiltViewModel
class YouTubeActionsViewModel @Inject constructor(
    private val actions: YouTubeActionsRepository,
    private val auth: YouTubeAuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(YouTubeActionUiState())
    val state: StateFlow<YouTubeActionUiState> = _state.asStateFlow()
    val isLoggedIn: Boolean get() = auth.currentActive() != null
    fun dismissMessage() { _state.value = _state.value.copy(message = null, needsLogin = false) }
    fun toggleLike(videoId: String, currentlyLiked: Boolean) = run("like") {
        actions.toggleLike(videoId, currentlyLiked)
        if (currentlyLiked) "Curtida removida." else "Curtido no YouTube."
    }
    fun toggleSubscribe(channelId: String, currentlySubscribed: Boolean) = run("subscribe") {
        actions.toggleSubscribe(channelId, currentlySubscribed)
        if (currentlySubscribed) "Inscricao removida." else "Inscrito no YouTube."
    }
    fun likeComment(commentId: String, like: Boolean) = run("comment_like") {
        actions.likeComment(commentId, like)
        if (like) "Comentario curtido." else "Curtida do comentario removida."
    }
    fun postComment(videoId: String, text: String) = run("comment") {
        actions.postComment(videoId, text)
        "Comentario publicado no YouTube."
    }
    fun createPlaylist(title: String) = run("playlist") {
        val id = actions.createPlaylist(title)
        "Playlist criada: $id"
    }
    fun setRating(videoId: String, rating: VideoRating) = run("like") {
        actions.setVideoRating(videoId, rating)
        when (rating) {
            VideoRating.LIKE -> "Curtido no YouTube."
            VideoRating.DISLIKE -> "Nao gostei marcado."
            VideoRating.NONE -> "Avaliacao removida."
        }
    }
    private fun run(action: String, block: suspend () -> String) {
        if (_state.value.busyAction != null) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busyAction = action, message = null, needsLogin = false)
            try {
                val msg = block()
                _state.value = _state.value.copy(busyAction = null, message = msg)
            } catch (e: NotLoggedInException) {
                _state.value = _state.value.copy(busyAction = null, message = e.message, needsLogin = true)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busyAction = null, message = e.message ?: "Nao deu. Tente de novo.")
            }
        }
    }
}
