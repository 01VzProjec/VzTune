#!/usr/bin/env python3
"""Ajusta a rota e o compartilhamento de playlists do VzTune sem substituir arquivos inteiros."""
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
VM = MEDIA / 'MediaListViewModel.kt'
STATE = MEDIA / 'MediaListUiState.kt'
SHEET = UI / 'components/sheets/MediaListOptionsSheet.kt'


def edit(text, name, pattern, replacement):
    result, count = re.subn(pattern, replacement, text, flags=re.MULTILINE)
    if count != 1:
        raise ValueError(f'{name}: esperado 1 trecho original, encontrado(s) {count}.')
    return result


def view_model(text):
    text = edit(text, 'rota da playlist',
        r'^([ \t]*)private fun isYouTubePlaylistRoute\(\): Boolean \{\n'
        r'(?:[ \t]*//[^\n]*\n)*'
        r'[ \t]*if \(isYouTubePlaylistId\(route\.id\)\) return true\n'
        r'[ \t]*if \(route\.sourceName == "YOUTUBE"\) return true\n'
        r'[ \t]*if \(route\.sourceName == "YOUTUBE_MUSIC"\) return false\n'
        r'[ \t]*return false\n[ \t]*\}',
        lambda m: '\n'.join(m[1]+line for line in (
            'private fun isYouTubePlaylistRoute(): Boolean = when (route.sourceName) {',
            '    "YOUTUBE" -> true',
            '    "YOUTUBE_MUSIC" -> false',
            '    else -> isYouTubePlaylistId(route.id)',
            '}')))
    text = edit(text, 'estado inicial da lista',
        r'^([ \t]*)isLocal = isLocalPlaylistId\(route\.id\),[ \t]*$',
        lambda m: m[0]+'\n'+m[1]+'isYouTubePlaylistOrigin = !route.isAlbum &&\n'+m[1]+'    !isLocalPlaylistId(route.id) && isYouTubePlaylistRoute(),')
    return edit(text, 'origem usada na navegação do dono',
        r'^([ \t]*)private fun isYouTubePlaylist\(state: MediaListUiState\): Boolean \{\n'
        r'[ \t]*if \(state\.isAlbum \|\| state\.isLocal\) return false\n'
        r'[ \t]*if \(playlistSource == Source\.YOUTUBE\) return true\n'
        r'[ \t]*return state\.allTracks\.isNotEmpty\(\) && state\.allTracks\.all \{ it\.source == Source\.YOUTUBE \}\n[ \t]*\}',
        lambda m: m[1]+'private fun isYouTubePlaylist(state: MediaListUiState): Boolean =\n'+m[1]+'    state.isYouTubePlaylistOrigin')


def ui_state(text):
    return edit(text, 'campo de origem da playlist',
        r'^([ \t]*)val isLocal: Boolean = false,[ \t]*(?=\n[ \t]*\)\s*\{)',
        lambda m: m[0]+'\n'+m[1]+'val isYouTubePlaylistOrigin: Boolean = false,')


def options_sheet(text):
    text = edit(text, 'origem no menu de opções',
        r'^([ \t]*)val isYouTubePlaylist = !state\.isAlbum && !state\.isLocal &&\s*\n'
        r'[ \t]*state\.allTracks\.isNotEmpty\(\) &&\s*\n'
        r'[ \t]*state\.allTracks\.all \{ it\.source == Source\.YOUTUBE \}[ \t]*$',
        lambda m: m[1]+'val isYouTubePlaylist = state.isYouTubePlaylistOrigin')
    if not re.search(r'(?m)^\s*isYouTubePlaylist -> "https://www\.youtube\.com/playlist\?list=\$\{state\.listId\}"', text):
        raise ValueError('A regra de compartilhamento esperada não apareceu no menu.')
    # Remove import somente se não houver mais usos de Source.
    imp = 'import com.vztechcore.vztune.core.domain.music.Source\n'
    if text.count(imp) == 1 and not re.search(r'\bSource\b', text.replace(imp, '')):
        text = text.replace(imp, '')
    return text


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('projeto', nargs='?', type=Path, default=ROOT, help='pasta raiz do VzTune')
    parser.add_argument('--ver', '--dry-run', action='store_true', help='mostra o diff sem gravar')
    args = parser.parse_args()
    root = args.projeto.expanduser().resolve()
    work = []
    markers = []
    try:
        for rel, transform in [(VM, view_model), (STATE, ui_state), (SHEET, options_sheet)]:
            path = root / rel
            if root not in path.resolve().parents:
                raise ValueError(f'Arquivo fora da raiz: {rel}')
            raw = path.read_bytes()
            text = raw.decode('utf-8')
            crlf = '\r\n' in text
            if crlf and '\n' in text.replace('\r\n', ''):
                raise ValueError(f'Finais de linha mistos: {rel}')
            text = text.replace('\r\n', '\n')
            marked = 'isYouTubePlaylistOrigin' in text
            markers.append(marked)
            if not marked:
                new = transform(text)
                output = (new.replace('\n', '\r\n') if crlf else new).encode('utf-8')
                work.append((path, rel, raw, output, text, new))
        if all(markers):
            print('Os três arquivos já têm o campo do patch; nada foi alterado.')
            return 0
        if any(markers):
            raise ValueError('Estado misto: parte do patch já existe. Nenhum arquivo foi alterado.')
        if args.ver:
            for _, rel, _, _, old, new in work:
                sys.stdout.writelines(difflib.unified_diff(old.splitlines(True), new.splitlines(True),
                    fromfile='antes/'+str(rel), tofile='depois/'+str(rel)))
            return 0
        backup = Path(tempfile.mkdtemp(prefix='.vztune-backup-playlist-', dir=root))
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
        print('Patch aplicado em três arquivos. Backup:', backup)
        return 0
    except (OSError, ValueError) as error:
        print(f'Patch interrompido: {error}', file=sys.stderr)
        return 1


if __name__ == '__main__':
    raise SystemExit(main())
