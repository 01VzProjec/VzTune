# FIX login topbar - VzTube
# O que faz:
# 1) Voltar usa VzIcons.ArrowBackIos (icone de verdade), nao texto "<"
# 2) Vice-versa vira SO simbolo, sem onClick, sem trocar WebView
# 3) Tira troca de WebView (stage / youtube.com) - deixa SO login do YT Music
# 4) Tira frase antiga "Faca login na pagina do Google, dentro do app. O VzTune nunca ve sua senha."
#    e coloca "Faca login no VzTube usando a pagina do Google"
# Uso: copia fix_login_topbar.py + VzLoginWebView.kt pra raiz do projeto (onde tem app/) e roda: python3 fix_login_topbar.py
import pathlib, shutil
ROOT = pathlib.Path(__file__).parent
if not (ROOT / "app").exists():
    for parent in pathlib.Path(__file__).resolve().parents:
        if (parent / "app").exists():
            ROOT = parent; break
SRC = pathlib.Path(__file__).parent / "VzLoginWebView.kt"
DST = ROOT / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzLoginWebView.kt"
if not SRC.exists():
    print("[ERRO] VzLoginWebView.kt novo nao achado ao lado do script. Copia os 2 arquivos juntos.")
    raise SystemExit(1)
if not DST.parent.exists():
    print(f"[ERRO] Pasta nao achada: {DST.parent}")
    raise SystemExit(1)
# Backup
if DST.exists():
    backup = DST.with_suffix(".kt.bak")
    shutil.copy2(DST, backup)
    print(f"[OK] Backup salvo em: {backup.name}")
shutil.copy2(SRC, DST)
print(f"[OK] VzLoginWebView.kt substituido em: {DST}")
# Confere
t = DST.read_text(encoding="utf-8")
checks = [
    ("ArrowBackIos", "Voltar usa ArrowBackIos" in t or "VzIcons.ArrowBackIos" in t),
    ("Sem texto '<' como botao", 'Text("<"' not in t),
    ("Vice-versa sem onClick de troca", "loadUrl(YOUTUBE_URL)" not in t and "stage = 1" not in t),
    ("Sem frase antiga", "O VzTune nunca ve sua senha" not in t and "O VzTube nunca" not in t),
    ("Frase nova", "Faca login no VzTube usando a pagina do Google" in t),
    ("So Music", "music.youtube.com" in t),
]
for label, ok in checks:
    print(f"  {'[OK]' if ok else '[FALHOU]'} {label}")
print()
print("Pronto. Rode: ./gradlew :app:assembleDebug")
print("Se der erro 'Unresolved reference: VzIcons', confere se o arquivo ui/icons/VzIcons.kt existe - no teu projeto ele existe (ArtistScreen ja usa VzIcons.ArrowBackIos).")
