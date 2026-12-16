#!/usr/bin/env python3
# Fix: isLoginScreen estava declarado DEPOIS de isDetailScreen usar ele.
# Kotlin nao deixa usar variavel antes de criar, dai o erro:
#   Unresolved reference 'isLoginScreen'
# Esse script apaga a declaracao no lugar errado e cria de novo
# ANTES de isDetailScreen. Pode rodar quantas vezes quiser.
import pathlib, re, sys

def find_project():
    for c in [pathlib.Path.cwd(), pathlib.Path.cwd() / "VzTune"]:
        if (c / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt").exists():
            return c
    return None

def main():
    proj = find_project()
    if proj is None:
        print("Nao achei o projeto. Rode: cd /storage/emulated/0/VzTune  &&  python3 fix_login.py")
        sys.exit(1)
    nav = proj / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    text = nav.read_text(encoding="utf-8")

    # 1) Descobre como teu AppNavHost detecta a tela atual,
    # copiando o estilo da linha isTrackInfoScreen que ja existe.
    m_track = re.search(r"(?m)^[ \t]*val isTrackInfoScreen[^\n]*", text)
    if not m_track:
        print("FALHOU: nao achei val isTrackInfoScreen em AppNavHost.kt")
        sys.exit(1)
    track_line = m_track.group(0)
    if "=" not in track_line:
        print("FALHOU: linha isTrackInfoScreen sem =")
        sys.exit(1)
    rhs = track_line.split("=", 1)[1].strip().replace("TrackInfo", "Login")

    m_detail = re.search(r"(?m)^([ \t]*)val isDetailScreen[^\n]*", text)
    if not m_detail:
        print("FALHOU: nao achei val isDetailScreen em AppNavHost.kt")
        sys.exit(1)
    indent = m_detail.group(1) or "    "
    login_def = f"{indent}val isLoginScreen = {rhs}"

    # 2) Apaga TODA declaracao antiga de isLoginScreen (lugar errado / duplicada)
    text, n_removed = re.subn(r"(?m)^[ \t]*val isLoginScreen[^\n]*\n?", "", text)
    print(f"Removidas {n_removed} declaracao(oes) antiga(s) de isLoginScreen")

    # 3) Insere a declaracao ANTES de isDetailScreen
    text, n_ins = re.subn(
        r"(?m)^([ \t]*val isDetailScreen[^\n]*)",
        login_def + r"\n\1",
        text, count=1,
    )
    if n_ins != 1:
        print("FALHOU: nao consegui inserir antes de isDetailScreen")
        sys.exit(1)

    # 4) Garante que isDetailScreen usa isLoginScreen, sem duplicar
    def fix_detail(m):
        line = m.group(0)
        if "isLoginScreen" in line:
            return line
        return line + " || isLoginScreen"
    text = re.sub(r"(?m)^[ \t]*val isDetailScreen[^\n]*", fix_detail, text, count=1)

    nav.write_text(text, encoding="utf-8")
    print("OK: isLoginScreen agora esta ANTES de isDetailScreen")
    print("Pode compilar de novo: ./gradlew :app:assembleDebug")

if __name__ == "__main__":
    main()
