/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.feedback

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
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Check
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.ExclamationCircle

// VzInfoBar — barra de informações do app.
// - Canto superior direito, animação de gaveta: entra 0.5s, fica 3.0s, sai 0.5s.
// - Faixa colorida na esquerda: verde = deu certo, laranja = mais ou menos, vermelho = erro.
// - No erro, tocar no ícone (!) abre um submenu de baixo pra cima com os motivos
//   possíveis (erro 400, conta de criador, sessão expirada, sem conexão...).
// Uso de qualquer lugar do app (ViewModel, composable, repositório):
//     VzInfoCenter.showSuccess(VzInfoCenter.GLOBAL, "Playlist criada.")
//     VzInfoCenter.showError(VzInfoCenter.GLOBAL, "Não foi possível comentar.", VzInfoAction.COMMENT, "400")
// O host global já está montado no AppNavHost; o host dos comentários fica
// dentro do painel de comentários (o sheet cobre a tela, então ele tem canal próprio).

enum class VzInfoType { SUCCESS, WARNING, ERROR }

enum class VzInfoAction { COMMENT, LIKE_COMMENT, LIKE, SUBSCRIBE, PLAYLIST, GENERIC }

data class VzInfoMessage(
    val id: Long,
    val type: VzInfoType,
    val text: String,
    val action: VzInfoAction = VzInfoAction.GENERIC,
    val errorCode: String? = null,
)

object VzInfoCenter {
    const val GLOBAL = "global"
    const val COMMENTS = "comments"

    private val counter = AtomicLong(0)
    private val _global = MutableStateFlow<VzInfoMessage?>(null)
    val global: StateFlow<VzInfoMessage?> = _global.asStateFlow()
    private val _comments = MutableStateFlow<VzInfoMessage?>(null)
    val comments: StateFlow<VzInfoMessage?> = _comments.asStateFlow()

    fun show(channel: String, type: VzInfoType, text: String, action: VzInfoAction = VzInfoAction.GENERIC, errorCode: String? = null) {
        val msg = VzInfoMessage(counter.incrementAndGet(), type, text, action, errorCode)
        if (channel == COMMENTS) _comments.value = msg else _global.value = msg
    }

    fun showSuccess(channel: String, text: String, action: VzInfoAction = VzInfoAction.GENERIC) =
        show(channel, VzInfoType.SUCCESS, text, action)

    fun showWarning(channel: String, text: String, action: VzInfoAction = VzInfoAction.GENERIC) =
        show(channel, VzInfoType.WARNING, text, action)

    fun showError(channel: String, text: String, action: VzInfoAction = VzInfoAction.GENERIC, errorCode: String? = null) =
        show(channel, VzInfoType.ERROR, text, action, errorCode)

    fun clear(channel: String) {
        if (channel == COMMENTS) _comments.value = null else _global.value = null
    }
}

/** Extrai "400" de mensagens como "O YouTube não confirmou a ação (HTTP 400)." */
private val HTTP_CODE = Regex("HTTP\\s*(\\d{3})", RegexOption.IGNORE_CASE)
fun vzExtractHttpCode(message: String?): String? =
    message?.let { HTTP_CODE.find(it)?.groupValues?.getOrNull(1) }

/** Mapeia o tipo de ação do VzAuth para a ação da barra (motivos do submenu). */
fun vzActionForType(type: String): VzInfoAction = when (type) {
    "comment", "reply" -> VzInfoAction.COMMENT
    "commentLike" -> VzInfoAction.LIKE_COMMENT
    "like", "unlike" -> VzInfoAction.LIKE
    "subVideo", "unsubVideo", "subChannel", "unsubChannel" -> VzInfoAction.SUBSCRIBE
    else -> VzInfoAction.GENERIC
}

@Composable
fun VzInfoBarHost(channel: String) {
    val flow = if (channel == VzInfoCenter.COMMENTS) VzInfoCenter.comments else VzInfoCenter.global
    val message by flow.collectAsState()
    var current by remember { mutableStateOf<VzInfoMessage?>(null) }
    var visible by remember { mutableStateOf(false) }
    var reasonsFor by remember { mutableStateOf<VzInfoMessage?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            current = message
            visible = true
            delay(3000) // estável / exibição
            visible = false
            delay(500) // espera a saída terminar
            VzInfoCenter.clear(channel)
            current = null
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
                VzInfoBar(msg, onIconClick = { reasonsFor = msg }, onDismiss = { visible = false; VzInfoCenter.clear(channel) })
            }
        }
    }
    reasonsFor?.let { VzErrorReasonsSheet(it) { reasonsFor = null } }
}

@Composable
private fun VzInfoBar(message: VzInfoMessage, onIconClick: () -> Unit, onDismiss: () -> Unit) {
    val strip = when (message.type) {
        VzInfoType.SUCCESS -> Color(0xFF2FD06A)
        VzInfoType.WARNING -> Color(0xFFFF9F0A)
        VzInfoType.ERROR -> Color(0xFFFF453A)
    }
    // Sucesso não tem o que explicar: o ícone é só decorativo. Erro/aviso abre o submenu.
    val canExplain = message.type != VzInfoType.SUCCESS
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1B2436),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth(0.9f),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            // Faixa da esquerda: a cor é a situação.
            Box(Modifier.width(6.dp).fillMaxHeight().background(strip))
            if (canExplain) {
                IconButton(onClick = onIconClick, modifier = Modifier.size(40.dp).align(Alignment.CenterVertically)) {
                    Icon(VzIcons.ExclamationCircle, "Ver por que isso aconteceu", tint = strip, modifier = Modifier.size(22.dp))
                }
            } else {
                Icon(VzIcons.Check, null, tint = strip, modifier = Modifier.size(22.dp).align(Alignment.CenterVertically).padding(start = 10.dp))
            }
            Text(
                message.text,
                Modifier.weight(1f).align(Alignment.CenterVertically).padding(vertical = 12.dp, horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium, color = Color.White,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).align(Alignment.CenterVertically)) {
                Icon(VzIcons.Close, "Fechar", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

data class VzErrorReason(val title: String, val body: String)

/** Motivos possíveis — são possibilidades, não certeza. Ordem: código HTTP primeiro. */
fun vzErrorReasons(action: VzInfoAction, code: String?): List<VzErrorReason> {
    val list = mutableListOf<VzErrorReason>()
    when (code) {
        "400" -> list += VzErrorReason(
            "O YouTube recusou a requisição (erro 400)",
            "Erro 400 quer dizer que a requisição chegou lá, mas o YouTube não aceitou. Não é a sua internet: é o YouTube dizendo 'não dá pra fazer isso desse jeito'. Acontece quando o comentário é bloqueado, o texto parece spam ou a ação não é permitida nesse vídeo.",
        )
        "401", "403" -> list += VzErrorReason(
            "Sua sessão expirou (erro $code)",
            "O YouTube não reconheceu mais a sua conta. Conecta de novo que volta a funcionar.",
        )
        "429" -> list += VzErrorReason(
            "Muitos pedidos de uma vez (erro 429)",
            "O YouTube pediu calma. Espera um pouquinho e tenta de novo.",
        )
        "500", "502", "503" -> list += VzErrorReason(
            "O YouTube está instável (erro $code)",
            "O problema está do lado do YouTube. Espera alguns minutos e tenta de novo.",
        )
    }
    when (action) {
        VzInfoAction.COMMENT -> {
            list += VzErrorReason(
                "Comentários desativados no vídeo",
                "O criador pode ter desligado os comentários desse vídeo. Aí ninguém consegue comentar, nem pelo app nem pelo YouTube.",
            )
            list += VzErrorReason(
                "Texto marcado como spam",
                "Link, número de telefone ou certas palavras fazem o YouTube recusar o comentário na hora.",
            )
            list += VzErrorReason(
                "Conta de criador / canal de marca",
                "Algumas contas de criador e canais de marca têm limitação pra comentar com essa sessão. Pra confirmar, tenta comentar pelo app do YouTube.",
            )
        }
        VzInfoAction.LIKE_COMMENT -> {
            list += VzErrorReason(
                "Comentário removido",
                "Se o comentário foi apagado, não dá mais pra curtir.",
            )
            list += VzErrorReason(
                "Conta de criador / canal de marca",
                "Algumas contas de criador e canais de marca têm limitação pra curtir comentário com essa sessão. Pra confirmar, tenta curtir pelo app do YouTube.",
            )
        }
        VzInfoAction.LIKE -> {
            list += VzErrorReason(
                "Vídeo indisponível",
                "Se o vídeo saiu do ar ou ficou privado, não dá pra curtir.",
            )
            list += VzErrorReason(
                "Sessão expirada",
                "Se a conta desconectou, conecta de novo e tenta.",
            )
        }
        VzInfoAction.SUBSCRIBE -> {
            list += VzErrorReason(
                "Canal indisponível",
                "Se o canal foi excluído ou ficou privado, não dá pra inscrever.",
            )
            list += VzErrorReason(
                "Sessão expirada",
                "Se a conta desconectou, conecta de novo e tenta.",
            )
        }
        VzInfoAction.PLAYLIST -> {
            list += VzErrorReason(
                "Playlist removida",
                "Se a playlist foi apagada, não dá pra mexer nela.",
            )
        }
        VzInfoAction.GENERIC -> {
            list += VzErrorReason(
                "Sem conexão",
                "Se o celular estiver sem internet, o app nem consegue enviar.",
            )
            list += VzErrorReason(
                "Sessão expirada",
                "Se a conta desconectou, conecta de novo e tenta.",
            )
        }
    }
    return list
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VzErrorReasonsSheet(message: VzInfoMessage, onDismiss: () -> Unit) {
    val reasons = remember(message) { vzErrorReasons(message.action, message.errorCode) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121829),
        contentColor = Color.White,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 32.dp)
        ) {
            Text("Por que isso aconteceu?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(message.text, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
            if (message.errorCode != null) {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFFF453A).copy(alpha = 0.16f)) {
                    Text(
                        "Erro HTTP ${message.errorCode}",
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            reasons.forEach { reason ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Icon(VzIcons.ExclamationCircle, null, tint = Color(0xFFFF453A), modifier = Modifier.size(20.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(reason.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(reason.body, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("O que tentar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Espera um pouco e tenta de novo.",
                "Tenta sem link ou número no texto.",
                "Reconecta a conta, se ela tiver desconectado.",
                "Testa a mesma ação no app do YouTube, pra ver se é do app ou da conta.",
            ).forEach { tip ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("•  ", color = Color.White.copy(alpha = 0.7f))
                    Text(tip, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}
