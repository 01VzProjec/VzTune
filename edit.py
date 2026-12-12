#!/usr/bin/env python3
"""Patch 002: avatares nos cards de vídeo do VzTune."""
import argparse
import difflib
import os
from pathlib import Path
import re
import shutil
import sys
import tempfile

ROOT = Path('/storage/emulated/0/VzTune_insurance/VzTune')
UI = Path('app/src/main/kotlin/com/vztechcore/vztune/ui')
MEDIA = UI / 'screens/medialist'
ROW_CODE = '    // VZTUNE_PATCH_002_VIDEO_AVATAR\n    val avatar = rememberMediaListAvatar(track)\n    val displayTrack = remember(track, avatar) {\n        if (avatar == null) track else track.copy(channelAvatarUrl = avatar)\n    }\n'
HELPER = '\n\n@Singleton\nclass MediaListAvatarAccess @Inject constructor(val repository: YouTubeRepository)\n\n@EntryPoint\n@InstallIn(SingletonComponent::class)\ninterface MediaListAvatarEntryPoint {\n    fun mediaListAvatarAccess(): MediaListAvatarAccess\n}\n\n@Composable\nprivate fun rememberMediaListAvatar(track: Track): String? {\n    if (!track.channelAvatarUrl.isNullOrBlank() || LocalInspectionMode.current) return null\n    val app = LocalContext.current.applicationContext\n    val repository = remember(app) {\n        EntryPointAccessors.fromApplication(app, MediaListAvatarEntryPoint::class.java)\n            .mediaListAvatarAccess().repository\n    }\n    val avatar = remember(track.id, repository) { mutableStateOf<String?>(null) }\n    LaunchedEffect(track.id, repository) {\n        avatar.value = repository.resolveMediaListVideoAvatar(track.id)\n    }\n    return avatar.value\n}\n'
REPO_CODE = '    // VZTUNE_PATCH_002_VIDEO_AVATAR\n    private val avatarVideos = android.util.LruCache<String, String>(400)\n    private val avatarChannels = android.util.LruCache<String, String>(200)\n    private val avatarMisses = android.util.LruCache<String, Long>(200)\n    private val avatarSlots = Semaphore(2)\n    private val avatarVideoId = Regex("^[A-Za-z0-9_-]{11}$")\n    private val avatarChannelId = Regex("^UC[A-Za-z0-9_-]{22}$")\n\n    suspend fun resolveMediaListVideoAvatar(videoId: String): String? {\n        if (!avatarVideoId.matches(videoId)) return null\n        return avatarSlots.withPermit {\n            avatarVideos.get(videoId)?.let { return@withPermit it }\n            if ((avatarMisses.get(videoId) ?: 0L) > android.os.SystemClock.elapsedRealtime()) {\n                return@withPermit null\n            }\n            val avatar = withContext(Dispatchers.IO) { fetchMediaListVideoAvatar(videoId) }\n            if (avatar != null) avatarVideos.put(videoId, avatar)\n            else avatarMisses.put(videoId, android.os.SystemClock.elapsedRealtime() + 60_000L)\n            avatar\n        }\n    }\n\n    private suspend fun fetchMediaListVideoAvatar(videoId: String): String? {\n        if (!NewPipeInitializer.ensureInitialized(downloader)) return null\n        val channelId = avatarAttempt {\n            InnerTubeYouTube.player(videoId).optJSONObject("videoDetails")?.optString("channelId")\n        }?.takeIf { avatarChannelId.matches(it) }\n        if (channelId != null) {\n            avatarChannels.get(channelId)?.let { return it }\n            val avatar = avatarAttempt {\n                val channel = ServiceList.YouTube.getChannelExtractor("https://www.youtube.com/channel/$channelId")\n                channel.fetchPage()\n                channel.avatars?.lastOrNull()?.url?.takeIf { it.startsWith("https://") }\n            }\n            if (avatar != null) {\n                avatarChannels.put(channelId, avatar)\n                return avatar\n            }\n        }\n        return avatarAttempt {\n            val stream = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")\n            stream.fetchPage()\n            stream.uploaderAvatars?.lastOrNull()?.url?.takeIf { it.startsWith("https://") }\n        }\n    }\n\n    private suspend fun <T> avatarAttempt(block: suspend () -> T): T? = try {\n        block().also { kotlin.coroutines.coroutineContext.ensureActive() }\n    } catch (e: CancellationException) {\n        throw e\n    } catch (_: Exception) {\n        kotlin.coroutines.coroutineContext.ensureActive()\n        null\n    }\n\n'

ROW = MEDIA / 'MediaListTrackRow.kt'
REPO = Path('data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt')

def once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f'Trecho esperado não encontrado uma única vez: {old.strip()}')
    return text.replace(old, new, 1)


def imports(text, anchor, names):
    missing = [f'import {name}\n' for name in names.split() if f'import {name}\n' not in text]
    return once(text, anchor, anchor + ''.join(missing))


def row_patch(text):
    text = imports(text, 'import androidx.compose.runtime.Composable\n', """
        androidx.compose.runtime.LaunchedEffect androidx.compose.runtime.mutableStateOf
        androidx.compose.runtime.remember androidx.compose.ui.platform.LocalContext
        androidx.compose.ui.platform.LocalInspectionMode
        com.vztechcore.vztune.data.youtube.YouTubeRepository
        dagger.hilt.EntryPoint dagger.hilt.InstallIn dagger.hilt.android.EntryPointAccessors
        dagger.hilt.components.SingletonComponent javax.inject.Inject javax.inject.Singleton
    """)
    split = 'internal fun MediaListVideoCard('
    if text.count(split) != 1:
        raise ValueError('Card compartilhado não localizado.')
    prefix, card = text.split(split, 1)
    card = once(card, ') {\n    VzVideoCard(track = track,', ') {\n' + ROW_CODE + '    VzVideoCard(track = displayTrack,')
    return (prefix + split + card).rstrip('\n') + HELPER


def repo_patch(text):
    text = imports(text, 'import kotlinx.coroutines.Dispatchers\n', """
        kotlinx.coroutines.CancellationException kotlinx.coroutines.ensureActive
        kotlinx.coroutines.sync.Semaphore kotlinx.coroutines.sync.withPermit
    """)
    anchor = '    suspend fun getChannelForVideo(videoId: String): YouTubeChannelInfo?'
    return once(text, anchor, REPO_CODE + anchor)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('projeto', nargs='?', type=Path, default=ROOT, help='pasta raiz do VzTune')
    parser.add_argument('--ver', '--dry-run', action='store_true', help='mostra o diff sem gravar')
    args = parser.parse_args()
    root = args.projeto.expanduser().resolve()
    work = []
    markers = []
    try:
        for rel, transform in [(ROW, row_patch), (REPO, repo_patch)]:
            path = root / rel
            if root not in path.resolve().parents:
                raise ValueError(f'Arquivo fora da raiz: {rel}')
            raw = path.read_bytes()
            text = raw.decode('utf-8')
            crlf = '\r\n' in text
            if crlf and '\n' in text.replace('\r\n', ''):
                raise ValueError(f'Finais de linha mistos: {rel}')
            text = text.replace('\r\n', '\n')
            marked = 'VZTUNE_PATCH_002_VIDEO_AVATAR' in text
            markers.append(marked)
            if not marked:
                new = transform(text)
                output = (new.replace('\n', '\r\n') if crlf else new).encode('utf-8')
                work.append((path, rel, raw, output, text, new))
        if all(markers):
            print('Patch 002 já aplicado; nada foi alterado.')
            return 0
        if any(markers):
            raise ValueError('Estado misto: parte do patch já existe. Nenhum arquivo foi alterado.')
        if args.ver:
            for _, rel, _, _, old, new in work:
                sys.stdout.writelines(difflib.unified_diff(old.splitlines(True), new.splitlines(True),
                    fromfile='antes/'+str(rel), tofile='depois/'+str(rel)))
            return 0
        backup = Path(tempfile.mkdtemp(prefix='.vztune-backup-002-', dir=root))
        for _, rel, raw, _, _, _ in work:
            target = backup / rel
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(raw)
        staged = []
        replaced = []
        try:
            for path, rel, raw, output, _, _ in work:
                if path.read_bytes() != raw:
                    raise ValueError(f'Arquivo mudou após a validação: {rel}')
                fd, tmpname = tempfile.mkstemp(prefix='.vztune-', dir=path.parent)
                tmp = Path(tmpname)
                staged.append((path, rel, tmp))
                with os.fdopen(fd, 'wb') as handle:
                    handle.write(output)
                shutil.copymode(path, tmp)
            for path, rel, tmp in staged:
                os.replace(tmp, path)
                replaced.append((path, rel))
        except (OSError, ValueError, KeyboardInterrupt):
            for path, rel in reversed(replaced):
                try:
                    shutil.copyfile(backup / rel, path)
                except OSError as error:
                    print(f'Não consegui restaurar {rel}: {error}', file=sys.stderr)
            print(f'Backup disponível em: {backup}', file=sys.stderr)
            raise
        finally:
            for _, _, tmp in staged:
                tmp.unlink(missing_ok=True)
        print('Patch aplicado em dois arquivos. Backup:', backup)
        return 0
    except (OSError, ValueError) as error:
        print(f'Patch interrompido: {error}', file=sys.stderr)
        return 1


if __name__ == '__main__':
    raise SystemExit(main())
