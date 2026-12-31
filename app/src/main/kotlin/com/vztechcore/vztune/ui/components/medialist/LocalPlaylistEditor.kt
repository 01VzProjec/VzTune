/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.medialist

import com.vztechcore.vztune.ui.screens.medialist.MediaListViewModel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.data.prefs.models.StoredTrack
import com.vztechcore.vztune.ui.components.sheets.PlaylistPickerSheet
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.DeleteFilled
import com.vztechcore.vztune.ui.icons.media.PlaylistAdd
import com.vztechcore.vztune.ui.components.sheets.PlaylistDetailsSheet

private val SelectionSurface = Color(0xFF121829)

@Composable
internal fun PlaylistSelectionBar(count: Int, onRemove: () -> Unit, onCopy: () -> Unit,
    onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(SelectionSurface).statusBarsPadding().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (count == 1) "1 faixa selecionada" else "$count faixas selecionadas",
            Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = onRemove) { Icon(AppIcons.DeleteFilled, "Remover da playlist", tint = Color(0xFFF87171)) }
        IconButton(onClick = onCopy) { Icon(AppIcons.PlaylistAdd, "Adicionar a outra playlist", tint = Color.White) }
        IconButton(onClick = onClose) { Icon(AppIcons.Close, "Sair da seleção", tint = Color.White) }
    }
}

@Composable
internal fun PlaylistRemoveDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = SelectionSurface,
        title = { Text("Remover da playlist?", color = Color.White) },
        text = { Text(if (count == 1) "Esta faixa sairá da playlist. O download não será apagado." else "$count faixas sairão desta playlist. Os downloads não serão apagados.", color = Color.White) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = Color.White) } },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Remover", color = Color(0xFFF87171)) } })
}

@Composable
internal fun PlaylistBatchPicker(viewModel: MediaListViewModel, sourceId: String, tracks: List<Track>, onDismiss: () -> Unit) {
    val first = tracks.firstOrNull() ?: return
    val flow = remember(viewModel) { viewModel.localPlaylistChoices }
    val playlists by flow.collectAsState(initial = emptyList())
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        PlaylistDetailsSheet(onDismiss = { creating = false }, onSave = { name, uri, description, _ ->
            viewModel.createPlaylistFromSelection(name, uri, description, tracks)
            creating = false
        })
    } else {
        PlaylistPickerSheet(title = "Adicionar a outra playlist", playlists = playlists.filterNot { it.id == sourceId },
            track = first, batchKeys = tracks.map { StoredTrack.from(it).key }.toSet(),
            onPick = { viewModel.copyPlaylistTracks(it.id, tracks) },
            onRemove = {}, onCreateClick = { creating = true }, onDismiss = onDismiss)
    }
}
