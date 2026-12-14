package com.vztechcore.vztune.ui.components.sheets

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.AddToQueue
import com.vztechcore.vztune.ui.icons.actions.DeleteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteFilled
import com.vztechcore.vztune.ui.icons.actions.FavoriteOutline
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.PlayNext
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.media.Album
import com.vztechcore.vztune.ui.icons.media.Artist
import com.vztechcore.vztune.ui.icons.media.Download
import com.vztechcore.vztune.ui.icons.media.DownloadDone
import com.vztechcore.vztune.ui.screens.medialist.MediaListUiState

private val SheetContainerColor = Color(0xFF121829)
private val DownloadGreen = Color(0xFF22C55E)

/**
 * Menu dos 3 pontinhos da playlist/album.
 *
 * FIX8: reescrito com a ORDEM PEDIDA, igual ao menu de faixa:
 *  1. Salvar na biblioteca
 *  2. Reproduzir a seguir
 *  3. Adicionar a fila
 *  4. Baixar playlist
 *  5. Ir para a pagina do canal
 *  6. Compartilhar
 * Depois, so pra playlist local: Renomear / Trocar capa / Excluir.
 *
 * A "pagina do canal" usa onOpenChannel (MediaListViewModel.onOpenArtist): YouTube
 * resolve o canal real via NewPipe, YT Music resolve por nome com contexto da
 * playlist, album abre o artista do album. Nunca chuta artista por nome solto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaListOptionsSheet(
    state: MediaListUiState,
    allTracksDownloaded: Boolean,
    isDownloadingBatch: Boolean,
    batchDownloadProgress: Float,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNextAll: () -> Unit,
    onAddToQueueAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onOpenDownloadsScreen: () -> Unit,
    onOpenArtistByName: (String) -> Unit,
    onDeleteLocalPlaylist: () -> Unit,
    onRenameLocalPlaylist: (String) -> Unit,
    onChangeLocalPlaylistCover: (Uri) -> Unit,
    onOpenChannel: () -> Unit = {},
    onRestoreLocalPlaylistCover: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf(state.title) }
    var pendingCover by remember { mutableStateOf<Uri?>(null) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingCover = uri
    }

    val isYouTubePlaylist = state.isYouTubePlaylistOrigin
    val trackCount = state.originalTrackCount?.takeIf { it > 0 } ?: state.allTracks.size
    val ownerName = state.owner?.takeIf { it.isNotBlank() }
    val shareText = when {
        state.isAlbum -> "https://music.youtube.com/browse/${state.listId}"
        isYouTubePlaylist -> "https://www.youtube.com/playlist?list=${state.listId}"
        else -> "https://music.youtube.com/playlist?list=${state.listId}"
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(text = "Excluir playlist?", color = Color.White) },
            text = { Text(text = "“${state.title}” vai ser excluída da sua biblioteca.", color = Color.White.copy(alpha = 0.7f)) },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDismiss(); onDeleteLocalPlaylist() }) {
                    Text(text = "Excluir", color = Color(0xFFF87171))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(text = "Cancelar", color = Color.White)
                }
            },
            containerColor = SheetContainerColor,
        )
    }
    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(text = "Renomear playlist", color = Color.White) },
            text = {
                TextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(alpha = 0.08f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = renameText.trim()
                    showRename = false
                    if (clean.isNotBlank()) { onDismiss(); onRenameLocalPlaylist(clean) }
                }) {
                    Text(text = "Salvar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) {
                    Text(text = "Cancelar", color = Color.White)
                }
            },
            containerColor = SheetContainerColor,
        )
    }

    pendingCover?.let { source ->
        VzCoverEditor(source, onDismiss = { pendingCover = null }, onConfirm = { cropped ->
            pendingCover = null
            onChangeLocalPlaylistCover(cropped)
            onDismiss()
        })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetContainerColor,
        contentColor = Color.White,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            // Header: capa + titulo + dono.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    val cover = state.thumbnailUrl ?: state.mosaicThumbnails.firstOrNull()
                    if (!cover.isNullOrBlank()) {
                        AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    val headerSub = listOfNotNull(
                        ownerName,
                        if (trackCount > 0) "$trackCount faixas" else null,
                    ).joinToString(" • ")
                    if (headerSub.isNotBlank()) {
                        Text(
                            text = headerSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 1. Salvar na biblioteca
            MediaListSheetRow(
                icon = if (state.isFavorite) VzIcons.FavoriteFilled else VzIcons.FavoriteOutline,
                iconTint = if (state.isFavorite) Color(0xFFEC4899) else Color.White,
                label = if (state.isFavorite) "Remover da biblioteca" else "Salvar na biblioteca",
                onClick = { onDismiss(); onToggleFavorite() },
            )
            // 2. Reproduzir a seguir
            MediaListSheetRow(
                icon = VzIcons.PlayNext,
                label = "Reproduzir a seguir",
                subtitle = "Toca a playlist depois da atual",
                onClick = { onDismiss(); onPlayNextAll() },
            )
            // 3. Adicionar a fila
            MediaListSheetRow(
                icon = VzIcons.AddToQueue,
                label = "Adicionar a fila",
                subtitle = "Toca no final da fila",
                onClick = { onDismiss(); onAddToQueueAll() },
            )
            // 4. Baixar playlist / album
            if (allTracksDownloaded) {
                MediaListSheetRow(
                    icon = VzIcons.DownloadDone,
                    iconTint = DownloadGreen,
                    label = if (state.isAlbum) "Álbum baixado" else "Playlist baixada",
                    subtitle = "Ver em Downloads",
                    onClick = { onDismiss(); onOpenDownloadsScreen() },
                )
            } else if (isDownloadingBatch) {
                MediaListSheetRow(
                    icon = VzIcons.Download,
                    label = "Baixando...",
                    subtitle = "${(batchDownloadProgress * 100).toInt()}%",
                    onClick = { onDismiss(); onOpenDownloadsScreen() },
                )
            } else {
                MediaListSheetRow(
                    icon = VzIcons.Download,
                    label = if (state.isAlbum) "Baixar álbum" else "Baixar playlist",
                    subtitle = "Baixar todas as faixas",
                    onClick = { onDismiss(); onDownloadAll() },
                )
            }
            // 5. Ir para a pagina do canal / artista
            if (!ownerName.isNullOrBlank() || !state.artistId.isNullOrBlank()) {
                MediaListSheetRow(
                    icon = if (isYouTubePlaylist) VzIcons.Person else VzIcons.Artist,
                    label = if (isYouTubePlaylist) "Ir para a página do canal" else "Ir para a página do artista",
                    subtitle = ownerName ?: state.subtitle,
                    onClick = { onDismiss(); onOpenChannel() },
                )
            }
            // 6. Compartilhar
            MediaListSheetRow(
                icon = VzIcons.Share,
                label = "Compartilhar",
                subtitle = if (state.isAlbum) "Enviar o link do álbum" else "Enviar o link da playlist",
                onClick = {
                    onDismiss()
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, null))
                },
            )

            // Playlist local: gerenciar.
            if (state.isLocal) {
                MediaListSheetRow(
                    icon = null,
                    label = "Renomear playlist",
                    onClick = { renameText = state.title; showRename = true },
                )
                MediaListSheetRow(
                    icon = VzIcons.Album,
                    label = "Trocar capa",
                    subtitle = "Escolher uma foto da galeria",
                    onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
                if (onRestoreLocalPlaylistCover != null) {
                    MediaListSheetRow(
                        icon = VzIcons.Album,
                        label = "Usar capa automática",
                        onClick = { onRestoreLocalPlaylistCover(); onDismiss() },
                    )
                }
                MediaListSheetRow(
                    icon = VzIcons.DeleteFilled,
                    iconTint = Color(0xFFF87171),
                    label = "Excluir playlist",
                    onClick = { showDeleteConfirm = true },
                )
            }
        }
    }
}

@Composable
private fun MediaListSheetRow(
    icon: ImageVector?,
    label: String,
    subtitle: String? = null,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        } else {
            Spacer(Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
