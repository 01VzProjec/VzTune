/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.comments

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import coil.request.ImageRequest
import com.vztechcore.vztune.data.auth.AccountCacheStore
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.subscribe.VzSubscribeButton
import com.vztechcore.vztune.ui.components.text.VzDescriptionText

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.vztechcore.vztune.ui.components.feedback.VzLoading
import com.vztechcore.vztune.ui.theme.PlusJakartaSans
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import com.vztechcore.vztune.ui.icons.actions.SendAlt1
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.Sort
import com.vztechcore.vztune.ui.icons.actions.ThumbDownOutline
import com.vztechcore.vztune.ui.icons.actions.ThumbUpOutline

internal fun vzShortCount(n: Long?): String {
    if (n == null || n < 0L) return "—"
    val (unit, suffix) = when {
        n >= 1_000_000_000L -> 1_000_000_000L to "bi"
        n >= 1_000_000L -> 1_000_000L to "mi"
        n >= 1_000L -> 1_000L to "mil"
        else -> return n.toString()
    }
    val tenths = n / (unit / 10L) + if (n % (unit / 10L) >= unit / 20L) 1L else 0L
    if (tenths >= 10_000 && unit < 1_000_000_000L) return "1 " + if (suffix == "mil") "mi" else "bi"
    return "${tenths / 10}${if (tenths % 10 == 0L) "" else ",${tenths % 10}"} $suffix"
}

data class ShortAuthorProfile(
    val name: String?, val avatar: String?, val handle: String?,
    val subscribers: String?, val joined: String?,
)

internal data class ShortReplyBatch(val comments: List<VzComment>, val hasMore: Boolean)
data class ShortCommentSession(val avatarUrl: String? = null)
private val ReplyCyan = Color(0xFF72DBFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortsCommentsPanel(
    modifier: Modifier, videoId: String, total: String, comments: List<VzComment>,
    loading: Boolean, hasMore: Boolean, error: String?, onMore: () -> Unit, onRetry: () -> Unit,
    onClose: () -> Unit, onAccount: () -> Unit,
    loadReplies: (suspend (String, String, Int) -> ShortReplyBatch)?,
    newest: Boolean, onSort: (Boolean) -> Unit,
    session: ShortCommentSession?, onYouTubeSubscribe: (String) -> Unit,
    loadProfile: (suspend (String) -> ShortAuthorProfile?)?,
    isFollowing: ((String) -> kotlinx.coroutines.flow.Flow<Boolean>)?,
    onFollow: (String, String, String?) -> Unit,
    onOpenChannel: (String, String, String?) -> Unit,
    onPostComment: (String, String?) -> Unit = { _, _ -> },
    onLikeComment: (VzComment) -> Unit = {},
    commentPosting: Boolean = false,
    commentPostedSerial: Int = 0,
) {
    var author by remember(videoId) { mutableStateOf<VzComment?>(null) }
    var sortMenu by remember(videoId) { mutableStateOf(false) }
    val sorted = remember(comments, newest) { if (newest) comments else comments.sortedByDescending { it.likeCount } }
    val listState = key(videoId, newest) { rememberLazyListState() }
    val replyCache = remember(videoId) { mutableStateMapOf<String, ShortReplyBatch>() }
    val expanded = remember(videoId, newest) { mutableStateMapOf<String, Int>() }
    val requestMore by rememberUpdatedState(onMore)
    var composerOpen by remember(videoId) { mutableStateOf(false) }
    var composerText by rememberSaveable(videoId, VzAuth.accountRevision) { mutableStateOf("") }
    var replyTo by remember(videoId, VzAuth.accountRevision) { mutableStateOf<VzComment?>(null) }
    // FONTE DA VERDADE: VzAuth. O `session` nunca era passado pelo AppNavHost
    // (sempre null) -> o painel achava que estava deslogado mesmo com conta ligada,
    // e pedia pra conectar de novo em loop.
    val loggedIn = VzAuth.isLoggedIn
    val account by AccountRepo.account.collectAsState()
    val composerContext = androidx.compose.ui.platform.LocalContext.current
    val cachedAvatar = remember(loggedIn, VzAuth.accountRevision, account.channelId) {
        if (loggedIn) AccountCacheStore.load(composerContext).let {
            it.avatarUrl.takeIf { _ -> account.channelId == null || it.channelId == account.channelId }
        } else null
    }
    val avatar = listOf(VzAuth.channelAvatarUrl, account.avatarUrl, cachedAvatar).firstOrNull { !it.isNullOrBlank() }
    LaunchedEffect(loggedIn, VzAuth.accountRevision) {
        if (loggedIn && avatar == null) VzAuth.refreshAccountName(composerContext)
    }
    val ownName = VzAuth.channelName ?: "Sua conta"
    val focus = remember(videoId) { FocusRequester() }
    var seenPosted by remember(videoId) { mutableStateOf(commentPostedSerial) }
    LaunchedEffect(commentPostedSerial) {
        if (commentPostedSerial != 0 && seenPosted != commentPostedSerial) {
            seenPosted = commentPostedSerial
            composerText = ""
            replyTo = null
        }
    }
    LaunchedEffect(listState, hasMore, loading, error, sorted.size) {
        if (hasMore && !loading && error == null) {
            snapshotFlow {
                val layout = listState.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                last >= 0 && last >= layout.totalItemsCount - 2
            }.first { it }
            requestMore()
        }
    }
    BackHandler(author == null, onBack = onClose)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = Color(0xFF121829), contentColor = Color.White) {
        Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Comentários", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (total.isNotBlank()) Text(total, style = MaterialTheme.typography.labelLarge)
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(VzIcons.Sort, "Ordenar comentários") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        DropdownMenuItem(text = { Text(if (!newest) "Mais curtidos ✓" else "Mais curtidos") },
                            onClick = { sortMenu = false; onSort(false) })
                        DropdownMenuItem(text = { Text(if (newest) "Mais recentes ✓" else "Mais recentes") },
                            onClick = { sortMenu = false; onSort(true) })
                    }
                }
                IconButton(onClick = onClose) { Icon(VzIcons.Close, "Fechar comentários") }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                if (sorted.isEmpty()) item {
                    when {
                        loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { VzLoading(Modifier.size(104.dp)) }
                        error != null -> Column { Text(error, Modifier.padding(horizontal = 16.dp)); TextButton(onClick = onRetry) { Text("Tentar novamente") } }
                        else -> Text("Nenhum comentário disponível.", Modifier.padding(16.dp))
                    }
                }
                items(sorted.distinctBy { it.id }, key = { "comment:${it.id}" }) { comment ->
                    ShortThread(videoId, comment, expanded[comment.id] ?: 0, { expanded[comment.id] = it },
                        replyCache[comment.id], { replyCache[comment.id] = it }, loadReplies,
                        { author = it }, onAccount, onLikeComment,
                        { replyTo = it; composerOpen = true }, loggedIn)
                }
                if (sorted.isNotEmpty() && loading) item("loading") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { VzLoading(Modifier.size(104.dp)) }
                }
                if (sorted.isNotEmpty() && error != null) item("retry") {
                    TextButton(onClick = onRetry) { Text("Tentar carregar mais comentários") }
                }
            }
            // Composer DENTRO do app: sem login -> login gate; logado -> digita e envia.
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                if (replyTo != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Respondendo a ${replyTo!!.handle}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = ReplyCyan)
                        TextButton(onClick = { replyTo = null }) { Text("Cancelar resposta", color = Color.White.copy(alpha = 0.7f)) }
                    }
                }
                val keyboard = LocalSoftwareKeyboardController.current
                LaunchedEffect(composerOpen, replyTo?.id, loggedIn) {
                    if (composerOpen && loggedIn) {
                        focus.requestFocus()
                        keyboard?.show()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loggedIn) {
                        ShortCommentAvatar(avatar, ownName, 34.dp, null, crossfade = true)
                        Spacer(Modifier.width(8.dp))
                    }
                    ShortCommentComposer(
                        modifier = Modifier.weight(1f), value = composerText,
                        onValueChange = { composerText = it }, loggedIn = loggedIn,
                        placeholder = if (replyTo != null) "Responda…" else "Adicione um comentário…",
                        posting = commentPosting, focus = focus, onAccount = onAccount,
                        onSend = { if (!commentPosting && composerText.isNotBlank()) onPostComment(composerText.trim(), replyTo?.id) },
                    )
                }
            }
        }
    }
    author?.let { comment ->
        val channelId = comment.channelId
        var profile by remember(comment.id) { mutableStateOf<ShortAuthorProfile?>(null) }
        LaunchedEffect(channelId, loadProfile) {
            if (channelId != null && loadProfile != null) profile = loadProfile(channelId)
        }
        val followingFlow = remember(channelId, isFollowing) { channelId?.let { isFollowing?.invoke(it) } }
        val following = followingFlow?.collectAsState(initial = false)?.value ?: false
        val name = profile?.name ?: comment.handle
        val avatar = profile?.avatar ?: comment.avatarUrl
        val handle = profile?.handle ?: comment.handle.takeIf { it.startsWith('@') }
        val meta = listOfNotNull(profile?.joined, profile?.subscribers).joinToString(" • ")
        val open = { if (channelId != null) onOpenChannel(channelId, name, avatar) }
        ModalBottomSheet(onDismissRequest = { author = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF1E2740), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShortCommentAvatar(avatar, name, 56.dp, open.takeIf { channelId != null })
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, fontWeight = FontWeight.Bold)
                        if (handle != null && handle != name) Text(handle, style = MaterialTheme.typography.bodySmall)
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { author = null }) { Icon(VzIcons.Close, "Fechar perfil") }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (channelId != null) VzSubscribeButton(
                        vzSubscribed = following, ytSubscribed = VzAuth.isSubscribed(channelId), hasAccount = loggedIn,
                        onVzToggle = { onFollow(channelId, name, avatar) },
                        onYtClick = { onYouTubeSubscribe(channelId) }, onNeedLogin = { author = null; onAccount() },
                    )
                    TextButton(onClick = open, enabled = channelId != null, shape = RoundedCornerShape(30.dp),
                        colors = ButtonDefaults.textButtonColors(containerColor = Color.White.copy(alpha = 0.13f), contentColor = Color.White)) {
                        Text("Ver canal")
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ShortThread(
    videoId: String, comment: VzComment, limit: Int, onLimit: (Int) -> Unit,
    cached: ShortReplyBatch?, onCached: (ShortReplyBatch) -> Unit,
    load: (suspend (String, String, Int) -> ShortReplyBatch)?,
    onAuthor: (VzComment) -> Unit, onAccount: () -> Unit,
    onLikeComment: (VzComment) -> Unit = {}, onReply: (VzComment) -> Unit = {},
    loggedIn: Boolean = false,
) {
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var fetching by remember { mutableStateOf(false) }
    val expanded = limit > 0
    val needsFetch = expanded && load != null && comment.hasReplies &&
        (cached == null || cached.hasMore && cached.comments.size < limit)
    LaunchedEffect(limit, attempt, videoId, comment.id) {
        if (needsFetch && load != null) {
            fetching = true
            failed = false
            try {
                onCached(load(videoId, comment.id, limit))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally { fetching = false }
        }
    }
    val replies = remember(comment.replies, cached) {
        (comment.replies + cached?.comments.orEmpty()).distinctBy { it.id }.filterNot { it.id == comment.id }
    }
    val rows = remember(replies, limit) { replyRows(comment.id, replies, limit) }
    val count = comment.replyCount.takeIf { it > 0 }
    Column {
        Box(Modifier.fillMaxWidth().drawBehind {
            if (rows.isNotEmpty()) drawLine(Color.White.copy(alpha = .28f),
                Offset(30.dp.toPx(), 41.dp.toPx()), Offset(30.dp.toPx(), size.height), 1.dp.toPx())
        }) { ShortCommentLine(comment, onAuthor, onAccount, onLikeComment, onReply, loggedIn) }
        if (!expanded && (count != null || comment.hasReplies || replies.isNotEmpty())) {
            TextButton(modifier = Modifier.padding(start = 46.dp), onClick = { failed = false; onLimit(5) }) {
                Text(when {
                    count == 1 -> "1 resposta"
                    count != null -> "${vzShortCount(count.toLong())} respostas"
                    else -> "Ver respostas"
                }, color = ReplyCyan, fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold)
            }
        }
        if (expanded) {
            rows.forEach { row -> key(row.comment.id) {
                Box(Modifier.fillMaxWidth().drawBehind {
                    val stroke = 1.dp.toPx()
                    val tint = Color.White.copy(alpha = .28f)
                    val center = 24.dp.toPx()
                    fun x(depth: Int) = (30 + depth * 34).dp.toPx()
                    row.through.forEach { depth ->
                        drawLine(tint, Offset(x(depth), 0f), Offset(x(depth), size.height), stroke)
                    }
                    val from = x(row.parentDepth)
                    val end = (14 + row.depth * 34 - 3).dp.toPx()
                    if (end > from) {
                        val start = center - 13.dp.toPx()
                        val curve = Path().apply {
                            moveTo(from, 0f)
                            lineTo(from, start)
                            cubicTo(from, center - 4.dp.toPx(), end - 4.dp.toPx(), center, end, center)
                        }
                        drawPath(curve, tint, style = Stroke(stroke))
                    }
                    if (row.hasChildren && row.depth < 3) drawLine(tint,
                        Offset(x(row.depth), 41.dp.toPx()), Offset(x(row.depth), size.height), stroke)
                }.padding(start = (row.depth * 34).dp)) { ShortCommentLine(row.comment, onAuthor, onAccount, onLikeComment, onReply, loggedIn) }
            } }
            if (fetching) VzLoading(Modifier.padding(start = 46.dp).size(86.dp))
            else if (!failed && rows.isEmpty()) Text("Nenhuma resposta disponível.", Modifier.padding(start = 46.dp))
            Row(Modifier.fillMaxWidth().padding(start = 42.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (failed) TextButton(onClick = { failed = false; attempt++ }) { Text("Tentar novamente", color = ReplyCyan) }
                else if (!fetching && (hasExtraReplies(replies, limit) || cached?.hasMore == true)) {
                    TextButton(onClick = { onLimit(limit + 15) }) { Text("Mostrar mais", color = ReplyCyan, fontFamily = PlusJakartaSans) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onLimit(0) }) { Text("Ocultar", color = ReplyCyan, fontFamily = PlusJakartaSans) }
            }
        }
    }
}

private fun hasExtraReplies(input: List<VzComment>, limit: Int) = replyRows("", input, limit + 1).size > limit

private data class ShortReplyRow(val comment: VzComment, val depth: Int, val parentDepth: Int,
    val through: List<Int>, val hasChildren: Boolean)

private fun replyRows(root: String, input: List<VzComment>, limit: Int): List<ShortReplyRow> {
    if (limit <= 0) return emptyList()
    val nodes = linkedMapOf<String, VzComment>()
    fun addNode(c: VzComment, parent: String?) {
        if (c.id == root || c.id in nodes) return
        nodes[c.id] = c.copy(parentId = c.parentId ?: parent)
        c.replies.forEach { addNode(it, c.id) }
    }
    input.forEach { addNode(it, null) }
    val children = nodes.values.groupBy { it.parentId?.takeIf(nodes::containsKey) ?: root }
    val order = mutableListOf<Triple<VzComment, String, Int>>()
    val visited = mutableSetOf<String>()
    fun walk(c: VzComment, parent: String, depth: Int) {
        if (order.size == limit || !visited.add(c.id)) return
        order.add(Triple(c, parent, depth))
        children[c.id].orEmpty().forEach { walk(it, c.id, depth + 1) }
    }
    children[root].orEmpty().forEach { walk(it, root, 1) }
    nodes.values.forEach { walk(it, root, 1) }
    val lastChild = order.mapIndexed { i, item -> item.second to i }.toMap()
    val activeRails = mutableSetOf<String>()
    if (root in lastChild) activeRails.add(root)
    val depthById = order.associate { it.first.id to it.third.coerceAtMost(3) }
    return order.mapIndexed { i, (comment, parent, depth) ->
        val parentDepth = (depthById[parent] ?: 0).coerceAtMost(2)
        activeRails.removeAll { (lastChild[it] ?: -1) <= i }
        val through = activeRails.map { (depthById[it] ?: 0).coerceAtMost(2) }.distinct()
        if (comment.id in lastChild) activeRails.add(comment.id)
        ShortReplyRow(comment, depth.coerceAtMost(3), parentDepth, through, comment.id in lastChild)
    }
}

@Composable
private fun ShortCommentComposer(
    modifier: Modifier, value: String, onValueChange: (String) -> Unit, loggedIn: Boolean,
    placeholder: String, posting: Boolean, focus: FocusRequester, onAccount: () -> Unit,
    onSend: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val showSend = loggedIn && focused
    val alphaAnimatedVisibility by animateFloatAsState(if (showSend) 1f else 0f, label = "commentSendAlpha")
    val canSend = value.isNotBlank() && !posting
    val shape = RoundedCornerShape(24.dp)
    Surface(modifier.height(48.dp), shape = shape, color = Color.White.copy(alpha = 0.09f)) {
        Row(
            Modifier.fillMaxSize().clickable(role = Role.Button) {
                if (loggedIn) { focus.requestFocus(); keyboard?.show() } else onAccount()
            }.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = if (loggedIn) value else "", onValueChange = onValueChange,
                modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused },
                enabled = loggedIn, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                decorationBox = { input ->
                    Box {
                        if (value.isEmpty() || !loggedIn) Text(placeholder, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
                        input()
                    }
                },
            )
            Box(Modifier.size(40.dp).alpha(alphaAnimatedVisibility), contentAlignment = Alignment.Center) {
                if (showSend || alphaAnimatedVisibility > 0f) {
                    IconButton(onClick = onSend, enabled = showSend && canSend, modifier = Modifier.fillMaxSize()) {
                        if (posting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(VzIcons.SendAlt1, "Enviar comentário", tint = if (canSend) ReplyCyan else Color.White.copy(alpha = 0.38f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortCommentAvatar(avatar: String?, name: String, size: Dp, click: (() -> Unit)?) = ShortCommentAvatar(avatar, name, size, click, crossfade = false)

@Composable
private fun ShortCommentAvatar(avatar: String?, name: String, size: Dp, click: (() -> Unit)?, crossfade: Boolean) {
    val modifier = Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
    Box(if (click != null) modifier.clickable(role = Role.Button, onClickLabel = "Ver perfil", onClick = click) else modifier,
        contentAlignment = Alignment.Center) {
        if (!avatar.isNullOrBlank()) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val model = remember(avatar, context, crossfade) { ImageRequest.Builder(context).data(avatar).crossfade(crossfade).build() }
            AsyncImage(model, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        else Text(name.trimStart('@').take(2).uppercase())
    }
}

@Composable
private fun ShortCommentLine(comment: VzComment, onAuthor: (VzComment) -> Unit, onAccount: () -> Unit,
    onLikeComment: (VzComment) -> Unit = {}, onReply: (VzComment) -> Unit = {},
    loggedIn: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
        ShortCommentAvatar(comment.avatarUrl, comment.handle, 32.dp) { onAuthor(comment) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(comment.handle, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.65f))
            if (comment.timeLabel.isNotBlank()) Text(comment.timeLabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
            ShortExpandableText(comment.text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (loggedIn) onLikeComment(comment) else onAccount() }, modifier = Modifier.size(36.dp)) {
                    Icon(VzIcons.ThumbUpOutline, "Curtir comentário", Modifier.size(18.dp),
                        tint = if (comment.isLiked) ReplyCyan else Color.White)
                }
                if (comment.likeCount > 0) Text(vzShortCount(comment.likeCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (comment.isLiked) ReplyCyan else Color.White)
                // Descurtir = remover a curtida (o YouTube nao tem "nao gostei" em comentario).
                IconButton(onClick = { if (!loggedIn) onAccount() else if (comment.isLiked) onLikeComment(comment) }, modifier = Modifier.size(36.dp)) { Icon(VzIcons.ThumbDownOutline, "Não gostei", Modifier.size(18.dp)) }
                Text("Responder", Modifier.clickable(role = Role.Button, onClick = { if (loggedIn) onReply(comment) else onAccount() }).padding(horizontal = 4.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ShortExpandableText(text: String) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val preview = remember(text, width, style, measurer) {
            val constraints = Constraints(maxWidth = width)
            fun layout(value: String) = measurer.measure(AnnotatedString(value), style = style, maxLines = 6, constraints = constraints)
            val original = layout(text)
            if (!original.didOverflowHeight || original.lineCount < 6) null else {
                val suffix = "… Ver tudo"
                var end = original.getLineEnd(5, visibleEnd = true).coerceAtMost(text.length)
                while (end > 0 && layout(text.take(end).trimEnd() + suffix).hasVisualOverflow) end--
                if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
                text.take(end).trimEnd() + suffix
            }
        }
        if (expanded) Column {
            VzDescriptionText(text = text, style = style, color = Color.White)
            TextButton(onClick = { expanded = false }) { Text("Ver menos") }
        } else if (preview != null) {
            val display = buildAnnotatedString {
                append(preview.dropLast("Ver tudo".length))
                pushStyle(SpanStyle(color = Color(0xFF9BC9FF)))
                append("Ver tudo")
                pop()
            }
            Text(display, Modifier.clickable(role = Role.Button, onClickLabel = "Ver comentário inteiro") { expanded = true }, style = style, maxLines = 6)
        } else VzDescriptionText(text = text, style = style, color = Color.White)
    }
}
