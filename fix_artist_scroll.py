# fix_artist_scroll.py — corrige 1 linha em ArtistScreen.kt
# Como usar no Termux:
#   python3 fix_artist_scroll.py
# Ele procura o arquivo sozinho, troca a linha e salva.
import pathlib, sys

OLD = "    onChannelScrollSaved: (Int, Int, Int) -> Unit = {},"
NEW = "    onChannelScrollSaved: (Int, Int, Int) -> Unit = { _, _, _ -> },"

# Lugares onde o arquivo pode estar. O primeiro que existir ganha.
CANDIDATES = [
    pathlib.Path("VzTune/app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"),
    pathlib.Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"),
    pathlib.Path("/storage/emulated/0/VzTune/app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"),
    pathlib.Path("/home/runner/work/VzTune/VzTune/app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"),
]

target = None
for c in CANDIDATES:
    if c.exists():
        target = c
        break
if target is None:
    # Ultima tentativa: procura a partir da pasta atual
    found = list(pathlib.Path(".").rglob("ArtistScreen.kt"))
    if found:
        target = found[0]

if target is None:
    print("NAO ACHEI ArtistScreen.kt. Roda o script dentro da pasta do projeto VzTune.")
    sys.exit(1)

text = target.read_text(encoding="utf-8")
if NEW in text:
    print("Ja esta corrigido em:", target)
    sys.exit(0)
if OLD not in text:
    print("Linha nao encontrada em:", target)
    print("Procura por: onChannelScrollSaved")
    sys.exit(1)

text = text.replace(OLD, NEW)
target.write_text(text, encoding="utf-8")
print("CORRIGIDO:", target)
print("Antes:", OLD)
print("Depois:", NEW)
