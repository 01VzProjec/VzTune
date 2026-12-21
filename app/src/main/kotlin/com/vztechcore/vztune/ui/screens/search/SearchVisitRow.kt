/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vztechcore.vztune.ui.screens.search

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.media.Radio
import com.vztechcore.vztune.ui.components.cards.ArtistCircleCard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SearchVisitRow(visit: SearchProfileVisit, onOpen: () -> Unit, onPlay: (Boolean) -> Unit,
    onFollow: () -> Unit, follows: (SearchProfileVisit) -> Flow<Boolean>) {
    val context = LocalContext.current
    var menu by remember(visit.key) { mutableStateOf(false) }
    var confirm by remember(visit.key) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF303037)), contentAlignment = Alignment.Center) {
            if (visit.avatar != null) AsyncImage(visit.avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(visit.name.take(1).uppercase(), color = Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(visit.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(visit.subscribers ?: if (visit.channel) "Canal" else "Artista", color = Color.LightGray, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        if (visit.channel) Spacer(Modifier.size(48.dp))
        else IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, "Opções de ${visit.name}", tint = Color.White) }
    }
    if (menu || confirm) {
        val following by remember(visit.key, follows) { follows(visit) }.collectAsStateWithLifecycle(initialValue = null as Boolean?)
        val current = following
        if (menu) ModalBottomSheet(onDismissRequest = { menu = false }, containerColor = Color(0xFF121829), contentColor = Color.White) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ArtistCircleCard(name = visit.name, imageUrl = visit.avatar, size = 104.dp, onClick = { menu = false; onOpen() })
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VisitAction("Aleatório", Icons.Filled.Shuffle, Modifier.weight(1f)) { menu = false; onPlay(false) }
                VisitAction("Criar Mix", VzIcons.Radio, Modifier.weight(1f)) { menu = false; onPlay(true) }
                VisitAction("Compartilhar", Icons.Filled.Share, Modifier.weight(1f)) {
                    val host = if (visit.channel) "www.youtube.com" else "music.youtube.com"
                    val path = if (visit.channel) "channel" else "browse"
                    val link = Uri.Builder().scheme("https").authority(host).appendPath(path).appendPath(visit.id).build()
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${visit.name}\n$link")
                    }, "Compartilhar perfil"))
                    menu = false
                }
            }
            TextButton(onClick = { menu = false; confirm = true }, enabled = current != null, modifier = Modifier.padding(start = 12.dp)) {
                Icon(if (current == true) SearchUnsubscribe else SearchSubscribe, null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(if (current == true) "Remover inscrição" else "Inscreva-se", color = Color.White)
            }
            Spacer(Modifier.navigationBarsPadding())
        }
        if (confirm) ModalBottomSheet(onDismissRequest = { confirm = false }, containerColor = Color(0xFF121829), contentColor = Color.White) {
            Column(Modifier.padding(20.dp).navigationBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF303037)), contentAlignment = Alignment.Center) {
                        if (visit.avatar != null) AsyncImage(visit.avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Text(visit.name.take(1).uppercase(), color = Color.White)
                    }
                    Text(visit.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Esta alteração vale no VzTune, não na sua conta do YouTube.", Modifier.padding(vertical = 12.dp))
                Button(enabled = current != null, onClick = { confirm = false; onFollow() }) {
                    Text(if (current == true) "Remover inscrição" else "Inscrever-se")
                }
            }
        }
    }
}

@Composable private fun VisitAction(label: String, icon: ImageVector, modifier: Modifier, action: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF33333C)).clickable(onClick = action).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null); Spacer(Modifier.height(6.dp)); Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
