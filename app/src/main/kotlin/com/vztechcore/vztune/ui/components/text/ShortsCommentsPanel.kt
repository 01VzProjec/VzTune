package com.vztechcore.vztune.ui.components.text

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalDensity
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortsCommentsPanel(
    modifier: Modifier, videoId: String, total: String, comments: List<VzComment>,
    loading: Boolean, hasMore: Boolean, error: String?, onMore: () -> Unit, onRetry: () -> Unit,
    onClose: () -> Unit, onAccount: () -> Unit,
    loadReplies: (suspend (String, String) -> List<VzComment>)?,
    loadProfile: (suspend (String) -> ShortAuthorProfile?)?,
    isFollowing: ((String) -> kotlinx.coroutines.flow.Flow<Boolean>)?,
    onFollow: (String, String, String?) -> Unit,
    onOpenChannel: (String, String, String?) -> Unit,
) {
    var author by remember(videoId) { mutableStateOf<VzComment?>(null) }
    var sortedByLikes by remember(videoId) { mutableStateOf(false) }
    val sorted = remember(comments, sortedByLikes) { if (sortedByLikes) comments.sortedByDescending { it.likeCount } else comments }
    val replyCache = remember(videoId) { mutableStateMapOf<String, List<VzComment>>() }
    val expanded = remember(videoId) { mutableStateMapOf<String, Boolean>() }
    BackHandler(author == null, onBack = onClose)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Comentários", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (total.isNotBlank()) Text(total, style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { sortedByLikes = !sortedByLikes }) {
                    Icon(VzIcons.Sort, if (sortedByLikes) "Ordem original" else "Ordenar por curtidas")
                }
                IconButton(onClick = onClose) { Icon(VzIcons.Close, "Fechar comentários") }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (sorted.isEmpty()) item {
                    when {
                        loading -> CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                        error != null -> TextButton(onClick = onRetry) { Text("Tentar carregar comentários novamente") }
                        else -> Text("Nenhum comentário disponível.", Modifier.padding(16.dp))
                    }
                }
                items(sorted.distinctBy { it.id }, key = { "comment:${it.id}" }) { comment ->
                    ShortThread(videoId, comment, expanded[comment.id] == true, { expanded[comment.id] = it },
                        replyCache[comment.id], { replyCache[comment.id] = it }, loadReplies,
                        { author = it }, onAccount)
                }
                if (hasMore) item {
                    TextButton(onClick = onMore, enabled = !loading) {
                        Text(if (loading) "Carregando…" else "Carregar mais comentários")
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().padding(12.dp).clickable(role = Role.Button, onClick = onAccount),
                shape = RoundedCornerShape(24.dp), color = Color.White.copy(alpha = 0.09f)) {
                Text("Adicione um comentário…", Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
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
                    if (channelId != null) FilledTonalButton(onClick = { onFollow(channelId, name, avatar) }) {
                        Text(if (following) "Inscrito no VzTune" else "Inscrever-se no VzTune")
                    }
                    TextButton(onClick = open, enabled = channelId != null) { Text("Ver canal") }
                }
            }
        }
    }
}

@Composable
private fun ShortThread(
    videoId: String, comment: VzComment, expanded: Boolean, onExpand: (Boolean) -> Unit,
    cached: List<VzComment>?, onCached: (List<VzComment>) -> Unit,
    load: (suspend (String, String) -> List<VzComment>)?,
    onAuthor: (VzComment) -> Unit, onAccount: () -> Unit,
) {
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(expanded, attempt, videoId, comment.id) {
        if (expanded && cached == null && load != null && comment.hasReplies) {
            failed = false
            try {
                onCached(load(videoId, comment.id))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    val replies = remember(comment.replies, cached) { (comment.replies + cached.orEmpty()).distinctBy { it.id }.filterNot { it.id == comment.id } }
    val count = comment.replyCount.takeIf { it > 0 }
    Column {
        ShortCommentLine(comment, onAuthor, onAccount)
        if (count != null || comment.hasReplies || replies.isNotEmpty()) {
            TextButton(modifier = Modifier.padding(start = 46.dp), onClick = { failed = false; onExpand(!expanded) }) {
                Text(when {
                    expanded -> "Ocultar respostas"
                    count == 1 -> "1 resposta"
                    count != null -> "${vzShortCount(count.toLong())} respostas"
                    else -> "Ver respostas"
                })
            }
        }
        if (expanded) {
            val ordered = remember(replies) { orderShortReplies(replies) }
            ordered.forEach { (reply, depth) ->
                key(reply.id) {
                    Box(Modifier.padding(start = (30 + depth * 14).dp).drawBehind {
                        val x = 1.dp.toPx()
                        val y = 23.dp.toPx()
                        val color = Color.White.copy(alpha = 0.25f)
                        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = x)
                        drawLine(color, Offset(x, y), Offset(13.dp.toPx(), y), strokeWidth = x)
                    }) { ShortCommentLine(reply, onAuthor, onAccount) }

                }
            }
            if (cached == null && load != null && comment.hasReplies) {
                if (failed) TextButton(onClick = { attempt++ }, modifier = Modifier.padding(start = 44.dp)) { Text("Tentar carregar respostas novamente") }
                else Text("Carregando respostas…", Modifier.padding(start = 50.dp, bottom = 8.dp))
            } else if (replies.isEmpty()) Text("Nenhuma resposta disponível.", Modifier.padding(start = 50.dp, bottom = 8.dp))
        }
    }
}

private fun orderShortReplies(input: List<VzComment>): List<Pair<VzComment, Int>> {
    val nodes = linkedMapOf<String, VzComment>()
    fun rememberNode(c: VzComment, parent: String?) {
        if (c.id in nodes) return
        nodes[c.id] = c.copy(parentId = c.parentId ?: parent)
        c.replies.forEach { rememberNode(it, c.id) }
    }
    input.forEach { rememberNode(it, null) }
    val byParent = nodes.values.groupBy { it.parentId }
    val visited = mutableSetOf<String>()
    return buildList {
        fun walk(c: VzComment, depth: Int) {
            if (!visited.add(c.id)) return
            add(c to depth.coerceAtMost(3))
            byParent[c.id].orEmpty().forEach { walk(it, depth + 1) }
        }
        nodes.values.filter { it.parentId !in nodes.keys }.forEach { walk(it, 0) }
        nodes.values.forEach { walk(it, 0) }
    }
}

@Composable
private fun ShortCommentAvatar(avatar: String?, name: String, size: Dp, click: (() -> Unit)?) {
    val modifier = Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
    Box(if (click != null) modifier.clickable(role = Role.Button, onClickLabel = "Ver perfil", onClick = click) else modifier,
        contentAlignment = Alignment.Center) {
        if (!avatar.isNullOrBlank()) AsyncImage(avatar, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.trimStart('@').take(2).uppercase())
    }
}

@Composable
private fun ShortCommentLine(comment: VzComment, onAuthor: (VzComment) -> Unit, onAccount: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
        ShortCommentAvatar(comment.avatarUrl, comment.handle, 32.dp) { onAuthor(comment) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(comment.handle, style = MaterialTheme.typography.labelLarge)
            if (comment.timeLabel.isNotBlank()) Text(comment.timeLabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
            ShortExpandableText(comment.text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onAccount, modifier = Modifier.size(36.dp)) { Icon(VzIcons.ThumbUpOutline, "Curtir comentário", Modifier.size(18.dp)) }
                if (comment.likeCount > 0) Text(vzShortCount(comment.likeCount), style = MaterialTheme.typography.labelSmall)
                IconButton(onClick = onAccount, modifier = Modifier.size(36.dp)) { Icon(VzIcons.ThumbDownOutline, "Não gostei", Modifier.size(18.dp)) }
                Text("Responder", Modifier.clickable(role = Role.Button, onClick = onAccount).padding(horizontal = 4.dp, vertical = 10.dp),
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
