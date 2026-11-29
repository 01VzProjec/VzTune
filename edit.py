#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-5b.py - VzTune: FASE 1 parte 2 - VzAuth, VzComments, VzSubscribe, Shorts, Canal
Roda DEPOIS do edit-5.py. Junto eles formam a FASE 1 completa.
Uso: python3 edit-5b.py --dry / python3 edit-5b.py
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def read(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print("ERRO: nao achei " + rel); sys.exit(1)
    return p, open(p, encoding="utf-8").read()

def write(p, rel, s):
    if DRY:
        print("DRY - nao gravei " + rel); return
    open(p, "w", encoding="utf-8", newline="\n").write(s)
    print("GRAVADO: " + rel)

def write_new(rel, content):
    p = os.path.join(ROOT, rel)
    if os.path.exists(p):
        old = open(p, encoding="utf-8").read()
        if old.strip() == content.strip():
            print("OK - ja existe, pulei: " + rel); return
        print("ATUALIZANDO: " + rel)
    if DRY:
        print("DRY - nao gravei " + rel); return
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", encoding="utf-8", newline="\n").write(content)
    print("GRAVADO: " + rel + " (novo)")

# ---- VzAuth.kt ----
VZ_AUTH = """package com.vztechcore.vztune.ui.components.text

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.ChevronRight

object VzAuth {
    private const val PREFS = "vztune_auth"
    private const val KEY_LOGGED = "is_logged_in"
    var isLoggedIn by mutableStateOf(false)
        private set
    val hasYouTubeAccount: Boolean get() = isLoggedIn
    fun init(context: Context) {
        isLoggedIn = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LOGGED, false)
    }
    fun simulateLogin(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOGGED, true).apply()
        isLoggedIn = true
    }
    fun logout(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOGGED, false).apply()
        isLoggedIn = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzAuthGateSheet(title: String = "Nao da pra interagir sem conta", message: String = "Pra curtir, responder ou se inscrever no YouTube, conecta tua conta do Google. Sem conta, tu so consegue ver e ouvir.", onDismiss: () -> Unit, onGoLogin: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).clickable { onGoLogin() }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ir para a pagina de login", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(">", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.width(4.dp))
                Icon(VzIcons.ChevronRight, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("Tu pode continuar usando o VzTune sem login, so sem curtir e comentar.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzLoginExplainerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("Conectar conta do Google", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text("Pra que serve?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Curtir videos, musicas e Shorts, curtir e responder comentarios, criar playlists no YouTube e se inscrever em canais no YouTube direto pelo VzTune.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(10.dp))
            Text("Como funciona?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Tu faz login no site do Google dentro do app, igual no navegador. A gente nao ve tua senha, so guarda os cookies da sessao pra mandar os likes. Se trocar a senha, vai pedir login de novo.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(10.dp))
            Text("Risco?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Usar cliente de terceiros vai contra os Termos do Google. Na pratica, curtir e criar playlist quase nunca da problema, mas conecta por tua conta e risco.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { VzAuth.simulateLogin(context); onDismiss() }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (VzAuth.isLoggedIn) "Ja conectado (modo teste)" else "Simular login p/ testar (FASE 1)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
            }
            if (VzAuth.isLoggedIn) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)).clickable { VzAuth.logout(context); onDismiss() }.padding(vertical = 12.dp)) {
                    Text("Sair da conta de teste", style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("FASE 2: esse botao vira WebView real do Google.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
        }
    }
}
"""
write_new("app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzAuth.kt", VZ_AUTH)

# ---- VzComments.kt ----
VZ_COMMENTS = """package com.vztechcore.vztune.ui.components.text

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
import androidx.compose.foundation.lazy.items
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

data class VzComment(val id: String, val avatarUrl: String?, val handle: String, val text: String, val timeLabel: String, val likeCount: Long, val replies: List<VzComment> = emptyList(), val isLiked: Boolean = false)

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
                    items(sorted, key = { it.id }) { comment ->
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
"""
write_new("app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzComments.kt", VZ_COMMENTS)

# ---- VzSubscribe.kt ----
VZ_SUB = """package com.vztechcore.vztune.ui.components.text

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
fun VzSubscribeButton(vzSubscribed: Boolean, ytSubscribed: Boolean, hasAccount: Boolean, onVzToggle: () -> Unit, onYtClick: () -> Unit, onNeedLogin: () -> Unit, modifier: Modifier = Modifier) {
    var showMenu by remember { mutableStateOf(false) }
    val any = vzSubscribed || ytSubscribed
    val label = if (any) "Inscrito" else "Inscreva-se"
    val bg = when {
        vzSubscribed && ytSubscribed -> Brush.horizontalGradient(listOf(Color.White, Color.White))
        vzSubscribed xor ytSubscribed -> Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0.12f)))
        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val textColor = if (vzSubscribed && ytSubscribed) Color.Black else Color.White
    Box(modifier.height(32.dp).clip(RoundedCornerShape(50)).background(bg).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(50)).clickable { showMenu = true }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (any) VzIcons.PersonCheck else VzIcons.PersonAdd, null, tint = textColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = textColor, fontWeight = FontWeight.Bold)
        }
    }
    if (showMenu) {
        ModalBottomSheet(onDismissRequest = { showMenu = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text("Inscrever-se", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).clickable { onVzToggle(); showMenu = false }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (vzSubscribed) "Inscrito no VzTune (tocar p/ sair)" else "Inscreva-se no VzTune", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (hasAccount) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.04f)).clickable { if (!hasAccount) { showMenu = false; onNeedLogin() } else { onYtClick(); showMenu = false } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ytSubscribed) "Inscrito no YouTube" else "Inscreva-se no YouTube", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = if (hasAccount) Color.White else Color.White.copy(alpha = 0.45f), modifier = Modifier.weight(1f))
                    if (!hasAccount) Text("Sem conta", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.45f))
                }
                Spacer(Modifier.height(8.dp))
                Text(if (vzSubscribed xor ytSubscribed) "Inscrito em so um app - botao fica com metade pintada." else "Escolhe onde quer se inscrever.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
fun VzLoadingDots() {
    var dots by remember { mutableStateOf(".") }
    LaunchedEffect(Unit) {
        var n = 1
        while (true) {
            dots = ".".repeat(n)
            delay(350)
            n = if (n >= 3) 1 else n + 1
        }
    }
    Text(dots, style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
}

@Composable
fun VzLoadMoreContent(isLoading: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isLoading) {
            Text("Buscando", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(2.dp))
            VzLoadingDots()
        } else {
            Text("Buscar mais", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Icon(VzIcons.Search, "Buscar mais", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
"""
write_new("app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzSubscribe.kt", VZ_SUB)

# ---- ShortsScreen.kt ----
S_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
sp, ss = read(S_REL)
orig = ss
if "VzCommentsSheet" not in ss:
    ss = ss.replace("import com.vztechcore.vztune.ui.components.text.openUrlInBrowser", "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser\nimport com.vztechcore.vztune.ui.components.text.VzAuth\nimport com.vztechcore.vztune.ui.components.text.VzAuthGateSheet\nimport com.vztechcore.vztune.ui.components.text.VzCommentsSheet\nimport com.vztechcore.vztune.ui.components.text.VzLoginExplainerSheet\nimport com.vztechcore.vztune.ui.components.text.VzSubscribeButton\nimport com.vztechcore.vztune.ui.components.text.sampleCommentsFor", 1)
    print("OK - ShortsScreen: imports")
if "var showComments" not in ss:
    ss = ss.replace("    var showMenu by remember { mutableStateOf(false) }", "    var showMenu by remember { mutableStateOf(false) }\n    var showComments by remember { mutableStateOf(false) }\n    var showLoginGate by remember { mutableStateOf(false) }\n    var showLoginExplainer by remember { mutableStateOf(false) }\n    var ytSubscribed by remember { mutableStateOf(false) }\n    var loginGateTitle by remember { mutableStateOf(\"Nao da pra interagir sem conta\") }", 1)
    print("OK - ShortsScreen: estados")
if "scrollToPage(state.index)" not in ss:
    ss = ss.replace("    LaunchedEffect(pagerState.settledPage) {", "    LaunchedEffect(state.index) {\n        if (pagerState.currentPage != state.index && state.index in state.items.indices) { pagerState.scrollToPage(state.index) }\n    }\n    LaunchedEffect(Unit) { if (state.items.isNotEmpty()) onPageSettled(state.index) }\n    LaunchedEffect(pagerState.settledPage) {", 1)
    print("OK - ShortsScreen: fix tela preta")
if "loginGateTitle = " not in ss:
    ss = ss.replace("                    onClick = onToggleFavorite,", "                    onClick = { if (!VzAuth.isLoggedIn) { loginGateTitle = \"Nao da pra curtir sem conta\"; showLoginGate = true } else onToggleFavorite() },", 1)
    print("OK - ShortsScreen: coracao pede login")
if 'Toast.makeText(context, "Coment' in ss:
    ss = ss.replace('                    Toast.makeText(context, "Comentários em breve ;)", Toast.LENGTH_SHORT).show()', '                    showComments = true', 1)
    print("OK - ShortsScreen: comentario abre sheet")
# Seguir -> Inscreva-se (troca texto, submenu completo vem no edit-6 p/ canal)
# Shorts tem quebra de linha: Text(\n text = if ... - usa regex
import re as _re
m_seg = _re.search(r'text = if \(state\.isFollowing\) "Seguindo" else "Seguir"', ss)
if m_seg:
    ss = ss[:m_seg.start()] + 'text = if (state.isFollowing) "Inscrito" else "Inscreva-se"' + ss[m_seg.end():]
    print("OK - ShortsScreen: Seguir -> Inscreva-se (texto)")
if "Tentar de novo" not in ss:
    anchor = "        if (state.isLoading) {"
    idx = ss.find(anchor)
    end = ss.find("\n        }", idx)
    if end != -1:
        insert = "\n        if (!state.isLoading && state.info == null && state.items.isNotEmpty()) {\n            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {\n                Text(\"Video nao carregou\", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)\n                Spacer(Modifier.height(8.dp))\n                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { onPageSettled(pagerState.settledPage) }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text(\"Tentar de novo\", color = Color.Black, fontWeight = FontWeight.Bold) }\n            }\n        }\n"
        ss = ss[:end+len("\n        }")] + insert + ss[end+len("\n        }"):]
        print("OK - ShortsScreen: retry tela preta")
if "VzCommentsSheet(" not in ss:
    if "    if (showMenu) {" in ss:
        sheets = "\n    if (showComments) {\n        VzCommentsSheet(videoId = currentTrack.id, commentCountLabel = state.info?.commentCount?.let { formatPlainCount(it) } ?: \"\", comments = sampleCommentsFor(currentTrack.id), onDismiss = { showComments = false }, onLikeClick = { if (!VzAuth.isLoggedIn) { loginGateTitle = \"Nao da pra curtir comentario sem conta\"; showLoginGate = true; showComments = false } })\n    }\n    if (showLoginGate) { VzAuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }\n    if (showLoginExplainer) { VzLoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }\n\n"
        ss = ss.replace("    if (showMenu) {", sheets + "    if (showMenu) {", 1)
        print("OK - ShortsScreen: sheets")
if ss != orig:
    write(sp, S_REL, ss)
else:
    print("OK - nada mudou em " + S_REL)

# ---- ArtistViewModel.kt - limita 200/100/100 ----
AVM_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistViewModel.kt"
ap, av = read(AVM_REL)
orig_av = av
if ".take(200)" not in av:
    av = av.replace("                            videos = channel.videos, videosMore = null,", "                            videos = channel.videos.take(200), videosMore = null, // edit-5: so 200 de primeira", 1)
    av = av.replace("                            shorts = channel.shorts, // Shorts do canal retornados pelo InnerTube", "                            shorts = channel.shorts.take(100), // edit-5: so 100 shorts", 1)
    av = av.replace("                            channelPlaylists = channel.playlists,", "                            channelPlaylists = channel.playlists.take(100), // edit-5: so 100 playlists", 1)
    print("OK - ArtistViewModel: limita")
if av != orig_av:
    write(ap, AVM_REL, av)
else:
    print("OK - nada mudou em ArtistViewModel")

# ---- ArtistScreen.kt - Inscreva-se + Buscar mais ----
AS_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"
asp, ast = read(AS_REL)
orig_ast = ast
if "VzLoadMoreContent" not in ast:
    m = re.search(r"import com\.vztechcore\.vztune\.ui\.components\.text\.[^\n]+\n", ast)
    if m:
        ast = ast[:m.end()] + "import com.vztechcore.vztune.ui.components.text.VzLoadMoreContent\n" + ast[m.end():]
        print("OK - ArtistScreen: import LoadMore")
if 'Text(text = if (state.isFollowing) "Seguindo" else "Seguir"' in ast:
    ast = ast.replace('Text(text = if (state.isFollowing) "Seguindo" else "Seguir"', 'Text(text = if (state.isFollowing) "Inscrito" else "Inscreva-se"', 1)
    print("OK - ArtistScreen: Seguir -> Inscreva-se")
if 'Text(text = if (state.isLoadingMoreChannelVideos) "Carregando..." else "Buscar mais"' in ast:
    ast = ast.replace('Text(text = if (state.isLoadingMoreChannelVideos) "Carregando..." else "Buscar mais", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)', 'VzLoadMoreContent(isLoading = state.isLoadingMoreChannelVideos)', 1)
    print("OK - ArtistScreen: Buscar mais videos lupa+dots")
if 'Text(text = if (state.isLoadingMoreChannelPlaylists) "Carregando..." else "Buscar mais"' in ast:
    ast = ast.replace('Text(text = if (state.isLoadingMoreChannelPlaylists) "Carregando..." else "Buscar mais", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)', 'VzLoadMoreContent(isLoading = state.isLoadingMoreChannelPlaylists)', 1)
    print("OK - ArtistScreen: Buscar mais playlists lupa+dots")
if ast != orig_ast:
    write(asp, AS_REL, ast)
else:
    print("OK - nada mudou em ArtistScreen")

print("")
print("=== FIM edit-5b.py - FASE 1 parte 2 ===")
print("Roda edit-5.py + edit-5b.py, testa, manda dump novo p/ edit-6.py (login real + comentarios reais + submenu Inscreva-se completo no canal).")
