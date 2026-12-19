#!/usr/bin/env python3
"""Pin the VzTune Testing runner and verify its preinstalled Android SDK."""
import argparse
import difflib
import os
from pathlib import Path
import re
import stat
import tempfile

ROOT = Path('/storage/emulated/0/VzTune_insurance/VzTune')
BACKUP = Path('/storage/emulated/0/VzTune_insurance/backup')
REL = Path('.github/workflows/build.yml')
OLD = b'      - name: Install Android SDK components\n        shell: bash\n        run: |\n          sdkmanager "platforms;android-36" "build-tools;36.0.0"\n'
NEW = b'''      - name: Verify preinstalled Android SDK components
        shell: bash
        run: |
          sdk="${ANDROID_HOME:?ANDROID_HOME is not set}"
          for path in platforms/android-36/android.jar build-tools/36.0.0/aapt build-tools/36.0.0/apksigner; do
            if [[ ! -f "$sdk/$path" ]]; then
              echo "::error::Missing Android SDK component: $sdk/$path"
              exit 1
            fi
          done
'''

def fix(raw):
    sections = list(re.finditer(rb'(?m)^  testing:[ \t]*\r?\n(?:(?!^  [^ \t\r\n]|^[^ \t\r\n])[\s\S])*', raw))
    if len(sections) != 1:
        raise ValueError('Job testing não encontrado de forma inequívoca.')
    m = sections[0]
    old_runner = b'    runs-on: ubuntu-latest'
    new_runner = b'    runs-on: ubuntu-24.04'
    eol = b'\r\n' if b'\r\n' in m[0] else b'\n'
    old = OLD.replace(b'\n', eol)
    new = NEW.replace(b'\n', eol)
    job = m[0]
    if job.count(new)==1 and job.count(new_runner+eol)==1:
        return raw
    if job.count(old)!=1 or job.count(old_runner+eol)!=1:
        raise ValueError('O job não corresponde ao trecho esperado. Nenhum arquivo foi alterado.')
    job = job.replace(old,new,1).replace(old_runner+eol,new_runner+eol,1)
    return raw[:m.start()]+job+raw[m.end():]

def main():
    a=argparse.ArgumentParser(description=__doc__)
    a.add_argument('projeto', nargs='?',type=Path,default=ROOT)
    a.add_argument('--backup-dir',type=Path,default=BACKUP)
    a.add_argument('--apply',action='store_true')
    args=a.parse_args()
    root=args.projeto.expanduser().resolve()
    target=root/REL
    if target.resolve()!=target or not (root/'app/build.gradle.kts').is_file():
        raise ValueError('Informe a raiz do VzTune; links simbólicos no workflow não são aceitos.')
    raw=target.read_bytes()
    updated=fix(raw)
    if raw==updated:
        print('Correção já aplicada.')
        return
    print(''.join(difflib.unified_diff(raw.decode().splitlines(True),updated.decode().splitlines(True),fromfile=str(REL),tofile=str(REL))),end='')
    if not args.apply:
        print('Somente checagem. Use --apply para gravar.')
        return
    base=args.backup_dir.expanduser().resolve()
    if base==root or root in base.parents:
        raise ValueError('O backup deve ficar fora da raiz do projeto.')
    base.mkdir(parents=True,exist_ok=True)
    backup=Path(tempfile.mkdtemp(prefix='vztune-sdk-',dir=base))/REL
    backup.parent.mkdir(parents=True)
    backup.write_bytes(raw)
    if backup.read_bytes()!=raw:
        raise OSError('Falha ao conferir o backup.')
    with tempfile.NamedTemporaryFile(dir=target.parent,delete=False) as stream:
        tmp=Path(stream.name)
    try:
        tmp.write_bytes(updated)
        try:
            tmp.chmod(stat.S_IMODE(target.stat().st_mode))
        except PermissionError:
            pass
        if target.read_bytes()!=raw:
            raise ValueError('O workflow mudou durante a operação; nada foi sobrescrito.')
        os.replace(tmp,target)
    finally:
        tmp.unlink(missing_ok=True)
    print(f'Corrigido. Backup: {backup}')

if __name__=='__main__':
    try:
        main()
    except (ValueError,OSError) as exc:
        raise SystemExit(f'Erro: {exc}')
