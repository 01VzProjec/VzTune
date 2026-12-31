/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.notifications
import kotlinx.coroutines.flow.update
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Check
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.ExclamationCircle

// InfoBar — barra de informações do app.
// - Canto superior direito, animação de gaveta: entra 0.5s, fica 3.0s, sai 0.5s.
// - Faixa colorida na esquerda: verde = deu certo, laranja = mais ou menos, vermelho = erro.
// - No erro, tocar no ícone (!) abre um submenu de baixo pra cima com os motivos
//   possíveis (erro 400, conta de criador, sessão expirada, sem conexão...).
// Uso de qualquer lugar do app (ViewModel, composable, repositório):
//     InfoCenter.showSuccess(InfoCenter.GLOBAL, "Playlist criada.")
//     InfoCenter.showError(InfoCenter.GLOBAL, "Não foi possível comentar.", InfoAction.COMMENT, "400")
// O host global já está montado no AppNavHost; o host dos comentários fica
// dentro do painel de comentários (o sheet cobre a tela, então ele tem canal próprio).

enum class InfoType { SUCCESS, WARNING, ERROR }

enum class InfoAction { COMMENT, LIKE_COMMENT, LIKE, SUBSCRIBE, PLAYLIST, YTMUSIC, PLAYBACK, GENERIC }

data class InfoMessage(
    val id: Long,
    val type: InfoType,
    val text: String,
    val action: InfoAction = InfoAction.GENERIC,
    val errorCode: String? = null,
    val persistent: Boolean = false,
    val detailsLog: String? = null,
)

object InfoCenter {
    const val GLOBAL = "global"
    const val COMMENTS = "comments"

    private val counter = AtomicLong(0)
    private val _global = MutableStateFlow<InfoMessage?>(null)
    val global: StateFlow<InfoMessage?> = _global.asStateFlow()
    private val _comments = MutableStateFlow<InfoMessage?>(null)
    val comments: StateFlow<InfoMessage?> = _comments.asStateFlow()

    fun show(
        channel: String,
        type: InfoType,
        text: String,
        action: InfoAction = InfoAction.GENERIC,
        errorCode: String? = null,
        detailsLog: String? = null,
    ) {
        val msg = InfoMessage(counter.incrementAndGet(), type, text, action, errorCode, detailsLog = detailsLog)
        if (channel == COMMENTS) _comments.value = msg else _global.value = msg
    }

    fun showSuccess(channel: String, text: String, action: InfoAction = InfoAction.GENERIC) =
        show(channel, InfoType.SUCCESS, text, action)

    fun showWarning(channel: String, text: String, action: InfoAction = InfoAction.GENERIC) =
        show(channel, InfoType.WARNING, text, action)

    fun showError(
        channel: String,
        text: String,
        action: InfoAction = InfoAction.GENERIC,
        errorCode: String? = null,
        detailsLog: String? = null,
    ) = show(channel, InfoType.ERROR, text, action, errorCode, detailsLog)

    fun showSearchWarning(text: String): Long {
        val id = counter.incrementAndGet()
        _global.value = InfoMessage(id, InfoType.WARNING, text, persistent = true)
        return id
    }

    fun updateSearchWarning(id: Long, text: String, timedOut: Boolean = false) {
        _global.update { message ->
            if (message == null || message.id != id) message
            else message.copy(
                text = text,
                type = if (timedOut) InfoType.ERROR else InfoType.WARNING,
                persistent = !timedOut,
            )
        }
    }

    fun clearIfCurrent(channel: String, id: Long) {
        val target = if (channel == COMMENTS) _comments else _global
        target.update { if (it?.id == id) null else it }
    }

    fun clear(channel: String) {
        if (channel == COMMENTS) _comments.value = null else _global.value = null
    }
}

/** Extrai "400" de mensagens como "O YouTube não confirmou a ação (HTTP 400)." */
private val HTTP_CODE = Regex("HTTP\\s*(\\d{3})", RegexOption.IGNORE_CASE)
fun extractHttpCode(message: String?): String? =
    message?.let { HTTP_CODE.find(it)?.groupValues?.getOrNull(1) }

/** Mapeia o tipo de ação do Auth para a ação da barra (motivos do submenu). */
fun actionForType(type: String): InfoAction = when (type) {
    "comment", "reply" -> InfoAction.COMMENT
    "commentLike" -> InfoAction.LIKE_COMMENT
    "like", "unlike" -> InfoAction.LIKE
    "subVideo", "unsubVideo", "subChannel", "unsubChannel" -> InfoAction.SUBSCRIBE
    else -> InfoAction.GENERIC
}

@Composable
fun InfoBarHost(channel: String) {
    val flow = if (channel == InfoCenter.COMMENTS) InfoCenter.comments else InfoCenter.global
    val message by flow.collectAsState()
    var current by remember { mutableStateOf<InfoMessage?>(null) }
    var visible by remember { mutableStateOf(false) }
    var reasonsFor by remember { mutableStateOf<InfoMessage?>(null) }
    LaunchedEffect(message) {
        val next = message
        if (next == null) {
            visible = false
            delay(500L)
            current = null
        } else {
            current = next
            visible = true
            if (!next.persistent) {
                delay(3000L)
                visible = false
                delay(500L)
                InfoCenter.clearIfCurrent(channel, next.id)
                current = null
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp, start = 16.dp, end = 12.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        AnimatedVisibility(
            visible = visible && current != null,
            enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(500, easing = FastOutSlowInEasing)) + fadeIn(tween(500)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(500, easing = FastOutSlowInEasing)) + fadeOut(tween(500)),
        ) {
            current?.let { msg ->
                InfoBar(msg, onIconClick = { reasonsFor = msg }, onDismiss = { visible = false; InfoCenter.clearIfCurrent(channel, msg.id) })
            }
        }
    }
    reasonsFor?.let { ErrorReasonsSheet(it) { reasonsFor = null } }
}
