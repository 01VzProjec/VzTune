/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.vztechcore.vztune.ui.components.comments

import com.vztechcore.vztune.ui.components.text.VzDescriptionText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.Sort
import com.vztechcore.vztune.ui.icons.actions.ThumbDownOutline
import com.vztechcore.vztune.ui.icons.actions.ThumbUpOutline

data class VzComment(val id: String, val avatarUrl: String?, val handle: String, val text: String, val timeLabel: String, val likeCount: Long, val replies: List<VzComment> = emptyList(), val isLiked: Boolean = false, val replyCount: Int = replies.size,
    val channelId: String? = null, val parentId: String? = null,
    val hasReplies: Boolean = replyCount > 0,
)

// APENAS FALLBACK - comentarios reais agora vem de YouTubeRepository.getVideoComments via NewPipe. Mantido pra nao quebrar preview / teste.
fun sampleCommentsFor(videoId: String): List<VzComment> {
    return listOf(
        VzComment("c1", null, "@jazzghost", "Esse Short ficou muito bom! Quem mais veio pelo VzTune? https://youtube.com", "ha 2 horas", 128, replies = listOf(
            VzComment("c1r1", null, "@athos", "Eu vim! Muito bom mesmo", "ha 1 hora", 12),
            VzComment("c1r2", null, "@vtzin", "Valeu! Tamo junto", "ha 50 min", 8)
        )),
        VzComment("c2", null, "@maria", "Alguem sabe o nome da musica? Me chama no whats (11) 99999-9999", "ha 5 horas", 45),
        VzComment("c3", null, "@pedro", "Primeiro! #vztune #shorts", "ontem", 9)
    )
}

enum class VzCommentSort { RECENT, TOP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzCommentsSheet(videoId: String, commentCountLabel: String, comments: List<VzComment>, isLoading: Boolean, hasMore: Boolean, onLoadMore: () -> Unit, commentsError: String?, onRetryComments: () -> Unit, onDismiss: () -> Unit, onLikeClick: (VzComment) -> Unit, panelHeight: Dp = Dp.Unspecified, onReplies: (suspend (String, String) -> List<VzComment>)? = null) {
    var sort by remember { mutableStateOf(VzCommentSort.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var openRepliesFor by remember(videoId) { mutableStateOf<VzComment?>(null) }
    val sorted = remember(comments, sort) { when (sort) { VzCommentSort.RECENT -> comments; VzCommentSort.TOP -> comments.sortedByDescending { it.likeCount } } }
    // VzTune Patch 004
    val panelModifier = if (panelHeight != Dp.Unspecified) Modifier.height(panelHeight) else Modifier
    ModalBottomSheet(modifier = panelModifier, scrimColor = Color.Transparent, onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        if (openRepliesFor != null) {
            val parent = openRepliesFor!!
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("<", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.clickable { openRepliesFor = null }.padding(8.dp))
                    Text("Respostas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(VzIcons.Close, "Fechar", tint = Color.White) }
                }
                Spacer(Modifier.height(8.dp))
                var replies by remember(videoId, parent.id) { mutableStateOf(parent.replies) }
                var loading by remember(videoId, parent.id) { mutableStateOf(onReplies != null) }
                var failed by remember(videoId, parent.id) { mutableStateOf(false) }
                var attempt by remember(videoId, parent.id) { mutableStateOf(0) }
                LaunchedEffect(videoId, parent.id, attempt) {
                    val load = onReplies ?: return@LaunchedEffect
                    loading = true
                    failed = false
                    try {
                        replies = (parent.replies + load(videoId, parent.id)).distinctBy { it.id }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        loading = false
                    }
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    item { VzCommentRow(comment = parent, indent = 0, onLikeClick = onLikeClick) }
                    itemsIndexed(replies) { _, reply -> VzCommentRow(comment = reply, indent = 1, onLikeClick = onLikeClick) }
                    if (loading) item { Text("Carregando respostas…", Modifier.padding(16.dp)) }
                    else if (failed) item { androidx.compose.material3.TextButton(onClick = { attempt++ }) { Text("Tentar carregar respostas novamente") } }
                    else if (replies.isEmpty()) item { Text("Nenhuma resposta disponível.", Modifier.padding(16.dp)) }
                }
            }
            return@ModalBottomSheet
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Comentários", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (commentCountLabel.isNotBlank()) {
                    Text(commentCountLabel, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                }
                Spacer(Modifier.width(8.dp))
                Box {
                    IconButton(onClick = { showSortMenu = !showSortMenu }) { Icon(VzIcons.Sort, "Ordenar", tint = Color.White) }
                    if (showSortMenu) {
                        Column(Modifier.background(Color(0xFF1E2740)).padding(8.dp)) {
                            Text("Mais recentes", color = if (sort == VzCommentSort.RECENT) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (sort == VzCommentSort.RECENT) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { sort = VzCommentSort.RECENT; showSortMenu = false }.padding(8.dp))
                            Text("Mais famosos", color = if (sort == VzCommentSort.TOP) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (sort == VzCommentSort.TOP) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { sort = VzCommentSort.TOP; showSortMenu = false }.padding(8.dp))
                        }
                    }
                }
                IconButton(onClick = onDismiss) { Icon(VzIcons.Close, "Fechar", tint = Color.White) }
            }
            if (commentsError != null && sorted.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(commentsError, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.clip(CircleShape).background(Color.White).clickable { onRetryComments() }.padding(horizontal = 16.dp, vertical = 8.dp)) { Text("Tentar de novo", color = Color.Black, fontWeight = FontWeight.Bold) }
                }
            } else if (sorted.isEmpty() && isLoading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            } else if (sorted.isEmpty()) {
                Text("Nenhum comentário disponível.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(16.dp))
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    itemsIndexed(sorted, key = { idx, c -> c.id + "#" + idx }) { _, comment ->
                        VzCommentRow(comment = comment, indent = 0, onLikeClick = onLikeClick)
                        if (comment.replyCount > 0 || comment.replies.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp)) {
                                Box(Modifier.width(2.dp).height(24.dp).background(Color.White.copy(alpha = 0.25f)))
                                Spacer(Modifier.width(8.dp))
                                Text("Ver respostas", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { openRepliesFor = comment }.padding(vertical = 4.dp))
                            }
                        }
                    }
                    if (hasMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(enabled = !isLoading, onClick = onLoadMore).padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(if (isLoading) "Carregando..." else "Carregar mais comentários", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzCommentsSheet(videoId: String, commentCountLabel: String, comments: List<VzComment>, onDismiss: () -> Unit, onLikeClick: (VzComment) -> Unit) {
    var sort by remember { mutableStateOf(VzCommentSort.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var openRepliesFor by remember { mutableStateOf<VzComment?>(null) }
    val sorted = remember(comments, sort) { when (sort) { VzCommentSort.RECENT -> comments; VzCommentSort.TOP -> comments.sortedByDescending { it.likeCount } } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        if (openRepliesFor != null) {
            val parent = openRepliesFor!!
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("<", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.clickable { openRepliesFor = null }.padding(8.dp))
                    Text("Respostas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(VzIcons.Close, "Fechar", tint = Color.White) }
                }
                Spacer(Modifier.height(8.dp))
                VzCommentRow(comment = parent, indent = 0, onLikeClick = onLikeClick)
                Spacer(Modifier.height(12.dp))
                parent.replies.forEach { reply -> VzCommentRow(comment = reply, indent = 1, onLikeClick = onLikeClick) }
            }
            return@ModalBottomSheet
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Comentarios", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(commentCountLabel, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.width(8.dp))
                Box {
                    IconButton(onClick = { showSortMenu = !showSortMenu }) { Icon(VzIcons.Sort, "Ordenar", tint = Color.White) }
                    if (showSortMenu) {
                        Column(Modifier.background(Color(0xFF1E2740)).padding(8.dp)) {
                            Text("Mais recentes", color = if (sort == VzCommentSort.RECENT) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (sort == VzCommentSort.RECENT) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { sort = VzCommentSort.RECENT; showSortMenu = false }.padding(8.dp))
                            Text("Mais famosos", color = if (sort == VzCommentSort.TOP) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = if (sort == VzCommentSort.TOP) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { sort = VzCommentSort.TOP; showSortMenu = false }.padding(8.dp))
                        }
                    }
                }
                IconButton(onClick = onDismiss) { Icon(VzIcons.Close, "Fechar", tint = Color.White) }
            }
            if (sorted.isEmpty()) {
                Text("Nenhum comentario ainda. Seja o primeiro!", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(16.dp))
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    itemsIndexed(sorted, key = { idx, c -> c.id + "#" + idx }) { _, comment ->
                        VzCommentRow(comment = comment, indent = 0, onLikeClick = onLikeClick)
                        if (comment.replies.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp)) {
                                Box(Modifier.width(2.dp).height(24.dp).background(Color.White.copy(alpha = 0.25f)))
                                Spacer(Modifier.width(8.dp))
                                Text("${comment.replies.size} Respostas >", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { openRepliesFor = comment }.padding(vertical = 4.dp))
                            }
                            VzCommentRow(comment = comment.replies.first(), indent = 1, onLikeClick = onLikeClick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VzCommentRow(comment: VzComment, indent: Int, onLikeClick: (VzComment) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = (16 + indent * 24).dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
            if (!comment.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = comment.avatarUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(comment.handle.take(2).uppercase(), style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.align(Alignment.Center))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(comment.handle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
            Spacer(Modifier.height(2.dp))
            VzDescriptionText(text = comment.text, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(VzIcons.ThumbUpOutline, "Curtir comentario", tint = if (comment.isLiked) Color(0xFF5AB0FF) else Color(0xFFE3E3E3), modifier = Modifier.size(20.dp).clickable { onLikeClick(comment) })
                Spacer(Modifier.width(4.dp))
                Text(if (comment.likeCount > 0) comment.likeCount.toString() else "", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.width(12.dp))
                Icon(VzIcons.ThumbDownOutline, "Desgostei", tint = Color(0xFFE3E3E3), modifier = Modifier.size(20.dp).clickable { onLikeClick(comment) })
                Spacer(Modifier.width(12.dp))
                Text(comment.timeLabel, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f))
            }
        }
    }
}
