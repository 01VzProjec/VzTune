#!/usr/bin/env python3
"""Fix the VzTune Testing job indentation without replacing the workflow."""
import argparse
from datetime import datetime
import difflib
import os
from pathlib import Path
import re
import stat
import sys
import tempfile

ROOT = Path('/storage/emulated/0/VzTune_insurance/VzTune')
BACKUP = Path('/storage/emulated/0/VzTune_insurance/backup')
REL = Path('.github/workflows/build.yml')

# Patch only the known Testing job header; never modify its steps or secrets.
PATTERN = re.compile(
    rb'(?m)^  testing:[ \t]*\r?\n'
    rb'    name: Build signed VzTune Testing APK[ \t]*\r?\n'
    rb'(?:    \#[^\r\n]*\r?\n)*'
    rb'(?P<indent> +)if: >-[ \t]*\r?\n'
    rb"      \(github\.event_name == 'push' \|\| github\.event_name == 'workflow_dispatch'\) &&[ \t]*\r?\n"
    rb"      \(github\.ref == 'refs/heads/main' \|\| github\.ref == 'refs/heads/develop'\)[ \t]*\r?\n"
    rb'    permissions:[ \t]*(?=\r?$)'
)

def fix(raw):
    matches = list(PATTERN.finditer(raw))
    if len(matches) != 1 or matches[0]['indent'] not in (b'    ', b'        '):
        raise ValueError('O bloco testing não corresponde ao enviado. Nada foi alterado.')
    match = matches[0]
    return raw[:match.start('indent')] + b'    ' + raw[match.end('indent'):]


def main():
    parser = argparse.ArgumentParser(description='Corrige o recuo do if no workflow do VzTune. Sem --apply, apenas mostra o diff.')
    parser.add_argument('projeto', nargs='?', type=Path, default=ROOT)
    parser.add_argument('--backup-dir', type=Path, default=BACKUP)
    parser.add_argument('--apply', action='store_true')
    args = parser.parse_args()
    root = args.projeto.expanduser().resolve()
    target = root / REL
    if target.resolve() != target or not (root / 'app/build.gradle.kts').is_file():
        raise ValueError('Informe a raiz do projeto VzTune, sem links simbólicos no caminho do workflow.')
    raw = target.read_bytes()
    fixed = fix(raw)
    if fixed == raw:
        print('O recuo do if já está correto. Nenhum arquivo alterado.')
        return
    print(''.join(difflib.unified_diff(raw.decode('utf-8').splitlines(True),
        fixed.decode('utf-8').splitlines(True), fromfile=str(REL), tofile=str(REL))), end='')
    if not args.apply:
        print('Somente checagem. Use --apply para gravar com backup.')
        return
    backup_root = args.backup_dir.expanduser().resolve()
    if backup_root == root or root in backup_root.parents:
        raise ValueError('O backup deve ficar fora da raiz do projeto.')
    backup_root.mkdir(parents=True, exist_ok=True)
    backup = Path(tempfile.mkdtemp(prefix=datetime.now().strftime('workflow-hotfix-%Y%m%d-%H%M%S-'), dir=backup_root)) / REL
    backup.parent.mkdir(parents=True)
    backup.write_bytes(raw)
    if backup.read_bytes() != raw:
        raise OSError('Não foi possível conferir o backup.')
    with tempfile.NamedTemporaryFile(dir=target.parent, prefix='.vz-workflow-', delete=False) as stream:
        tmp = Path(stream.name)
    try:
        tmp.write_bytes(fixed)
        try:
            tmp.chmod(stat.S_IMODE(target.stat().st_mode))
        except PermissionError:
            pass  # Shared Android storage may not support chmod.
        if target.read_bytes() != raw:
            raise ValueError('O workflow mudou durante a operação; nada foi sobrescrito.')
        os.replace(tmp, target)
    finally:
        if tmp.exists():
            tmp.unlink()
    print(f'Corrigido: {target}\nBackup do original: {backup}')


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError) as exc:
        sys.exit(f'Erro: {exc}')
