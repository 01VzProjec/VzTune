/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Artist-specific variant of the channel subscription button; leaves the shared channel UI untouched.
package com.vztechcore.vztune.ui.screens.artist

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
internal fun ArtistSubscribeButton(vzSubscribed: Boolean, ytSubscribed: Boolean?, hasAccount: Boolean, checking: Boolean, onRecheck: () -> Unit, onVzToggle: () -> Unit, onYtClick: () -> Unit, onNeedLogin: () -> Unit, modifier: Modifier = Modifier, count: String? = null, allowYouTube: Boolean = true) {
    var showMenu by remember { mutableStateOf(false) }
    val remote = ytSubscribed == true
    val any = vzSubscribed || remote
    val caption = when {
        any -> "Inscrito"
        allowYouTube && hasAccount && ytSubscribed == null -> "Inscrição"
        else -> "Inscreva-se"
    }
    val label = listOfNotNull(caption, count).joinToString(" ")
    val bg = when {
        vzSubscribed && remote -> Brush.horizontalGradient(listOf(Color.White, Color.White))
        vzSubscribed xor remote -> Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0.12f)))
        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val textColor = if (vzSubscribed && remote) Color.Black else Color.White
    Box(modifier.height(ArtistActionHeight).clip(RoundedCornerShape(50)).background(bg).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(50)).clickable { showMenu = true }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (any) VzIcons.PersonCheck else VzIcons.PersonAdd, null, tint = textColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = textColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
    if (showMenu) {
        ArtistSubscriptionSheet(
            vzSubscribed, ytSubscribed, hasAccount, checking, onRecheck, onVzToggle,
            onYtClick, onNeedLogin, onDismiss = { showMenu = false }, allowYouTube = allowYouTube,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistSubscriptionSheet(
    vzSubscribed: Boolean, ytSubscribed: Boolean?, hasAccount: Boolean, checking: Boolean,
    onRecheck: () -> Unit, onVzToggle: () -> Unit, onYtClick: () -> Unit, onNeedLogin: () -> Unit,
    onDismiss: () -> Unit, allowYouTube: Boolean = true, vzActionEnabled: Boolean = true,
) {
    val remote = ytSubscribed == true
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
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
