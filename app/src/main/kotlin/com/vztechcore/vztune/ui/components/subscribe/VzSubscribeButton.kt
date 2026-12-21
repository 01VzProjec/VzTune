/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Artist-specific variant of the channel subscription button; leaves the shared channel UI untouched.
package com.vztechcore.vztune.ui.components.subscribe

import com.vztechcore.vztune.ui.components.badges.ArtistPlatform
import com.vztechcore.vztune.ui.components.badges.PlatformBadge
import com.vztechcore.vztune.ui.components.headers.ArtistActionHeight

import androidx.compose.material3.TextButton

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

enum class SubscribePlatform { CANAL, ARTISTA }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzSubscribeButton(
    vzSubscribed: Boolean, ytSubscribed: Boolean?, hasAccount: Boolean,
    onVzToggle: () -> Unit, onYtClick: () -> Unit, onNeedLogin: () -> Unit,
    modifier: Modifier = Modifier, checking: Boolean = false, count: String? = null,
    allowYouTube: Boolean = true, onRecheck: () -> Unit = {},
    platform: SubscribePlatform = SubscribePlatform.CANAL,
    onViewProfile: (() -> Unit)? = null,
) {
    var showMenu by remember { mutableStateOf(false) }
    val remote = ytSubscribed == true
    val artist = platform == SubscribePlatform.ARTISTA
    val any = vzSubscribed || remote
    val label = listOfNotNull(if (any) "Inscrito" else "Inscreva-se", count).joinToString(" ")
    val bg = when {
        vzSubscribed && remote -> Brush.horizontalGradient(listOf(Color.White, Color.White))
        vzSubscribed xor remote -> Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0.12f)))
        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val textColor = if (vzSubscribed && remote) Color.Black else Color.White
    Box(modifier.height(if (artist) ArtistActionHeight else 32.dp).clip(RoundedCornerShape(50)).background(bg).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(50)).clickable { showMenu = true }.padding(horizontal = if (artist) 10.dp else 14.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (any) VzIcons.PersonCheck else VzIcons.PersonAdd, null, tint = textColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            if (artist) Text(label, style = MaterialTheme.typography.labelMedium, color = textColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            else Text(label, style = MaterialTheme.typography.labelMedium, color = textColor, fontWeight = FontWeight.Bold)
        }
    }
    if (showMenu && artist) {
        ArtistSubscriptionSheet(vzSubscribed, ytSubscribed, hasAccount, checking, onRecheck,
            onVzToggle, onYtClick, onNeedLogin, onDismiss = { showMenu = false },
            allowYouTube = allowYouTube, onViewProfile = onViewProfile)
    } else if (showMenu) {
        ModalBottomSheet(onDismissRequest = { showMenu = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text("Inscrição", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                // VzTube: tocar ja inscreve OU ja cancela. Sem segunda confirmacao.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).clickable { onVzToggle(); showMenu = false }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (vzSubscribed) "Cancelar inscrição no VzTube" else "Inscreva-se no VzTube", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                if (allowYouTube) {
                Spacer(Modifier.height(8.dp))
                // YouTube: tocar ja inscreve OU ja cancela (VzYouTubeActions executa na hora, sem dialog).
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (hasAccount) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.04f)).clickable(enabled = !checking) { if (!hasAccount) { showMenu = false; onNeedLogin() } else if (ytSubscribed == null) { onRecheck() } else { onYtClick(); showMenu = false } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (remote) "Cancelar inscrição no YouTube" else "Inscreva-se no YouTube", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = if (hasAccount) Color.White else Color.White.copy(alpha = 0.45f), modifier = Modifier.weight(1f))
                    if (!hasAccount) Text("Sem conta", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.45f))
                }
                Spacer(Modifier.height(8.dp))
                }
                onViewProfile?.let { open ->
                    TextButton(onClick = { showMenu = false; open() }) { Text("Ver canal") }
                }
                Text(if (vzSubscribed && remote) "Inscrito no VzTube e no YouTube." else if (vzSubscribed xor remote) "Inscrito em só um — toca para cancelar ou inscrever no outro." else "Escolhe onde quer se inscrever. Tocar já inscreve, sem confirmar.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistSubscriptionSheet(
    vzSubscribed: Boolean, ytSubscribed: Boolean?, hasAccount: Boolean, checking: Boolean,
    onRecheck: () -> Unit, onVzToggle: () -> Unit, onYtClick: () -> Unit, onNeedLogin: () -> Unit,
    onDismiss: () -> Unit, allowYouTube: Boolean = true,
    onViewProfile: (() -> Unit)? = null, vzActionEnabled: Boolean = true,
) {
    val remote = ytSubscribed == true
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            onViewProfile?.let { open ->
                TextButton(onClick = { onDismiss(); open() }) { Text("Ver artista") }
            }
            Text("Inscrição", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // The local action remains independent of the remote subscription.
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).clickable(enabled = vzActionEnabled) { onVzToggle(); onDismiss() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PlatformBadge(ArtistPlatform.VZTUBE)
                Spacer(Modifier.width(10.dp))
                Text(if (vzSubscribed) "Cancelar inscrição no VzTube" else "Inscreva-se no VzTube", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            if (allowYouTube) {
                Spacer(Modifier.height(8.dp))
                // Do not accidentally toggle a subscription when its status is unknown.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(enabled = !checking) {
                        when {
                            !hasAccount -> { onDismiss(); onNeedLogin() }
                            ytSubscribed == null -> onRecheck()
                            else -> { onDismiss(); onYtClick() }
                        }
                    }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlatformBadge(ArtistPlatform.YT_MUSIC)
                    Spacer(Modifier.width(10.dp))
                    Text(when {
                        checking && ytSubscribed == null -> "Verificando no YT Music…"
                        remote -> "Cancelar inscrição no YT Music"
                        hasAccount && ytSubscribed == null -> "Verificar inscrição no YT Music"
                        else -> "Inscreva-se no YT Music"
                    }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
