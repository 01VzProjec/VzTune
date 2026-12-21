/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.sheets

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vztechcore.vztune.ui.icons.actions.Fullscreen
import com.vztechcore.vztune.ui.icons.actions.FullscreenExit

import android.net.Uri
import com.vztechcore.vztune.ui.components.sheets.VzCoverEditor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.AddPhotoAlternate

private val SheetBackground = Color(0xFF121829)
private val AccentBlue = Color(0xFF60A5FA)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePlaylistSheet(
    onDismiss: () -> Unit,
    onConfirm: (name: String, coverUri: Uri?) -> Unit,
) {
    PlaylistDetailsSheet(onDismiss = onDismiss, onSave = { name, cover, _, _ -> onConfirm(name, cover) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistDetailsSheet(
    initialName: String = "",
    initialCover: String? = null,
    initialDescription: String? = null,
    editing: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, Uri?, String?, Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var description by rememberSaveable { mutableStateOf(initialDescription.orEmpty()) }
    var descriptionExpanded by rememberSaveable { mutableStateOf(false) }
    var autoCover by rememberSaveable { mutableStateOf(false) }
    var cover by rememberSaveable { mutableStateOf<Uri?>(null) }
    val coverPreview: Any? = cover ?: initialCover?.takeUnless { autoCover || it.startsWith("vz_color:") }

    var pendingCover by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingCover = uri
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SheetBackground,
        contentColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = if (editing) "Editar playlist" else "Nova playlist",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (coverPreview != null) {
                        AsyncImage(
                            model = coverPreview,
                            contentDescription = "Capa da playlist",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp),
                        )
                    } else {
                        Icon(
                            VzIcons.AddPhotoAlternate,
                            contentDescription = "Escolher capa",
                            tint = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Nome da playlist", color = Color.White.copy(alpha = 0.5f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        cursorColor = Color.White,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                label = { Text("Descrição") }, minLines = 1, maxLines = 3,
                modifier = Modifier.fillMaxWidth(), colors = playlistFieldColors(),
                trailingIcon = { IconButton(onClick = { descriptionExpanded = true }) {
                    Icon(VzIcons.Fullscreen, "Expandir descrição", tint = Color.White)
                } },
            )
            if (editing) TextButton(onClick = { cover = null; autoCover = true }) {
                Text(if (autoCover) "Capa automática selecionada" else "Usar capa automática", color = AccentBlue)
            } else Text(
                text = "Sem foto, o VzTube gera uma capa automática para a sua playlist.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.5f),
            )

            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar", color = Color.White.copy(alpha = 0.75f))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSave(name.trim(), cover, description.trim().ifBlank { null }, autoCover) },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color(0xFF0A0F1E),
                        disabledContainerColor = Color.White.copy(alpha = 0.12f),
                        disabledContentColor = Color.White.copy(alpha = 0.4f),
                    ),
                ) {
                    Text("Confirmar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    pendingCover?.let { source ->
        VzCoverEditor(source, onDismiss = { pendingCover = null }, onConfirm = { cropped ->
            cover = cropped
            autoCover = false
            pendingCover = null
        })
    }

    if (descriptionExpanded) PlaylistDescriptionEditor(description,
        onConfirm = { description = it; descriptionExpanded = false })

}


@Composable
private fun playlistFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedLabelColor = AccentBlue, unfocusedLabelColor = Color.White.copy(alpha = .68f),
    focusedBorderColor = AccentBlue, unfocusedBorderColor = Color.White.copy(alpha = .25f),
    cursorColor = Color.White,
)

@Composable
private fun PlaylistDescriptionEditor(initialText: String, onConfirm: (String) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(initialText) }
    val collapse = { onConfirm(draft) }
    Dialog(onDismissRequest = collapse, properties = DialogProperties(usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().imePadding().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = collapse) { Icon(VzIcons.FullscreenExit, "Voltar ao campo de descrição", tint = Color.White) }
                Text("Descrição", modifier = Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Button(onClick = collapse, colors = ButtonDefaults.buttonColors(containerColor = AccentBlue,
                    contentColor = Color(0xFF0A0F1E))) { Text("Confirmar", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(draft, { draft = it }, label = { Text("Descrição da playlist") },
                colors = playlistFieldColors(), modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
}
