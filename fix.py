# FIX - Remove duplicacao de sessionForRepository() no VzAuth.kt
# Causa do erro: edit.py do v1 colocou 1x, edit.py do v2 colocou de novo.
# O Kotlin nao aceita 2 funcoes com mesmo nome + mesma assinatura.
# Esse fix mantem SO a primeira e apaga as outras, sem mexer em mais nada.
# Uso: copia fix.py pra raiz do projeto (onde tem app/) e roda: python3 fix.py
import pathlib, re
ROOT = pathlib.Path(__file__).parent
if not (ROOT / "app").exists():
    for parent in pathlib.Path(__file__).resolve().parents:
        if (parent / "app").exists():
            ROOT = parent; break

p = ROOT / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzAuth.kt"
if not p.exists():
    print(f"[ERRO] Nao achei: {p}")
    print("Copia fix.py pra raiz do VzTune (onde tem app/) e roda de novo.")
    raise SystemExit(1)

text = p.read_text(encoding="utf-8")

# Padrao: comentario /** ... */ opcional + a funcao inteira ate o } de fechamento
pattern = re.compile(
    r"[ \t]*\/\*\*[^*]*sessionForRepository[^*]*\*\/\s*"
    r"internal fun sessionForRepository\(\)[^\{]*\{.*?return s\.cookieHeader to s\.sapisid\s*\n\s*\}\s*"
    r"|"
    r"[ \t]*internal fun sessionForRepository\(\)[^\{]*\{.*?return s\.cookieHeader to s\.sapisid\s*\n\s*\}\s*",
    re.DOTALL
)

matches = list(pattern.finditer(text))
print(f"Achei {len(matches)}x sessionForRepository() em VzAuth.kt")
if len(matches) <= 1:
    print("Ja esta certo, so tem 1. Nada pra apagar.")
    raise SystemExit(0)

# Mantem a primeira, apaga as demais de tras pra frente (pra nao baguncar indice)
# Normaliza a primeira para a versao limpa, sem comentario duplicado
clean = "    internal fun sessionForRepository(): Pair<String, String>? {\n        val s = session ?: return null\n        return s.cookieHeader to s.sapisid\n    }\n"
# Remove todas as ocorrencias primeiro
for m in reversed(matches):
    text = text[:m.start()] + text[m.end():]
# Reinsere 1x logo depois da primeira ocorrencia de isSubscribed() - se achar, senao no fim do object
# Estrategia mais segura: insere apos o bloco isSubscribed
anchor = "    fun isSubscribed(id: String?): Boolean {\n        if (id.isNullOrBlank()) return false\n        return subscriptions[id] ?: false\n    }\n"
if anchor in text:
    text = text.replace(anchor, anchor + "\n" + clean, 1)
    print("[OK] Mantive 1x sessionForRepository() depois de isSubscribed()")
else:
    # Fallback: insere antes do ultimo } do arquivo
    text = text.rstrip()
    if text.endswith("}"):
        text = text[:-1].rstrip() + "\n\n" + clean + "}\n"
    print("[OK] Mantive 1x sessionForRepository() no fim do arquivo (anchor nao achado)")

p.write_text(text, encoding="utf-8")
# Confere
after = p.read_text(encoding="utf-8").count("fun sessionForRepository()")
print(f"Agora tem {after}x sessionForRepository() - tem que ser 1")
if after == 1:
    print("FIX aplicado. Rode: ./gradlew :app:assembleDebug")
else:
    print("[ERRO] Ainda nao ficou 1. Me manda o VzAuth.kt que eu vejo.")
