/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vztechcore.vztune.ui.components.search

import com.vztechcore.vztune.ui.components.badges.VerifiedBadge
import com.vztechcore.vztune.ui.screens.search.SearchProfileVisit

import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.components.sheets.StandardTrackOptionsLayout
import com.vztechcore.vztune.ui.components.sheets.TopActionCard
import com.vztechcore.vztune.ui.components.sheets.TrackSheetHeader
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.auth.VzLoginExplainerSheet
import com.vztechcore.vztune.ui.screens.artist.ArtistUiState
import com.vztechcore.vztune.ui.components.subscribe.ArtistSubscriptionSheet
import com.vztechcore.vztune.ui.screens.artist.rememberArtistSubscription
import com.vztechcore.vztune.ui.icons.actions.Share
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shuffle
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.media.Radio
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.painterResource
import com.vztechcore.vztune.R
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SearchVisitRow(visit: SearchProfileVisit, onOpen: () -> Unit, onPlay: (Boolean) -> Unit,
    onFollow: () -> Unit, follows: (SearchProfileVisit) -> Flow<Boolean>,
    renderRow: (@Composable (openMenu: () -> Unit) -> Unit)? = null,
) {
    val context = LocalContext.current
    var menu by remember(visit.key) { mutableStateOf(false) }
    var confirm by remember(visit.key) { mutableStateOf(false) }
    var showLogin by remember(visit.key) { mutableStateOf(false) }
    if (renderRow != null) renderRow { menu = true }
    else Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF303037)), contentAlignment = Alignment.Center) {
            val holder = painterResource(R.drawable.holder)
            AsyncImage(
                visit.avatar?.takeIf { it.isNotBlank() }, null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop, placeholder = holder, error = holder, fallback = holder,
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(visit.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                VerifiedBadge(visit.verifiedKind, 16.dp, Modifier.padding(start = 4.dp))
            }
            Text(visit.subscribers ?: if (visit.channel) "Canal" else "Artista", color = Color.LightGray, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        if (visit.channel) Spacer(Modifier.size(48.dp))
        else IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, "Opções de ${visit.name}", tint = Color.White) }
    }
    if (menu || confirm) {
        val following by remember(visit.key, follows) { follows(visit) }
            .collectAsStateWithLifecycle(initialValue = null as Boolean?)
        val profileUrl = remember(visit.key) {
            Uri.Builder().scheme("https").authority("music.youtube.com")
                .appendPath("browse").appendPath(visit.id).build()
        }
        if (menu) StandardTrackOptionsLayout(onDismiss = { menu = false }) {
            TrackSheetHeader(visit.name, visit.subscribers ?: "Artista", visit.avatar, CircleShape)
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.08f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TopActionCard(Icons.Filled.Shuffle, "Aleatório") { menu = false; onPlay(false) }
                TopActionCard(VzIcons.Radio, "Criar Mix") { menu = false; onPlay(true) }
                TopActionCard(VzIcons.Share, "Compartilhar") {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${visit.name}\n$profileUrl")
                    }
                    context.startActivity(Intent.createChooser(intent, "Compartilhar perfil"))
                    menu = false
                }
            }
            SheetOptionRow(
                icon = if (following == true) SearchUnsubscribe else SearchSubscribe,
                label = if (following == true) "Gerenciar inscrição" else "Inscreva-se",
                subtitle = "VzTube ou YT Music",
                onClick = { menu = false; confirm = true },
            )
        }
        if (confirm) {
            val state = remember(visit.key, visit.name) { ArtistUiState(artistId = visit.id, name = visit.name) }
            val remote = rememberArtistSubscription(state)
            val channelId = remote.channelId
            ArtistSubscriptionSheet(
                vzSubscribed = following == true,
                ytSubscribed = remote.subscribed,
                hasAccount = remote.hasAccount && channelId != null,
                checking = remote.checking,
                onRecheck = remote.retry,
                onVzToggle = onFollow,
                onYtClick = { if (channelId != null) VzAuth.openSubscribe(channelId) },
                onNeedLogin = {
                    if (channelId != null) showLogin = true
                    else try {
                        // The history may only know the artist's browse ID, not a channel ID.
                        context.startActivity(Intent(Intent.ACTION_VIEW, profileUrl))
                    } catch (_: android.content.ActivityNotFoundException) {
                        android.widget.Toast.makeText(context, "Não foi possível abrir o YT Music.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { confirm = false },
                vzActionEnabled = following != null,
            )
        }
    }
    if (showLogin) VzLoginExplainerSheet(onDismiss = { showLogin = false })
}
