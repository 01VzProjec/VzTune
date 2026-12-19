/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.text

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.PersonAdd
import com.vztechcore.vztune.ui.icons.actions.PersonCheck
import com.vztechcore.vztune.ui.icons.navigation.Search
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzSubscribeButton(vzSubscribed: Boolean, ytSubscribed: Boolean, hasAccount: Boolean, onVzToggle: () -> Unit, onYtClick: () -> Unit, onNeedLogin: () -> Unit, modifier: Modifier = Modifier) {
    var showMenu by remember { mutableStateOf(false) }
    val any = vzSubscribed || ytSubscribed
    val label = if (any) "Inscrito" else "Inscreva-se"
    val bg = when {
        vzSubscribed && ytSubscribed -> Brush.horizontalGradient(listOf(Color.White, Color.White))
        vzSubscribed xor ytSubscribed -> Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0.12f)))
        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val textColor = if (vzSubscribed && ytSubscribed) Color.Black else Color.White
    Box(modifier.height(32.dp).clip(RoundedCornerShape(50)).background(bg).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(50)).clickable { showMenu = true }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (any) VzIcons.PersonCheck else VzIcons.PersonAdd, null, tint = textColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = textColor, fontWeight = FontWeight.Bold)
        }
    }
    if (showMenu) {
        ModalBottomSheet(onDismissRequest = { showMenu = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text("Inscrição", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                // VzTube: tocar ja inscreve OU ja cancela. Sem segunda confirmacao.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).clickable { onVzToggle(); showMenu = false }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (vzSubscribed) "Cancelar inscrição no VzTube" else "Inscreva-se no VzTube", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                // YouTube: tocar ja inscreve OU ja cancela (VzYouTubeActions executa na hora, sem dialog).
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (hasAccount) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.04f)).clickable { if (!hasAccount) { showMenu = false; onNeedLogin() } else { onYtClick(); showMenu = false } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ytSubscribed) "Cancelar inscrição no YouTube" else "Inscreva-se no YouTube", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = if (hasAccount) Color.White else Color.White.copy(alpha = 0.45f), modifier = Modifier.weight(1f))
                    if (!hasAccount) Text("Sem conta", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.45f))
                }
                Spacer(Modifier.height(8.dp))
                Text(if (vzSubscribed && ytSubscribed) "Inscrito no VzTube e no YouTube." else if (vzSubscribed xor ytSubscribed) "Inscrito em só um — toca para cancelar ou inscrever no outro." else "Escolhe onde quer se inscrever. Tocar já inscreve, sem confirmar.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
fun VzLoadingDots() {
    var dots by remember { mutableStateOf(".") }
    LaunchedEffect(Unit) {
        var n = 1
        while (true) {
            dots = ".".repeat(n)
            delay(150)
            n = if (n >= 3) 1 else n + 1
        }
    }
    Text(dots, style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
}

@Composable
fun VzLoadMoreContent(isLoading: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isLoading) {
            Text("Buscando", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(2.dp))
            VzLoadingDots()
        } else {
            Text("Buscar mais", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Icon(VzIcons.Search, "Buscar mais", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
