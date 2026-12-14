package com.vztechcore.vztune.ui.screens.medialist

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.components.sheets.VzCoverEditor
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.DeleteFilled
import com.vztechcore.vztune.ui.icons.actions.Edit
import com.vztechcore.vztune.ui.icons.media.Album

private val EditSheetColor = Color(0xFF121829)
private fun editKey(track: Track) = "${track.source.name}:${track.id}"

@Composable
internal fun LocalPlaylistEditor(
    state: MediaListUiState,
    onExit: () -> Unit,
    onRename: (String) -> Unit,
    onChangeCover: (Uri) -> Unit,
    onRestoreCover: (() -> Unit)?,
    onRemoveTracks: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by remember(state.listId) { mutableStateOf(emptySet<String>()) }
    var pendingRemove by remember { mutableStateOf(emptySet<String>()) }
    var rename by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var coverMenu by remember { mutableStateOf(false) }
    var pendingCover by remember { mutableStateOf<Uri?>(null) }
    val tracks = remember(state.allTracks) { state.allTracks.distinctBy(::editKey) }
    val liveKeys = remember(tracks) { tracks.map(::editKey).toSet() }
    val activeSelection = selected intersect liveKeys
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingCover = uri
    }
    BackHandler(onBack = onExit)
    Column(modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Editar playlist", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { coverMenu = true }) { Icon(VzIcons.Album, "Editar capa", tint = Color.White) }
            IconButton(onClick = { draftName = state.title; rename = true }) { Icon(VzIcons.Edit, "Editar nome", tint = Color.White) }
            if (activeSelection.isNotEmpty()) IconButton(onClick = { pendingRemove = activeSelection }) {
                Icon(VzIcons.DeleteFilled, "Remover faixas selecionadas", tint = Color(0xFFFF9C9C))
            }
            IconButton(onClick = onExit) { Icon(VzIcons.Close, "Sair da edição", tint = Color.White) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(state.thumbnailUrl, null, Modifier.size(60.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(state.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (activeSelection.isEmpty()) "Tudo · ${tracks.size} faixas" else "${activeSelection.size} selecionadas",
                    color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 145.dp)) {
            if (tracks.isEmpty()) item("empty") {
                Text("Nenhuma faixa nesta playlist.", Modifier.padding(16.dp), color = Color.White.copy(alpha = .7f))
            }
            items(tracks, key = ::editKey) { track ->
                val key = editKey(track)
                val checked = key in activeSelection
                Row(Modifier.fillMaxWidth().background(if (checked) Color(0xFF121829) else Color.Black)
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(track.thumbnailUrl, null, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Color.White.copy(alpha = .65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { selected = selected - key; onRemoveTracks(setOf(key)) }) {
                        Icon(VzIcons.DeleteFilled, "Remover ${track.title} da playlist", tint = Color(0xFFFF9C9C))
                    }
                    Checkbox(checked, onCheckedChange = { value -> selected = if (value) selected + key else selected - key },
                        modifier = Modifier.semantics { contentDescription = "Selecionar ${track.title}" })
                }
            }
        }
    }
    if (pendingRemove.isNotEmpty()) AlertDialog(onDismissRequest = { pendingRemove = emptySet() },
        containerColor = EditSheetColor, title = { Text("Remover faixas?", color = Color.White) },
        text = { Text("Remover ${pendingRemove.size} faixas desta playlist? Os downloads não serão apagados.", color = Color.White) },
        dismissButton = { TextButton(onClick = { pendingRemove = emptySet() }) { Text("Cancelar") } },
        confirmButton = { TextButton(onClick = {
            val keys = pendingRemove intersect liveKeys
            selected = selected - keys
            pendingRemove = emptySet()
            if (keys.isNotEmpty()) onRemoveTracks(keys)
        }) { Text("Remover") } })
    if (rename) AlertDialog(onDismissRequest = { rename = false }, containerColor = EditSheetColor,
        title = { Text("Editar nome", color = Color.White) },
        text = { OutlinedTextField(draftName, { draftName = it }, singleLine = true, label = { Text("Nome da playlist") }) },
        dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancelar") } },
        confirmButton = { TextButton(enabled = draftName.isNotBlank(), onClick = { onRename(draftName); rename = false }) { Text("Salvar") } })
    if (coverMenu) AlertDialog(onDismissRequest = { coverMenu = false }, containerColor = EditSheetColor,
        title = { Text("Editar capa", color = Color.White) },
        text = {
            Column {
                TextButton(onClick = { coverMenu = false; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Escolher foto") }
                if (onRestoreCover != null) TextButton(onClick = { coverMenu = false; onRestoreCover() }) { Text("Usar capa automática") }
            }
        }, confirmButton = { TextButton(onClick = { coverMenu = false }) { Text("Cancelar") } })
    pendingCover?.let { source ->
        VzCoverEditor(source, onDismiss = { pendingCover = null }, onConfirm = { cropped ->
            pendingCover = null
            onChangeCover(cropped)
        })
    }
}
