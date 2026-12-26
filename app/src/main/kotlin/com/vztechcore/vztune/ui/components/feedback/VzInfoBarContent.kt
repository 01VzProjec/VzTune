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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.vztechcore.vztune.ui.components.text.copyToClipboard
import com.vztechcore.vztune.ui.icons.actions.ContentCopy
import com.vztechcore.vztune.ui.icons.actions.ExclamationCircle

@Composable
internal fun VzInfoBar(message: VzInfoMessage, onIconClick: () -> Unit, onDismiss: () -> Unit) {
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
        "401", "403" -> {
            if (action == VzInfoAction.YTMUSIC) {
                list += VzErrorReason(
                    "Acesso recusado temporariamente (erro $code)",
                    "Esse carregamento do YT Music é anônimo (não usa sua conta), então reconectar o login não resolve. O servidor provavelmente recusou por rajada de requisições ou IP compartilhado nos dados móveis.",
                )
            } else {
                list += VzErrorReason(
                    "Sua sessão expirou (erro $code)",
                    "O YouTube não reconheceu mais a sua conta. Conecta de novo que volta a funcionar.",
                )
            }
        }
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
        VzInfoAction.YTMUSIC -> {
            list += VzErrorReason(
                "Limite temporário do YouTube Music",
                "Nos dados móveis (IP compartilhado pela operadora) ou após muitas buscas seguidas, o YouTube Music pode bloquear temporariamente o acesso (HTTP 429 ou 403) e voltar sozinho depois de alguns minutos.",
            )
            list += VzErrorReason(
                "Oscilação de rede ou tempo esgotado",
                "Se a conexão demorar demais para responder ou perder pacotes, o carregamento falha antes de trazer os dados.",
            )
            list += VzErrorReason(
                "Use o log abaixo para confirmar",
                "Copie o log de diagnóstico logo abaixo para saber exatamente se foi HTTP 429, 403, 5xx ou tempo esgotado.",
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
internal fun VzErrorReasonsSheet(message: VzInfoMessage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
    val reasons = remember(message) { vzErrorReasons(message.action, message.errorCode) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121829),
        contentColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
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
            if (!message.detailsLog.isNullOrBlank()) {
                Spacer(Modifier.height(18.dp))
                Text("Log de diagnóstico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F1D),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                ) {
                    Text(
                        text = message.detailsLog,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = Color(0xFFD6E2FF),
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { copyToClipboard(context, message.detailsLog, "Log copiado.") },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(VzIcons.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copiar log")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("O que tentar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val tips = if (message.action == VzInfoAction.YTMUSIC) {
                listOf(
                    "Aguarda alguns segundos antes de fazer outra busca.",
                    "Evita trocar rápido demais entre abas para não gerar rajadas.",
                    "Se estiver nos dados móveis, testa no Wi-Fi (ou ativa/desativa modo avião para renovar o IP).",
                    "Copia o log acima para ver o motivo exato devolvido pelo servidor.",
                )
            } else {
                listOf(
                    "Espera um pouco e tenta de novo.",
                    "Tenta sem link ou número no texto.",
                    "Reconecta a conta, se ela tiver desconectado.",
                    "Testa a mesma ação no app do YouTube, pra ver se é do app ou da conta.",
                )
            }
            tips.forEach { tip ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("•  ", color = Color.White.copy(alpha = 0.7f))
                    Text(tip, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}
