#!/usr/bin/env python3
# VzTune Testing: patch por trechos, com previa e backup.
import argparse
import difflib
from pathlib import Path
import re
import tempfile
import os

BASE=Path('app/src/main/kotlin/com/vztechcore/vztune/ui')
HOME=Path('/storage/emulated/0/VzTune_insurance')

def change(s,a,b):
    if s.count(a)!=1: raise ValueError('Trecho inesperado: '+a.strip().splitlines()[0])
    return s.replace(a,b,1)

def block(s,a,b,new):
    i=s.index(a); j=s.index(b,i+len(a)); return change(s,s[i:j],new)

def panel(s):
    if 'VzIcons.SendAlt1' in s: return s
    s=change(s,'import androidx.compose.ui.platform.LocalDensity','''import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import com.vztechcore.vztune.ui.icons.actions.SendAlt1''')
    s=change(s,'Column(Modifier.fillMaxSize().navigationBarsPadding())','Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding())')
    s=change(s,'    commentPosting: Boolean = false,','    commentPosting: Boolean = false,\n    commentPostedSerial: Int = 0,')
    s=change(s,'var composerText by remember(videoId)','var composerText by rememberSaveable(videoId, VzAuth.accountRevision)')
    s=change(s,'var replyTo by remember(videoId)','var replyTo by remember(videoId, VzAuth.accountRevision)')
    s=change(s,'    val loggedIn = session != null || VzAuth.isLoggedIn','''    val loggedIn = VzAuth.isLoggedIn
    val account by AccountRepo.account.collectAsState()
    val avatar = VzAuth.channelAvatarUrl ?: account.avatarUrl
    val ownName = VzAuth.channelName ?: "Sua conta"
    val focus = remember(videoId) { FocusRequester() }
    var seenPosted by remember(videoId) { mutableStateOf(commentPostedSerial) }
    LaunchedEffect(commentPostedSerial) {
        if (commentPostedSerial != 0 && seenPosted != commentPostedSerial) {
            seenPosted = commentPostedSerial
            composerText = ""
            replyTo = null
        }
    }''')
    s=s.replace('ShortCommentAvatar(session?.avatarUrl, "Sua conta", 34.dp, null)','ShortCommentAvatar(avatar, ownName, 34.dp, null)')
    s=change(s,'                } else {\n                    Row(verticalAlignment = Alignment.CenterVertically) {\n                        ShortCommentAvatar(avatar','                } else {\n                    LaunchedEffect(focus, replyTo?.id) { focus.requestFocus() }\n                    Row(verticalAlignment = Alignment.CenterVertically) {\n                        ShortCommentAvatar(avatar')
    s=change(s,'modifier = Modifier.weight(1f),\n                            maxLines = 4,','modifier = Modifier.weight(1f).focusRequester(focus),\n                            enabled = !commentPosting,\n                            maxLines = 4,')
    return block(s,'                    }\n                    Spacer(Modifier.height(8.dp))\n                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End','                }\n            }\n        }\n    }\n    author?.let','''                        IconButton(
                            onClick = { if (!commentPosting && composerText.isNotBlank()) onPostComment(composerText.trim(), replyTo?.id) },
                            enabled = composerText.isNotBlank() && !commentPosting,
                        ) {
                            if (commentPosting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(VzIcons.SendAlt1, "Enviar comentário", tint = if (composerText.isBlank()) Color.White.copy(alpha = 0.38f) else ReplyCyan)
                        }
                    }
''')

def vm(s):
    if 'val commentPostedSerial:' in s: return s
    s=change(s,'kotlinx.coroutines.delay(5000)','kotlinx.coroutines.delay(3_000L)').replace('Debounce 5s','Debounce 3s').replace('se ficar 5s no mesmo Short','se ficar 3s no mesmo Short')
    s=change(s,'runCatching { com.vztechcore.vztune.ui.components.text.AccountRepo.checkVideo(settledTrackId) }','com.vztechcore.vztune.ui.components.text.AccountRepo.checkVideo(settledTrackId)')
    s=change(s,'val commentPosting: Boolean = false,','val commentPosting: Boolean = false,\n    val commentPostedSerial: Int = 0,\n    val commentPostedVideoId: String? = null,')
    s=change(s,'_state.update { it.copy(commentPosting = false) }\n                    VzInfoCenter.showSuccess(VzInfoCenter.COMMENTS, "Comentário publicado."','_state.update { it.copy(commentPosting = false, commentPostedSerial = it.commentPostedSerial + 1, commentPostedVideoId = vid) }\n                    VzInfoCenter.showSuccess(VzInfoCenter.COMMENTS, "Comentário publicado."')
    return change(s,'                    requestFirstComments(vid, _state.value.commentsNewest)','                    if (items.getOrNull(_state.value.index)?.id == vid) requestFirstComments(vid, _state.value.commentsNewest)')

def screen(s):
    if 'commentPostedSerial = ' in s: return s
    s=change(s,'                commentPosting = commentPosting,','                commentPosting = commentPosting,\n                commentPostedSerial = if (state.commentPostedVideoId == currentTrack.id) state.commentPostedSerial else 0,')
    s=change(s,'label = panelTotal?.let(::vzShortCount) ?: "",','label = if (VzAuth.isLoggedIn && com.vztechcore.vztune.ui.components.text.AccountRepo.account.collectAsState().value.myComments.any { it.videoId == activeVideoId && it.text.isNotBlank() }) "Comentado" else panelTotal?.let(::vzShortCount) ?: "",')
    s=change(s,'onYtClick = { VzAuth.openSubscribeFromVideo(activeVideoId) },','onYtClick = { activeVideoId?.let { id -> VzAuth.shortChannels[id]?.let { VzAuth.openSubscribe(it) } ?: VzAuth.openSubscribeFromVideo(id) } },')
    return change(s,'ytSubscribed = activeVideoId != null && VzAuth.isSubscribed(activeVideoId),','ytSubscribed = VzAuth.isSubscribed(activeVideoId?.let { VzAuth.shortChannels[it] } ?: activeVideoId),')

def auth(s):
    if 'internal val accountRevision' in s: return s
    s=change(s,'private var generation = 0','''@Volatile private var generation = 0
    internal val accountRevision get() = generation
    internal var channelAvatarUrl by mutableStateOf<String?>(null)
        private set
    internal val shortChannels = mutableStateMapOf<String, String>()''')
    if s.count('        generation++\n')!=2: raise ValueError('Pontos de troca de sessao divergentes')
    s=s.replace('        generation++\n','        generation++\n        channelAvatarUrl = null\n        shortChannels.clear()\n')
    s=change(s,'        runCatching { com.vztechcore.vztune.ui.components.text.AccountRepo.onSessionChanged() }\n        session = CookieSession(merged, sapisid)','        session = CookieSession(merged, sapisid)\n        channelName = null\n        AccountRepo.onSessionChanged()')
    s=change(s,'        session = null\n        channelName = null\n        liked.clear()','        session = null\n        channelName = null\n        AccountRepo.onSessionChanged()\n        liked.clear()')
    return change(s,'            val name = findAccountName(res)','''            if (session !== sess) return
            val actions = res.optJSONArray("actions")
            if (actions != null) for (i in 0 until actions.length()) {
                val header = actions.optJSONObject(i)?.optJSONObject("openPopupAction")
                    ?.optJSONObject("popup")?.optJSONObject("multiPageMenuRenderer")
                    ?.optJSONObject("header")?.optJSONObject("activeAccountHeaderRenderer") ?: continue
                val photos = header.optJSONObject("accountPhoto")?.optJSONArray("thumbnails") ?: continue
                for (j in photos.length() - 1 downTo 0) {
                    val url = photos.optJSONObject(j)?.optString("url").orEmpty()
                    val uri = android.net.Uri.parse(url)
                    val host = uri.host.orEmpty()
                    if (uri.scheme == "https" && (host.endsWith(".googleusercontent.com") || host.endsWith(".ytimg.com"))) {
                        channelAvatarUrl = url
                        break
                    }
                }
                if (channelAvatarUrl != null) break
            }
            val name = findAccountName(res)''')

def repo(s):
    if 'impl?.resetAccountState()' in s: return s
    return change(s,'fun onSessionChanged() { scope.launch { runCatching { impl?.sync(force = true) } } }','''fun onSessionChanged() {
        impl?.resetAccountState()
        if (VzAuth.isLoggedIn) scope.launch { runCatching { impl?.sync(force = true) } }
    }''')

def account(s):
    if 'fun resetAccountState()' in s: return s
    s=change(s,'import kotlinx.coroutines.Dispatchers','''import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext''')
    s=change(s,'    companion object {','''    fun resetAccountState() {
        stateFlow.value = AccountState(isLoggedIn = VzAuth.isLoggedIn, syncSettings = stateFlow.value.syncSettings)
    }
    companion object {''')
    s=change(s,'            stateFlow.value = cur.copy(isSyncing = true, lastError = null)','            val revision = VzAuth.accountRevision\n            stateFlow.value = cur.copy(isSyncing = true, lastError = null)')
    s=change(s,'                val light = runCatching { fetchLightSignature() }.getOrNull()\n','')
    s=change(s,'subs = it.map { c -> c.id }.toSet(); subsFull = it','subs = subs + it.map { c -> c.id }; subsFull = (subsFull + it).distinctBy { c -> c.id }')
    s=change(s,'liked = it; fetchedAny','liked = liked + it; fetchedAny')
    s=change(s,'likedMusic = it; fetchedAny','likedMusic = likedMusic + it; fetchedAny')
    s=change(s,'fetchPlaylistDetail(item.id) }.getOrNull() ?: item','fetchPlaylistDetail(item.id) }.getOrNull() ?: old ?: item')
    s=change(s,'fetchVideoInfo(item.id) }.getOrNull() ?: item','fetchVideoInfo(item.id) }.getOrNull() ?: old ?: item')
    s=change(s,'playlists = newList; fetchedAny','playlists = (playlists.associateBy { it.id } + newList.associateBy { it.id }).values.toList(); fetchedAny')
    s=change(s,'published = newPubs\n                        tags = newPubs.flatMap','published = (published.associateBy { it.id } + newPubs.associateBy { it.id }).values.toList()\n                        tags = published.flatMap')
    s=block(s,'                // 6) Comentarios meus','                // 7) Publicados','                // A lista de visualizacoes nao comprova autoria de comentarios.\n')
    s=change(s,'var comments = cur.myComments','val comments = cur.myComments.filterNot { it.text.isBlank() && it.commentedAt.isBlank() }')
    s=change(s,'                var commentedIds = cur.myCommentedVideoIds\n','')
    s=change(s,'                val newSync = if (fetchedAny) now else cur.lastSyncMillis','''                if (revision != VzAuth.accountRevision || !VzAuth.isLoggedIn) return@withLock AccountResult.NeedsLogin
                if (!fetchedAny && VzAuth.channelAvatarUrl == null) {
                    stateFlow.value = stateFlow.value.copy(isSyncing = false, lastError = "O YouTube não retornou dados confirmados.")
                    return@withLock AccountResult.Failure("O YouTube não retornou dados confirmados.")
                }
                val latest = stateFlow.value
                val latestComments = (comments + latest.myComments.filterNot { it.text.isBlank() && it.commentedAt.isBlank() }).distinct()
                val newSync = now''')
    s=change(s,'myCommentedVideoIds = commentedIds, myComments = comments,','myCommentedVideoIds = latestComments.map { it.videoId }.toSet(), myComments = latestComments,')
    s=change(s,'channelName = VzAuth.channelName ?: stateFlow.value.channelName, likedVideoIds','channelName = VzAuth.channelName ?: stateFlow.value.channelName, avatarUrl = VzAuth.channelAvatarUrl ?: stateFlow.value.avatarUrl, likedVideoIds')
    s=change(s,'    private val lastChannelCheck = mutableMapOf<String, Long>()\n    private val lastVideoCheck = mutableMapOf<String, Long>()','''    private data class Checked(val revision: Int, val at: Long, val value: Boolean)
    private val lastChannelCheck = mutableMapOf<String, Checked>()''')
    s=block(s,'    override suspend fun checkChannel(channelId: String)','    override suspend fun checkPlaylist','''    override suspend fun checkChannel(channelId: String): Boolean? = checkMutex.withLock {
        if (!CHANNEL_RE.matches(channelId) || !VzAuth.isLoggedIn) return@withLock null
        val revision = VzAuth.accountRevision
        val now = android.os.SystemClock.elapsedRealtime()
        lastChannelCheck[channelId]?.takeIf { it.revision == revision && now - it.at < 30_000L }
            ?.let { return@withLock VzAuth.subscriptions[channelId] ?: it.value }
        val status = readCheck {
            val response = postInnerTube("browse", buildBody().apply { put("browseId", channelId) })
            val matches = mutableSetOf<Boolean>()
            fun visit(node: Any?, depth: Int) {
                if (depth > 40) return
                when (node) {
                    is JSONObject -> {
                        val button = node.optJSONObject("subscribeButtonRenderer")
                        if (button?.optString("channelId") == channelId) (button?.opt("subscribed") as? Boolean)?.let { matches.add(it) }
                        val keys = node.keys()
                        while (keys.hasNext()) visit(node.opt(keys.next()), depth + 1)
                    }
                    is org.json.JSONArray -> for (i in 0 until node.length()) visit(node.opt(i), depth + 1)
                }
            }
            if (response.has("error") || response.optJSONObject("responseContext")?.optJSONObject("mainAppWebResponseContext")?.opt("loggedOut") == true) null
            else { visit(response, 0); matches.singleOrNull() }
        }
        coroutineContext.ensureActive()
        if (revision != VzAuth.accountRevision || !VzAuth.isLoggedIn) return@withLock null
        status?.also {
            if (lastChannelCheck.size >= 256 && channelId !in lastChannelCheck) lastChannelCheck.keys.firstOrNull()?.let { id -> lastChannelCheck.remove(id) }
            lastChannelCheck[channelId] = Checked(revision, now, it)
            VzAuth.subscriptions[channelId] = it
            applySubscribed(channelId, it)
        }
    }

    override suspend fun checkVideo(videoId: String): Boolean? {
        if (!VzAuth.isLoggedIn || !Regex("[A-Za-z0-9_-]{11}").matches(videoId)) return null
        val revision = VzAuth.accountRevision
        val json = readCheck { postInnerTube("player", buildBody().apply { put("videoId", videoId) }) } ?: return null
        coroutineContext.ensureActive()
        if (revision != VzAuth.accountRevision || !VzAuth.isLoggedIn) return null
        if (json.has("error") || json.optJSONObject("responseContext")?.optJSONObject("mainAppWebResponseContext")?.opt("loggedOut") == true) return null
        val details = json.optJSONObject("videoDetails") ?: return null
        if (details.optString("videoId") != videoId) return null
        val liked = when (json.optString("likeStatus", details.optString("likeStatus"))) {
            "LIKE" -> true
            "DISLIKE", "NONE", "INDIFFERENT" -> false
            else -> null
        }
        liked?.let { VzAuth.liked[videoId] = it; applyLiked(videoId, it) }
        details.optString("channelId").takeIf(CHANNEL_RE::matches)?.let { channel ->
            if (VzAuth.shortChannels.size >= 256 && videoId !in VzAuth.shortChannels) VzAuth.shortChannels.keys.firstOrNull()?.let { VzAuth.shortChannels.remove(it) }
            VzAuth.shortChannels[videoId] = channel
            checkChannel(channel)
        }
        return liked.takeIf { revision == VzAuth.accountRevision }
    }

    private suspend fun <T> readCheck(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
''')
    s=change(s,'            VzAuth.perform(action, context)\n            AccountResult.Success','''            VzAuth.perform(action, context)
            val current = stateFlow.value
            val verified = current.myComments.filterNot { it.text.isBlank() && it.commentedAt.isBlank() }
            stateFlow.value = current.copy(myComments = verified + MyCommentInfo(videoId = videoId, text = text),
                myCommentedVideoIds = verified.map { it.videoId }.toSet() + videoId)
            persistCurrent()
            AccountResult.Success''')
    return s

ICON='''// Send Alt 1 by Dazzle UI, converted to a Kotlin ImageVector.
// Source: https://www.svgrepo.com/svg/533310/send-alt-1/
// License: https://www.svgrepo.com/page/licensing/#CC%20Attribution
package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.VzIcons

private val plane by lazy {
    ImageVector.Builder("SendAlt1", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString("M11.5003 12H5.41872M5.24634 12.7972L4.24158 15.7986C3.69128 17.4424 3.41613 18.2643 3.61359 18.7704C3.78506 19.21 4.15335 19.5432 4.6078 19.6701C5.13111 19.8161 5.92151 19.4604 7.50231 18.7491L17.6367 14.1886C19.1797 13.4942 19.9512 13.1471 20.1896 12.6648C20.3968 12.2458 20.3968 11.7541 20.1896 11.3351C19.9512 10.8529 19.1797 10.5057 17.6367 9.81135L7.48483 5.24303C5.90879 4.53382 5.12078 4.17921 4.59799 4.32468C4.14397 4.45101 3.77572 4.78336 3.60365 5.22209C3.40551 5.72728 3.67772 6.54741 4.22215 8.18767L5.24829 11.2793C5.34179 11.561 5.38855 11.7019 5.407 11.8459C5.42338 11.9738 5.42321 12.1032 5.40651 12.231C5.38768 12.375 5.34057 12.5157 5.24634 12.7972Z").toNodes(),
        stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}
val VzIcons.SendAlt1: ImageVector get() = plane
'''

def artist(s):
    return s.replace('        viewModelScope.launch { runCatching { com.vztechcore.vztune.ui.components.text.AccountRepo.onEnterPage() } }\n','')

JOBS={'components/text/ShortsCommentsPanel.kt':panel,'screens/shorts/ShortsViewModel.kt':vm,'screens/shorts/ShortsScreen.kt':screen,'screens/artist/ArtistViewModel.kt':artist,'components/text/VzAuth.kt':auth,'components/text/AccountRepo.kt':repo,'components/text/CookieAccountRepository.kt':account}

def plan(root):
    changes={}
    for name,fn in JOBS.items():
        path=root/BASE/name
        if path.resolve()!=path: raise ValueError('Link simbolico: '+name)
        old=path.read_bytes(); text=old.decode('utf-8-sig').replace('\r\n','\n')
        try: new=fn(text)
        except ValueError as e: raise ValueError(f'{name}: {e}') from e
        if text==new: continue
        if b'\r\n' in old: new=new.replace('\n','\r\n')
        changes[path]=(old,(b'\xef\xbb\xbf' if old.startswith(b'\xef\xbb\xbf') else b'')+new.encode())
    icon=root/BASE/'icons/actions/SendAlt1.kt'
    if not icon.parent.is_dir() or icon.resolve()!=icon: raise ValueError('Pasta de icones invalida')
    if not icon.exists(): changes[icon]=(None,ICON.encode())
    elif icon.read_text(encoding='utf-8')!=ICON: raise ValueError('SendAlt1.kt ja existe com conteudo diferente')
    return changes

def write(path,data):
    with tempfile.NamedTemporaryFile(dir=path.parent,delete=False) as f:
        tmp=Path(f.name); f.write(data)
    try: os.replace(tmp,path)
    finally: tmp.unlink(missing_ok=True)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('projeto',type=Path,nargs='?',default=HOME/'VzTune')
    ap.add_argument('--backup-dir',type=Path,default=HOME/'backup')
    ap.add_argument('--apply',action='store_true')
    a=ap.parse_args(); root=a.projeto.expanduser().resolve(); changes=plan(root)
    if not changes: print('Patch ja aplicado.'); return
    for path in changes: print(path.relative_to(root))
    if not a.apply: print('Previa: nenhum arquivo alterado.'); return
    base=a.backup_dir.expanduser().resolve()
    if base==root or root in base.parents: raise ValueError('Backup precisa ficar fora do repositorio')
    base.mkdir(parents=True,exist_ok=True)
    backup=Path(tempfile.mkdtemp(dir=base,prefix='vztune-geral-'))
    for path,(old,_) in changes.items():
        if old is not None:
            dest=backup/path.relative_to(root); dest.parent.mkdir(parents=True,exist_ok=True); dest.write_bytes(old)
            if dest.read_bytes()!=old: raise OSError('Backup nao conferiu')
    done=[]
    try:
        for path,(old,new) in changes.items():
            if (path.read_bytes() if path.exists() else None)!=old: raise ValueError('Base mudou: '+path.name)
            write(path,new); done.append((path,old))
    except (ValueError,OSError):
        for path,old in reversed(done):
            if old is None: path.unlink(missing_ok=True)
            else: write(path,old)
        raise
    print('Aplicado. Backup: '+str(backup))

if __name__=='__main__':
    try: main()
    except (ValueError,OSError) as exc: raise SystemExit('Erro: '+str(exc))
