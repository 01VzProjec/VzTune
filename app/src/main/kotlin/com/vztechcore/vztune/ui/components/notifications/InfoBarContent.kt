/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.notifications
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
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Check
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.components.text.copyToClipboard
import com.vztechcore.vztune.ui.icons.actions.ContentCopy
import com.vztechcore.vztune.ui.icons.actions.ExclamationCircle

@Composable
internal fun InfoBar(message: InfoMessage, onIconClick: () -> Unit, onDismiss: () -> Unit) {
    val strip = when (message.type) {
        InfoType.SUCCESS -> Color(0xFF2FD06A)
        InfoType.WARNING -> Color(0xFFFF9F0A)
        InfoType.ERROR -> Color(0xFFFF453A)
    }
    // Sucesso não tem o que explicar: o ícone é só decorativo. Erro/aviso abre o submenu.
    val canExplain = message.type != InfoType.SUCCESS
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
                    Icon(AppIcons.ExclamationCircle, "Ver por que isso aconteceu", tint = strip, modifier = Modifier.size(22.dp))
                }
            } else {
                Icon(AppIcons.Check, null, tint = strip, modifier = Modifier.size(22.dp).align(Alignment.CenterVertically).padding(start = 10.dp))
            }
            Text(
                message.text,
                Modifier.weight(1f).align(Alignment.CenterVertically).padding(vertical = 12.dp, horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium, color = Color.White,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).align(Alignment.CenterVertically)) {
                Icon(AppIcons.Close, "Fechar", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

enum class NetworkStatus { ONLINE, WEAK, OFFLINE }

/** Verifica estado da rede usando ACCESS_NETWORK_STATE (já declarado no Manifest). */
fun checkNetworkStatus(context: Context): NetworkStatus = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return NetworkStatus.ONLINE
    val net = cm.activeNetwork ?: return NetworkStatus.OFFLINE
    val caps = cm.getNetworkCapabilities(net) ?: return NetworkStatus.OFFLINE
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
        return NetworkStatus.OFFLINE
    }
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
        return NetworkStatus.WEAK
    }
    val downKbps = caps.linkDownstreamBandwidthKbps
    if (downKbps in 1..400) NetworkStatus.WEAK else NetworkStatus.ONLINE
}.getOrDefault(NetworkStatus.ONLINE)

data class ErrorReason(val title: String, val body: String)

/** Motivos possíveis — são possibilidades, não certeza. Ordem: código HTTP primeiro. */
fun errorReasons(
    action: InfoAction,
    code: String?,
    networkStatus: NetworkStatus = NetworkStatus.ONLINE,
): List<ErrorReason> {
    val list = mutableListOf<ErrorReason>()
    when (code) {
        "400" -> list += ErrorReason(
            "O YouTube recusou a requisição (erro 400)",
            "Erro 400 quer dizer que a requisição chegou lá, mas o YouTube não aceitou. Não é a sua internet: é o YouTube dizendo 'não dá pra fazer isso desse jeito'. Acontece quando o comentário é bloqueado, o texto parece spam ou a ação não é permitida nesse vídeo.",
        )
        "401", "403" -> {
            if (action == InfoAction.YTMUSIC) {
                list += ErrorReason(
                    "Acesso recusado temporariamente (erro $code)",
                    "Esse carregamento do YT Music é anônimo (não usa sua conta), então reconectar o login não resolve. O servidor provavelmente recusou por rajada de requisições ou IP compartilhado nos dados móveis.",
                )
            } else {
                list += ErrorReason(
                    "Sua sessão expirou (erro $code)",
                    "O YouTube não reconheceu mais a sua conta. Conecta de novo que volta a funcionar.",
                )
            }
        }
        "429" -> list += ErrorReason(
            "Muitos pedidos de uma vez (erro 429)",
            "O YouTube pediu calma. Espera um pouquinho e tenta de novo.",
        )
        "500", "502", "503" -> list += ErrorReason(
            "O YouTube está instável (erro $code)",
            "O problema está do lado do YouTube. Espera alguns minutos e tenta de novo.",
        )
    }
    when (action) {
        InfoAction.COMMENT -> {
            list += ErrorReason(
                "Comentários desativados no vídeo",
                "O criador pode ter desligado os comentários desse vídeo. Aí ninguém consegue comentar, nem pelo app nem pelo YouTube.",
            )
            list += ErrorReason(
                "Texto marcado como spam",
                "Link, número de telefone ou certas palavras fazem o YouTube recusar o comentário na hora.",
            )
            list += ErrorReason(
                "Conta de criador / canal de marca",
                "Algumas contas de criador e canais de marca têm limitação pra comentar com essa sessão. Pra confirmar, tenta comentar pelo app do YouTube.",
            )
        }
        InfoAction.LIKE_COMMENT -> {
            list += ErrorReason(
                "Comentário removido",
                "Se o comentário foi apagado, não dá mais pra curtir.",
            )
            list += ErrorReason(
                "Conta de criador / canal de marca",
                "Algumas contas de criador e canais de marca têm limitação pra curtir comentário com essa sessão. Pra confirmar, tenta curtir pelo app do YouTube.",
            )
        }
        InfoAction.LIKE -> {
            list += ErrorReason(
                "Vídeo indisponível",
                "Se o vídeo saiu do ar ou ficou privado, não dá pra curtir.",
            )
            list += ErrorReason(
                "Sessão expirada",
                "Se a conta desconectou, conecta de novo e tenta.",
            )
        }
        InfoAction.SUBSCRIBE -> {
            list += ErrorReason(
                "Canal indisponível",
                "Se o canal foi excluído ou ficou privado, não dá pra inscrever.",
            )
            list += ErrorReason(
                "Sessão expirada",
                "Se a conta desconectou, conecta de novo e tenta.",
            )
        }
        InfoAction.PLAYLIST -> {
            list += ErrorReason(
                "Playlist removida",
                "Se a playlist foi apagada, não dá pra mexer nela.",
            )
        }
        InfoAction.YTMUSIC -> {
            list += ErrorReason(
                "Limite temporário do YouTube Music",
                "Nos dados móveis (IP compartilhado pela operadora) ou após muitas buscas seguidas, o YouTube Music pode bloquear temporariamente o acesso (HTTP 429 ou 403) e voltar sozinho depois de alguns minutos.",
            )
            list += ErrorReason(
                "Oscilação de rede ou tempo esgotado",
                "Se a conexão demorar demais para responder ou perder pacotes, o carregamento falha antes de trazer os dados.",
            )
            list += ErrorReason(
                "Use o log abaixo para confirmar",
                "Copie o log de diagnóstico logo abaixo para saber exatamente se foi HTTP 429, 403, 5xx ou tempo esgotado.",
            )
        }
        InfoAction.PLAYBACK -> {
            when (networkStatus) {
                NetworkStatus.OFFLINE -> list += ErrorReason(
                    "Sem conexão com a internet",
                    "O celular está sem Wi-Fi e sem dados móveis ativos. Ative a internet e tente novamente.",
                )
                NetworkStatus.WEAK -> list += ErrorReason(
                    "Conexão fraca ou instável",
                    "A sua rede está lenta ou oscilando, o que impediu o carregamento dessa faixa. Melhore o sinal ou troque de rede e tente novamente.",
                )
                NetworkStatus.ONLINE -> Unit
            }
            list += ErrorReason(
                "Não encontrado após 3 tentativas",
                "O app tentou buscar essa faixa em múltiplas fontes (InnerTube, NewPipe e alternativas), mas nenhuma retornou um áudio reproduzível.",
            )
            list += ErrorReason(
                "Tente novamente pelo player",
                "Toque no ícone laranja de alerta no mini player ou na faixa para fazer uma nova tentativa manual.",
            )
        }
        InfoAction.GENERIC -> {
            list += ErrorReason(
                "Sem conexão",
                "Se o celular estiver sem internet, o app nem consegue enviar.",
            )
            list += ErrorReason(
                "Sessão expirada",
                "Se a conta desconectou, conecta de novo e tenta.",
            )
        }
    }
    return list
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ErrorReasonsSheet(message: InfoMessage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
    val networkStatus = remember(message) { checkNetworkStatus(context) }
    val reasons = remember(message, networkStatus) { errorReasons(message.action, message.errorCode, networkStatus) }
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
            if (message.action == InfoAction.PLAYBACK && networkStatus != NetworkStatus.ONLINE) {
                Spacer(Modifier.height(10.dp))
                val netLabel = if (networkStatus == NetworkStatus.OFFLINE) "Sem conexão" else "Conexão fraca"
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFFF9F0A).copy(alpha = 0.18f)) {
                    Text(
                        netLabel,
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            reasons.forEach { reason ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Icon(AppIcons.ExclamationCircle, null, tint = Color(0xFFFF453A), modifier = Modifier.size(20.dp).padding(top = 2.dp))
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
                    Icon(AppIcons.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copiar log")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("O que tentar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val tips = when (message.action) {
                InfoAction.YTMUSIC -> listOf(
                    "Aguarda alguns segundos antes de fazer outra busca.",
                    "Evita trocar rápido demais entre abas para não gerar rajadas.",
                    "Se estiver nos dados móveis, testa no Wi-Fi (ou ativa/desativa modo avião para renovar o IP).",
                    "Copia o log acima para ver o motivo exato devolvido pelo servidor.",
                )
                InfoAction.PLAYBACK -> buildList {
                    if (networkStatus == NetworkStatus.OFFLINE) {
                        add("Ative o Wi-Fi ou os dados móveis e tente novamente.")
                    } else if (networkStatus == NetworkStatus.WEAK) {
                        add("Sua conexão parece fraca: aproxime-se do Wi-Fi ou troque de rede.")
                    }
                    add("Toque no ícone laranja de alerta no player (ou na faixa) para tentar novamente.")
                    add("Se continuar falhando, o áudio pode estar indisponível ou restrito no momento.")
                }
                else -> listOf(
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
