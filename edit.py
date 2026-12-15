#!/usr/bin/env python3
"""VzTune: fila do Historico e tela Downloads. Use --help."""
import argparse
import os
import re
import shutil
import tempfile
from pathlib import Path

PKG = 'com.vztechcore.vztune'
APP = Path('app/src/main/kotlin/com/vztechcore/vztune/ui')
DATA = Path('data/src/main/kotlin/com/vztechcore/vztune/data')

def change(s, old, new):
    if s.count(old) != 1:
        raise ValueError('Trecho ausente ou ambiguo: ' + old.splitlines()[0])
    return s.replace(old, new, 1)

def imports(s, *names):
    pos = s.index('\nimport ')
    return s[:pos] + ''.join('\nimport ' + n for n in names if '\nimport '+n+'\n' not in s) + s[pos:]

QUEUE = r'''package com.vztechcore.vztune.ui.components.player

import com.vztechcore.vztune.core.domain.music.*
import java.text.Normalizer
import java.util.Locale

internal object SmartPlaybackQueue {
    private val accents = Regex("\\p{M}+")
    private val delimiters = Regex("[^\\p{L}\\p{N}]+")
    private val collaborators = Regex("\\s*(?:,|;|&|\\bfeat\\.?|\\bft\\.?)\\s*")
    private val generic = setOf("video", "videos", "musica", "music", "oficial", "official", "audio", "shorts", "episodio", "remastered", "versao", "desconhecido", "unknown", "artista desconhecido", "canal desconhecido", "unknown artist")
    private fun norm(s: String) = accents.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").trim().lowercase(Locale.ROOT)
    private fun tokens(s: String) = delimiters.split(norm(s)).filter { it.length >= 4 && it !in generic && it.any(Char::isLetter) }.toSet()
    fun build(seed: Track, candidates: List<Track>): List<Track> {
        val kind = seed.libraryMediaKind()
        if (kind == LibraryMediaKind.SHORT) return listOf(seed)
        val creator = norm(seed.artist)
        val artists = collaborators.split(creator).filter { it.isNotBlank() && it !in generic }.toSet()
        val title = tokens(seed.title)
        val album = norm(seed.album.orEmpty())
        return listOf(seed) + candidates.asSequence().filter { it.id.isNotBlank() && it.id != seed.id && it.libraryMediaKind() == kind }
            .mapNotNull { track ->
                val owner = norm(track.artist)
                val sameCreator = creator.isNotBlank() && creator !in generic && creator == owner
                val sameArtist = kind == LibraryMediaKind.MUSIC && collaborators.split(owner).any { it in artists }
                val sameAlbum = sameArtist && album.isNotBlank() && album == norm(track.album.orEmpty())
                val shared = title.intersect(tokens(track.title))
                val topic = shared.size >= 2 || shared.any { it.length >= 6 }
                val score = (if (sameCreator) 32 else if (sameArtist) 24 else 0) +
                    (if (sameAlbum) 20 else 0) + (if (topic) 18 + shared.size * 3 else 0)
                if (score > 0) track to score else null
            }.sortedByDescending { it.second }.distinctBy { it.first.id }.take(24).map { it.first }.toList()
    }
}
'''
DETAILS = r'''
private enum class VzDownloadFilter(val label: String, val kind: LibraryMediaKind?) {
    ALL("Tudo", null), MUSIC("M\u00fasicas", LibraryMediaKind.MUSIC),
    VIDEO("V\u00eddeos", LibraryMediaKind.VIDEO), SHORT("Shorts", LibraryMediaKind.SHORT),
}

private fun Modifier.vzDownloadThumb(kind: LibraryMediaKind): Modifier = when (kind) {
    LibraryMediaKind.MUSIC -> size(50.dp)
    LibraryMediaKind.VIDEO -> size(width = 80.dp, height = 45.dp)
    LibraryMediaKind.SHORT -> size(width = 45.dp, height = 80.dp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VzDownloadDetails(saved: DownloadedTrack, dismiss: () -> Unit, play: () -> Unit, watch: (() -> Unit)?) {
    val kind = saved.toTrack().libraryMediaKind()
    var expanded by rememberSaveable(saved.key) { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = Color(0xFF121829), contentColor = Color.White,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = saved.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.vzDownloadThumb(kind).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .08f)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(saved.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(saved.artist, color = Color.White.copy(alpha = .72f))
                    formatBytes(saved.fileSizeBytes)?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                }
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Ocultar descri\u00e7\u00e3o" else "Ver descri\u00e7\u00e3o", color = Color(0xFF93C5FD))
            }
            if (expanded) OutlinedTextField(value = saved.description.orEmpty(), onValueChange = {}, readOnly = true,
                placeholder = { Text("Descri\u00e7\u00e3o n\u00e3o salva neste download.") }, maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                modifier = Modifier.fillMaxWidth())
            val colors = ButtonDefaults.buttonColors(containerColor = ProgressBlue, contentColor = Color.White)
            if (watch != null) Button(onClick = watch, modifier = Modifier.fillMaxWidth(), colors = colors) {
                Text("Assistir Short (online)")
            }
            Button(onClick = play, modifier = Modifier.fillMaxWidth(), colors = colors) {
                Text(if (kind == LibraryMediaKind.MUSIC) "Tocar faixa" else "Tocar \u00e1udio baixado")
            }
        }
    }
}
'''

def screen(s):
    s = imports(s, 'androidx.compose.foundation.verticalScroll', 'androidx.compose.foundation.rememberScrollState',
        'androidx.compose.runtime.saveable.rememberSaveable', PKG+'.core.domain.music.LibraryMediaKind',
        PKG+'.core.domain.music.libraryMediaKind', PKG+'.ui.screens.library.LibraryChips')
    s = change(s, '    modifier: Modifier = Modifier,\n) {\n    var trackPendingDeletion', '''    modifier: Modifier = Modifier,
    onOpenShort: ((Track) -> Unit)? = null,
) {
    var filter by rememberSaveable { mutableStateOf(VzDownloadFilter.ALL) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    val active = state.activeDownloads.filter { filter.kind == null || it.track.libraryMediaKind() == filter.kind }
    val completed = state.completedDownloads.filter { filter.kind == null || it.toTrack().libraryMediaKind() == filter.kind }
    state.completedDownloads.firstOrNull { it.key == detailKey }?.let { saved ->
        val track = saved.toTrack()
        val watch = onOpenShort?.takeIf { track.libraryMediaKind() == LibraryMediaKind.SHORT }
        VzDownloadDetails(saved, { detailKey = null }, { detailKey = null; onPlayTrack(track) },
            watch?.let { open -> { detailKey = null; open(track) } })
    }
    var trackPendingDeletion''')
    s = change(s, '        when (state.selectedTab)', '        LibraryChips(VzDownloadFilter.entries, filter, { it.label }, { filter = it })\n        Spacer(Modifier.height(10.dp))\n\n        when (state.selectedTab)')
    for old,new in [('state.activeDownloads.isEmpty()', 'active.isEmpty()'), ('items = state.activeDownloads,','items = active,'),
                    ('state.completedDownloads.isEmpty()', 'completed.isEmpty()'), ('items = state.completedDownloads,','items = completed,'),
                    ('onClick = { onPlayTrack(track) },','onClick = { detailKey = downloaded.key },')]:
        s = change(s,old,new)
    for name, receiver in [('ActiveDownloadCard','item.track'),('CompletedDownloadCard','downloaded.toTrack()')]:
        start = s.index('private fun '+name+'(')
        end = s.find('\n@Composable',start+1)
        if end < 0: end = len(s)
        s = s[:start] + change(s[start:end], '.size(50.dp)', '.vzDownloadThumb('+receiver+'.libraryMediaKind())') + s[end:]
    return s.rstrip()+'\n'+DETAILS

def lib(s):
    s=imports(s,PKG+'.ui.components.player.SmartPlaybackQueue')
    return change(s,'playerController.playQueue(listOf(track), 0)','playerController.playQueue(SmartPlaybackQueue.build(track, uiState.value.recentTracks), 0)')

def vm(s):
    s=imports(s,PKG+'.core.domain.music.libraryMediaKind')
    s=change(s,'        downloadedTracksStore.items,\n    ) { tab, downloadsMap, storedList ->','        downloadedTracksStore.items,\n        downloadedTracksStore.downloadedKeys,\n    ) { tab, downloadsMap, storedList, keys ->')
    s=change(s,'completedDownloads = storedList,','completedDownloads = storedList.filter { it.key in keys },')
    return change(s,'completedDownloads.map { it.toTrack() }','completedDownloads.map { it.toTrack() }.filter { it.libraryMediaKind() == track.libraryMediaKind() }')

def model(s):
    return change(s, 'val libraryKindName: String? = null,', 'val libraryKindName: String? = null,\n    val description: String? = null,')

def downloader(s):
    s=imports(s,'kotlinx.coroutines.withTimeoutOrNull','kotlinx.coroutines.CancellationException')
    s=change(s,'                if (finalFile.exists()) finalFile.delete()', '''                val description = try {
                    withTimeoutOrNull(2_500L) { musicRepository.getShortPlaybackInfo(track.id)?.description }
                } catch (e: CancellationException) { throw e }
                  catch (_: Exception) { null }
                if (finalFile.exists()) finalFile.delete()''')
    return change(s,'downloadedTracksStore.saveDownload(savedRecord)','downloadedTracksStore.saveDownload(savedRecord.copy(description = description?.takeIf { it.isNotBlank() }))')

def nav(s):
    if not re.search(r'fun openLibraryShort\s*\(\s*track: Track,\s*items: List<Track>\)', s):
        raise ValueError('Rota openLibraryShort da Biblioteca nao encontrada.')
    return change(s,'onPlayTrack = vm::onPlayTrack,','onPlayTrack = vm::onPlayTrack,\n                            onOpenShort = { track -> openLibraryShort(track, listOf(track)) },')

EDITS = {
    APP/'screens/library/LibraryViewModel.kt': lib,
    APP/'screens/downloads/DownloadsScreen.kt': screen,
    APP/'screens/downloads/DownloadsViewModel.kt': vm,
    APP/'navigation/AppNavHost.kt': nav,
    DATA/'prefs/models/DownloadedTrack.kt': model,
    DATA/'download/TrackDownloader.kt': downloader,
}
NEW = APP/'components/player/SmartPlaybackQueue.kt'

def plan(root):
    edits={}
    failures=[]
    for rel, transform in EDITS.items():
        try:
            path=root/rel
            if path.resolve()!=path or not path.is_file(): raise ValueError('arquivo ausente ou link simbolico')
            old=path.read_bytes()
            normalized=old.decode('utf-8-sig').replace('\r\n','\n')
            new=transform(normalized)
            if b'\r\n' in old: new=new.replace('\n','\r\n')
            edits[rel]=(old,new.encode('utf-8'))
        except (ValueError,OSError) as e: failures.append(f'{rel.name}: {e}')
    path=root/NEW
    if path.exists() or path.is_symlink() or path.parent.resolve()!=path.parent or not path.parent.is_dir():
        failures.append(f'{NEW.name}: destino existente ou pasta invalida')
    if failures: raise ValueError('\n'.join(failures)+'\nNenhum arquivo do projeto foi alterado.')
    edits[NEW]=(None,QUEUE.encode('utf-8'))
    return edits

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('projeto',type=Path,help='raiz do VzTune')
    p.add_argument('--apply',action='store_true',help='aplica; sem esta opcao apenas confere')
    a=p.parse_args(); root=a.projeto.expanduser().resolve()
    try:
        edits=plan(root)
        if not a.apply:
            print('Checagem OK. Nenhum arquivo alterado. Use --apply para aplicar.')
            for rel in edits: print(rel)
            return 0
        backup=Path(tempfile.mkdtemp(prefix='.vztune-update1-backup-',dir=root))
        for rel,(old,new) in edits.items():
            if old is not None:
                dst=backup/rel; dst.parent.mkdir(parents=True,exist_ok=True); dst.write_bytes(old)
        staged={}; written=[]
        try:
            for rel,(old,new) in edits.items():
                dst=root/rel
                if (dst.read_bytes() if dst.exists() else None)!=old: raise ValueError(f'{rel.name} mudou durante a checagem')
                with tempfile.NamedTemporaryFile(dir=dst.parent,prefix='.vztune-',delete=False) as tmp:
                    staged[rel]=Path(tmp.name); tmp.write(new)
                if old is not None: shutil.copymode(dst,staged[rel])
            for rel,tmp in staged.items():
                os.replace(tmp,root/rel); written.append(rel)
        except (OSError, ValueError, KeyboardInterrupt):
            for rel in reversed(written):
                old=edits[rel][0]
                if old is None: (root/rel).unlink()
                else: shutil.copy2(backup/rel,root/rel)
            raise
        finally:
            for tmp in staged.values(): tmp.unlink(missing_ok=True)
            print('Backup:',backup)
        print('Atualizacao aplicada. Falta compilar e testar no Android.')
    except (ValueError,OSError,KeyboardInterrupt) as e:
        p.exit(1,f'Atualizacao interrompida: {e}\n')
    return 0

if __name__=='__main__':
    raise SystemExit(main())
