/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.text

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close

/**
 * VzDescription - componente compartilhado de descricao.
 * Usa o MESMO sistema do canal (LinkifiedText):
 *  URL = azul marinho 0xFF2F6BFF, sheet Copiar / Abrir no navegador
 *  E-mail = azul claro 0xFF5AB0FF, clica -> sheet Enviar e-mail / Copiar e-mail (Enviar e-mail e o principal)
 *  @nick = azul claro, clica -> copia
 *  Telefone / WhatsApp = verde 0xFF3DDC84, clica -> sheet Salvar número (adivinha o pais, 00 + picker) / Abrir no WhatsApp / Copiar
 *  #hashtag = azul claro, so cor
 *
 * Usa em: Descricao de Shorts, Videos, Musicas, Canais, Artistas, etc.
 * Nao duplica regex / cor / sheet em cada tela.
 */
@Composable
fun VzDescriptionText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.White.copy(alpha = 0.85f),
    maxLines: Int = Int.MAX_VALUE,
    onPlainClick: (() -> Unit)? = null,
) {
    LinkifiedText(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        onPlainClick = onPlainClick,
    )
}

/** Uma linha de stat da descricao: valor em cima, label embaixo. */
@Composable
fun VzDescStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

/**
 * BottomSheet de descricao reutilizavel.
 * Shorts usa com showDescription=true inicial. Videos / Musicas / Canais usam do mesmo jeito,
 * so mudando titulo, stats e descricao. Fecha com X ou arrastando.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzDescriptionSheet(
    title: String,
    description: String,
    channelName: String = "",
    channelHandle: String? = null,
    channelAvatarUrl: String? = null,
    likeText: String? = null,
    viewText: String? = null,
    publishedText: String? = null,
    onClose: () -> Unit,
    onOpenChannel: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121829),
        contentColor = Color.White,
        scrimColor = Color.Transparent,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    Icon(VzIcons.Close, "Fechar descricao", tint = Color.White)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (channelName.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = onOpenChannel != null) { onOpenChannel?.invoke() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                        if (!channelAvatarUrl.isNullOrBlank()) {
                            AsyncImage(model = channelAvatarUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(channelName, style = MaterialTheme.typography.bodyLarge, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!channelHandle.isNullOrBlank()) {
                            Text(channelHandle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                        }
                    }
                }
            }
            if (likeText != null || viewText != null || publishedText != null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    VzDescStat(likeText ?: "\u2014", "Marcacoes Gostei")
                    VzDescStat(viewText ?: "\u2014", "Visualizacoes")
                    VzDescStat(publishedText ?: "\u2014", "Atras")
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(12.dp)
            ) {
                VzDescriptionText(text = description)
            }
        }
    }
}
