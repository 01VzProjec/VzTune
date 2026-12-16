# VzTube - Login WebView (SimpMusic) - edit.py
# Copyright (C) 2026 VzTechCore
# Uso: descompacte o ZIP na RAIZ do projeto VzTune (onde tem a pasta app/)
# e rode:  python3 edit.py
# O script e idempotente: pode rodar 2x sem duplicar nada.
import re
import shutil
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
AUTH_DST_REL = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzAuth.kt")
LOGIN_DST_REL = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzLoginWebView.kt")
ROUTES_REL = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/Routes.kt")
NAVHOST_REL = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt")
APP_REL = Path("app/src/main/kotlin/com/vztechcore/vztune/VzTuneApplication.kt")

def find_root():
    cands = [Path.cwd(), HERE, HERE.parent]
    # sobe ate 3 niveis a partir de cwd e de HERE
    for start in [Path.cwd(), HERE]:
        p = start
        for _ in range(4):
            cands.append(p)
            p = p.parent
    cands.append(Path("/storage/emulated/0/VzTune"))
    seen = []
    for c in cands:
        if c in seen:
            continue
        seen.append(c)
        if (c / NAVHOST_REL).exists():
            return c
        if (c / "app" / "src" / "main" / "kotlin" / "com" / "vztechcore" / "vztune" / "ui" / "navigation" / "AppNavHost.kt").exists():
            return c
    return Path.cwd()

def remove_extra_composable_blocks(text, route):
    """Mantem so o PRIMEIRO composable<Routes.X>. Remove os demais por contagem de chaves."""
    needle = f"composable<Routes.{route}>"
    idxs = [m.start() for m in re.finditer(re.escape(needle), text)]
    if len(idxs) <= 1:
        return text, len(idxs)
    # Remove de tras para frente para nao deslocar os indices anteriores
    for start in reversed(idxs[1:]):
        # Acha a linha onde comeca o composable (inicio da linha)
        line_start = text.rfind("\n", 0, start) + 1
        # Acha a primeira "{" depois do needle
        brace = text.find("{", start)
        if brace == -1:
            continue
        depth = 0
        i = brace
        in_str = False
        esc = False
        while i < len(text):
            ch = text[i]
            if in_str:
                if esc:
                    esc = False
                elif ch == "\\":
                    esc = True
                elif ch == '"':
                    in_str = False
            else:
                if ch == '"':
                    in_str = True
                elif ch == "{":
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    if depth == 0:
                        break
            i += 1
        end = i + 1
        # Come tambem a quebra de linha seguinte e linhas em branco
        while end < len(text) and text[end] in "\n\r":
            # so uma quebra, para nao comer o proximo composable
            end += 1
            break
        text = text[:line_start] + text[end:]
    return text, 1

def patch_routes(root):
    p = root / ROUTES_REL
    if not p.exists():
        print(f"[AVISO] Routes.kt nao achado: {p}")
        return
    t = p.read_text(encoding="utf-8")
    # Deduplica: remove todas, depois insere uma
    t2 = re.sub(r"[ \t]*@Serializable[ \t]+data[ \t]+object[ \t]+Login[ \t]*\n?", "", t)
    t2 = re.sub(r"[ \t]*data[ \t]+object[ \t]+Login[ \t]*\n?", "", t2)
    if "data object Login" not in t2:
        # Insere antes da ultima chave do arquivo (fechamento de object Routes)
        idx = t2.rstrip().rfind("}")
        if idx != -1:
            t2 = t2[:idx] + "    @Serializable data object Login\n" + t2[idx:]
    p.write_text(t2, encoding="utf-8")
    print(f"[OK] Routes.kt -> 1x data object Login (antes: {t.count('data object Login')})")

def patch_navhost(root):
    p = root / NAVHOST_REL
    if not p.exists():
        print(f"[AVISO] AppNavHost.kt nao achado: {p}")
        return
    t = p.read_text(encoding="utf-8")
    orig_login_count = t.count("composable<Routes.Login>")
    # 1) Remove TODAS as definicoes de isLoginScreen
    t, n_removed = re.subn(r"[ \t]*val isLoginScreen[^\n]*\n", "", t)
    # 2) Insere UMA definicao antes de val isDetailScreen
    m = re.search(r"^[ \t]*val isDetailScreen[^\n]*\n", t, flags=re.M)
    if m:
        t = t[:m.start()] + "    val isLoginScreen = backStackEntry?.destination?.hasRoute<Routes.Login>() == true\n" + t[m.start():]
    else:
        # Fallback: insere antes de val isShortsScreen
        m2 = re.search(r"^[ \t]*val isShortsScreen[^\n]*\n", t, flags=re.M)
        if m2:
            t = t[:m2.start()] + "    val isLoginScreen = backStackEntry?.destination?.hasRoute<Routes.Login>() == true\n" + t[m2.start():]
        else:
            print("[AVISO] Nao achei val isDetailScreen nem isShortsScreen no AppNavHost. isLoginScreen nao inserido.")
    # 3) Garante isDetailScreen inclui || isLoginScreen exatamente 1x
    lines = t.splitlines(keepends=True)
    for i, line in enumerate(lines):
        if "val isDetailScreen" in line and "=" in line:
            if "isLoginScreen" not in line:
                # Adiciona no fim da linha (antes do \n)
                stripped = line.rstrip("\r\n")
                lines[i] = stripped + " || isLoginScreen\n"
            break
    t = "".join(lines)
    # 4) Deduplica composable<Routes.Login>
    t, kept = remove_extra_composable_blocks(t, "Login")
    # 5) Se nao existe nenhum, insere UM antes de composable<Routes.Search>
    if "composable<Routes.Login>" not in t:
        block = (
            "                composable<Routes.Login> {\n"
            "                    ScreenSlideIn(fromLeft = false) {\n"
            "                        com.vztechcore.vztune.ui.components.text.VzLoginScreen(\n"
            "                            onBack = { navController.popBackStack() }\n"
            "                        )\n"
            "                    }\n"
            "                }\n"
            "\n"
        )
        m = re.search(r"^[ \t]*composable<Routes\.Search>", t, flags=re.M)
        if m:
            t = t[:m.start()] + block + t[m.start():]
        else:
            # Fallback: insere antes do primeiro composable<Routes.MediaList>
            m2 = re.search(r"^[ \t]*composable<Routes\.MediaList>", t, flags=re.M)
            if m2:
                t = t[:m2.start()] + block + t[m2.start():]
            else:
                print("[AVISO] Nao achei onde inserir composable<Routes.Login>. Faca manual.")
    p.write_text(t, encoding="utf-8")
    print(f"[OK] AppNavHost.kt -> isLoginScreen=1x, composable Login: {orig_login_count} -> {t.count('composable<Routes.Login>')} (removidas {n_removed} defs duplicadas)")

def patch_application(root):
    p = root / APP_REL
    if not p.exists():
        print(f"[AVISO] VzTuneApplication.kt nao achado, pulando.")
        return
    t = p.read_text(encoding="utf-8")
    if "VzAuth.init" not in t:
        if "import com.vztechcore.vztune.ui.components.text.VzAuth" not in t:
            # Insere import apos o primeiro import
            t = re.sub(r"(import [^\n]+\n)", r"\1import com.vztechcore.vztune.ui.components.text.VzAuth\n", t, count=1)
        if "playbackRecorder.start()" in t:
            t = t.replace("playbackRecorder.start()", "playbackRecorder.start()\n        VzAuth.init(this)")
        elif "super.onCreate()" in t:
            t = t.replace("super.onCreate()", "super.onCreate()\n        VzAuth.init(this)", 1)
        p.write_text(t, encoding="utf-8")
        print("[OK] VzTuneApplication.kt -> VzAuth.init(this) restaurado")
    else:
        print("[OK] VzTuneApplication.kt -> VzAuth.init ja existe")

def cleanup_old_duplicates(root):
    # Arquivos antigos que definiam as MESMAS funcoes que agora estao em VzAuth.kt / VzLoginWebView.kt
    # quebrariam o build com "duplicacao". Renomeia para .bak, nao apaga.
    base = root / "app/src/main/kotlin"
    if not base.exists():
        return
    targets = ["fun VzLoginScreen", "fun VzLoginExplainerSheet", "fun VzAuthGateSheet", "object VzAuth", "fun VzYouTubeActions"]
    for kt in base.rglob("*.kt"):
        if kt.resolve() in [(root / AUTH_DST_REL).resolve(), (root / LOGIN_DST_REL).resolve()]:
            continue
        try:
            txt = kt.read_text(encoding="utf-8", errors="ignore")
        except Exception:
            continue
        if any(x in txt for x in targets):
            bak = kt.with_suffix(".kt.bak")
            if not bak.exists():
                shutil.move(str(kt), str(bak))
                print(f"[OK] Duplicata antiga renomeada: {kt.relative_to(root)} -> {bak.name}")
            else:
                print(f"[AVISO] Duplicata antiga: {kt.relative_to(root)} (ja existe .bak, revise manual)")
        # Aviso sobre OAuth antigo em outros arquivos
        if "AuthorizationRequest" in txt or "Identity.getAuthorizationClient" in txt:
            print(f"[AVISO] OAuth antigo ainda em {kt.relative_to(root)} - revise/apague. O novo login NAO usa OAuth.")

def main():
    root = find_root()
    print(f"Projeto: {root}")
    print(f"Script: {HERE}")
    # 1) Copia os 2 arquivos novos (sobrescreve VzAuth.kt antigo com OAuth)
    # Procura tambem em subpastas, pq muito gerenciador de arquivos descompacta
    # criando uma pasta VzTube-WebViewLogin/ e o usuario so move o edit.py.
    def find_src(name):
        cands = [HERE / name, root / name, HERE / "VzTube-WebViewLogin" / name, root / "VzTube-WebViewLogin" / name]
        for c in cands:
            if c.exists():
                return c
        # Ultima tentativa: procura em qualquer subpasta (1 nivel)
        for parent in [HERE, root]:
            for sub in parent.glob("*"):
                if sub.is_dir() and (sub / name).exists():
                    return sub / name
        return HERE / name
    for src_name, dst_rel in [("VzAuth.kt", AUTH_DST_REL), ("VzLoginWebView.kt", LOGIN_DST_REL)]:
        src = find_src(src_name)
        dst = root / dst_rel
        if not src.exists():
            print(f"[ERRO] Falta {src_name}.")
            print(f"  Procurado em: {HERE / src_name}")
            print(f"  Procurado em: {HERE / 'VzTube-WebViewLogin' / src_name}")
            print(f"  Como arrumar rapido (Termux):")
            print(f"    cd {root}")
            print(f"    unzip -o /storage/emulated/0/Download/VzTube-WebViewLogin.zip")
            print(f"    ls -l VzAuth.kt VzLoginWebView.kt edit.py")
            print(f"    python3 edit.py")
            print(f"  Se o ZIP descompactou criando pasta, faz:")
            print(f"    cp VzTube-WebViewLogin/VzAuth.kt VzTube-WebViewLogin/VzLoginWebView.kt .")
            print(f"    python3 edit.py")
            sys.exit(1)
        print(f"[INFO] Achado {src_name} em: {src}")
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
        print(f"[OK] Copiado {src_name} -> {dst_rel}")
    patch_routes(root)
    patch_navhost(root)
    patch_application(root)
    cleanup_old_duplicates(root)
    # Verificacao final
    nav = (root / NAVHOST_REL).read_text(encoding="utf-8") if (root / NAVHOST_REL).exists() else ""
    routes = (root / ROUTES_REL).read_text(encoding="utf-8") if (root / ROUTES_REL).exists() else ""
    auth = (root / AUTH_DST_REL).read_text(encoding="utf-8") if (root / AUTH_DST_REL).exists() else ""
    print("\n--- VERIFICACAO ---")
    print(f"Routes Login: {routes.count('data object Login')} (esperado 1)")
    print(f"AppNavHost isLoginScreen: {nav.count('val isLoginScreen')} (esperado 1)")
    print(f"AppNavHost composable Login: {nav.count('composable<Routes.Login>')} (esperado 1)")
    print(f"VzAuth.kt tem OAuth? {'AuthorizationRequest' in auth or 'Identity.getAuthorizationClient' in auth} (esperado False)")
    print(f"VzAuth.kt tem WebView cookies? {'SAPISID' in auth and 'saveCookies' in auth} (esperado True)")
    if routes.count('data object Login') == 1 and nav.count('val isLoginScreen') == 1 and nav.count('composable<Routes.Login>') == 1:
        print("\nPRONTO. Agora: ./gradlew :app:assembleDebug  (ou Build no Android Studio)")
        print("Teste: Perfil/Conta -> Conectar conta -> loga na pagina do Google DENTRO do app.")
    else:
        print("\n[AVISO] Contagem fora do esperado. Me manda o print da verificacao que eu corrijo.")

if __name__ == "__main__":
    main()
