#!/usr/bin/env python3
"""Atualizacao 2 do VzTune: checa os pontos de integracao antes de editar."""
import argparse
import os
import re
import shutil
import tempfile
from pathlib import Path

UI = Path('app/src/main/kotlin/com/vztechcore/vztune/ui')
TEXT = UI/'components/text'
BUNDLE = Path(__file__).resolve().parent
AUTH = TEXT/'VzAuth.kt'
DEP = 'com.google.android.gms:play-services-auth:22.0.0'

def once(s, old, new):
    if s.count(old) != 1:
        raise ValueError('Trecho ausente ou ambiguo: '+old)
    return s.replace(old,new,1)

def gradle(s):
    if 'com.google.android.gms:play-services-auth' in s or re.search(r'implementation\s*\(\s*libs\.[\w.]*play[\w.]*\.auth',s):
        return s
    hits=list(re.finditer(r'(?m)^\s*dependencies\s*\{[^\S\n]*$',s))
    if len(hits)!=1: raise ValueError('Bloco dependencies nao identificado; confira o Gradle do app.')
    pos=hits[0].end()
    return s[:pos]+'\n    implementation("'+DEP+'")'+s[pos:]

def nav(s):
    return once(s,'    val navController = rememberNavController()', '    com.vztechcore.vztune.ui.components.text.VzYouTubeActions()\n    val navController = rememberNavController()')

def mail(s):
    s=once(s,'import com.vztechcore.vztune.ui.icons.actions.Gmail','import com.vztechcore.vztune.ui.icons.actions.Mail') if 'import com.vztechcore.vztune.ui.icons.actions.Mail\n' not in s else once(s,'import com.vztechcore.vztune.ui.icons.actions.Gmail\n','')
    rx=r'(SheetOptionRow\(icon\s*=\s*)VzIcons\.Gmail(\s*,\s*label\s*=\s*"Enviar e-mail"[^\n]*?)Color\.Unspecified'
    out,n=re.subn(rx,r'\g<1>VzIcons.Mail\g<2>Color.White',s)
    if n!=1:
        # The description may span lines, but stay within the same row.
        out,n=re.subn(rx.replace('[^\\n]*?',r'(?:(?!SheetOptionRow)[\s\S])*?'),r'\g<1>VzIcons.Mail\g<2>Color.White',s)
    if n!=1: raise ValueError('Acao Enviar e-mail nao localizada.')
    return out

def artist(s):
    s=once(s,'ytSubscribed = state.isSubscribedYouTube,','ytSubscribed = VzAuth.subscriptions[state.artistId] == true,')
    return once(s,'onYtClick = { onToggleYouTubeSubscribe() },','onYtClick = { VzAuth.openSubscribe(state.artistId) },')

def shorts(s):
    s=once(s,'var ytSubscribed by remember { mutableStateOf(false) }','val activeVideoId = state.items.getOrNull(pagerState.settledPage)?.id')
    s=once(s,'ytSubscribed = ytSubscribed,','ytSubscribed = activeVideoId?.let { VzAuth.subscriptions[it] } == true,')
    s=once(s,'onYtClick = { ytSubscribed = !ytSubscribed },','onYtClick = { VzAuth.openSubscribeFromVideo(activeVideoId) },')
    pattern=r'onClick\s*=\s*\{\s*if\s*\(!VzAuth\.isLoggedIn\)\s*\{\s*loginGateTitle\s*=\s*"[^"]*";\s*showLoginGate\s*=\s*true\s*\}\s*else\s*onToggleFavorite\(\)\s*\}'
    s,n=re.subn(pattern,'onClick = { VzAuth.openLike(activeVideoId) }',s)
    if n!=1: raise ValueError('Acao de curtida dos Shorts nao localizada.')
    return once(s,'icon = if (state.isFavorite) VzIcons.FavoriteFilled else VzIcons.FavoriteOutline,', 'icon = if (activeVideoId?.let { VzAuth.liked[it] } == true) VzIcons.FavoriteFilled else VzIcons.FavoriteOutline,')

def auth(s):
    if 'fun simulateLogin(' not in s: raise ValueError('Nao encontrei a versao antiga de VzAuth com login simulado.')
    return (BUNDLE/AUTH).read_text(encoding='utf-8')

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('projeto',type=Path); p.add_argument('--apply',action='store_true')
    a=p.parse_args(); root=a.projeto.expanduser().resolve()
    tasks={AUTH:auth,TEXT/'LinkifiedText.kt':mail,UI/'navigation/AppNavHost.kt':nav,
        UI/'screens/artist/ArtistScreen.kt':artist,UI/'screens/shorts/ShortsScreen.kt':shorts}
    builds=[Path('app')/n for n in ('build.gradle.kts','build.gradle') if (root/'app'/n).is_file()]
    if len(builds)!=1: p.exit(1,'Identifiquei zero ou mais de um Gradle em app/. Nenhum arquivo alterado.\n')
    tasks[builds[0]]=gradle
    changes={}; errors=[]
    for name,fn in tasks.items():
        try:
            file=root/name
            if file.resolve()!=file: raise ValueError('link simbolico recusado')
            before=file.read_bytes(); after=fn(before.decode('utf-8-sig').replace('\r\n','\n'))
            if b'\r\n' in before: after=after.replace('\n','\r\n')
            after=after.encode('utf-8')
            if before!=after: changes[name]=(before,after)
        except (ValueError,OSError) as exc: errors.append(f'{name}: {exc}')
    if errors: p.exit(1,'\n'.join(errors)+'\nNenhum arquivo alterado.\n')
    print('Checagem OK:')
    for name in changes: print(name)
    if not a.apply: print('Nada alterado. Use --apply para gravar.'); return
    backup=Path(tempfile.mkdtemp(prefix='.vztune-auth-backup-',dir=root))
    staged={}; written=[]
    try:
        for name,(before,after) in changes.items():
            dest=root/name
            if dest.read_bytes()!=before: raise ValueError(f'{name} mudou durante a checagem')
            old=backup/name; old.parent.mkdir(parents=True,exist_ok=True); old.write_bytes(before)
            with tempfile.NamedTemporaryFile(dir=dest.parent,prefix='.vztune-',delete=False) as tmp:
                staged[name]=Path(tmp.name); tmp.write(after)
            shutil.copymode(dest,staged[name])
        for name,tmp in staged.items(): os.replace(tmp,root/name); written.append(name)
    except (ValueError,OSError,KeyboardInterrupt) as exc:
        for name in reversed(written): shutil.copy2(backup/name,root/name)
        p.exit(1,f'Interrompido: {exc}. Backup: {backup}\n')
    finally:
        for tmp in staged.values(): tmp.unlink(missing_ok=True)
    print(f'Aplicado. Backup: {backup}\nCompile e teste no Android antes de distribuir.')

if __name__=='__main__': main()
