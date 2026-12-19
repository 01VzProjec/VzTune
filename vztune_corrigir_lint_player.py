#!/usr/bin/env python3
"""Expose the Media3 session dependency required by PlaybackService's public superclass."""
import argparse
import difflib
import os
from pathlib import Path
import re
import stat
import tempfile

ROOT = Path('/storage/emulated/0/VzTune_insurance/VzTune')
BACKUP = Path('/storage/emulated/0/VzTune_insurance/backup')
REL = Path('data/build.gradle.kts')
SERVICE = Path('data/src/main/kotlin/com/vztechcore/vztune/data/player/PlaybackService.kt')
LINE = re.compile(rb'(?m)^([ \t]*)(implementation|api)(\(libs\.androidx\.media3\.session\)[ \t]*(?://[^\r\n]*)?)(?=\r?$)')

def fix(raw):
    matches = list(LINE.finditer(raw))
    if len(matches) != 1:
        raise ValueError('A declaração do Media3 Session não corresponde à base revisada.')
    m = matches[0]
    if m[2] == b'api':
        return raw
    return raw[:m.start(2)] + b'api' + raw[m.end(2):]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('projeto', nargs='?', type=Path, default=ROOT)
    parser.add_argument('--backup-dir', type=Path, default=BACKUP)
    parser.add_argument('--apply', action='store_true')
    args = parser.parse_args()
    root = args.projeto.expanduser().resolve()
    target = root / REL
    service = root / SERVICE
    if target.resolve() != target or service.resolve() != service:
        raise ValueError('Links simbólicos não são aceitos nestes caminhos.')
    if not (root / 'app/build.gradle.kts').is_file():
        raise ValueError('Informe a raiz do projeto VzTune.')
    code = service.read_text(encoding='utf-8-sig')
    if not (re.search(r'(?m)^import androidx\.media3\.session\.MediaSessionService[ \t]*$', code) and re.search(r'(?m)^class PlaybackService\s*:\s*MediaSessionService\s*\(\s*\)', code)):
        raise ValueError('A herança de PlaybackService mudou. Nenhuma alteração aplicada.')
    raw = target.read_bytes()
    new = fix(raw)
    if raw == new:
        print('Media3 Session já está declarado como api. Nada foi alterado.')
        return
    print(''.join(difflib.unified_diff(raw.decode().splitlines(True), new.decode().splitlines(True), fromfile=str(REL), tofile=str(REL))), end='')
    if not args.apply:
        print('Somente checagem. Use --apply para gravar com backup.')
        return
    base = args.backup_dir.expanduser().resolve()
    if base == root or root in base.parents:
        raise ValueError('O backup deve ficar fora da raiz do projeto.')
    base.mkdir(parents=True, exist_ok=True)
    backup = Path(tempfile.mkdtemp(prefix='vztune-lint-player-', dir=base)) / REL
    backup.parent.mkdir(parents=True)
    backup.write_bytes(raw)
    if backup.read_bytes() != raw:
        raise OSError('Falha ao conferir o backup.')
    with tempfile.NamedTemporaryFile(dir=target.parent, prefix='.vzlint-', delete=False) as stream:
        tmp = Path(stream.name)
    try:
        tmp.write_bytes(new)
        try:
            tmp.chmod(stat.S_IMODE(target.stat().st_mode))
        except PermissionError:
            pass  # Shared Android storage may not support chmod.
        if target.read_bytes() != raw:
            raise ValueError('O Gradle mudou durante a operação; nada foi sobrescrito.')
        os.replace(tmp, target)
    finally:
        tmp.unlink(missing_ok=True)
    print(f'Alterado: {target}\nBackup: {backup}')

if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError) as exc:
        raise SystemExit(f'Erro: {exc}')
