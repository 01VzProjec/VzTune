#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-2.py - VzTune: FIX BUILD ShortsScreen.kt:184 - virgula comida pelo comentario

ERRO QUE TU MANDOU:
  ShortsScreen.kt:184:41 Expecting an element
  ShortsScreen.kt:184:42 Expecting ','
  :app:kspDebugKotlin FAILED

CAUSA RAIZ (meu erro no script anterior, edit_shorts_single.py):
  Eu troquei:
    userScrollEnabled = !zoomed,
  por:
    userScrollEnabled = false // SINGLE: sem feed, nao vai p/ proximo / anterior,
  O // comenta TUDO ate o fim da linha, inclusive a virgula que ficou depois dele.
  Pro Kotlin a linha virou:
    userScrollEnabled = false
  sem virgula. Ai na linha seguinte:
    beyondViewportPageCount = 1,
  o compilador esperava uma virgula depois do argumento anterior e achou o '='
  na coluna 41 -> "Expecting an element" / "Expecting ','" na linha 184.

CORRECAO:
  Virgula ANTES do comentario, nunca depois:
    userScrollEnabled = false, // SINGLE: sem feed...
  Assim o Kotlin ve a virgula e ignora so o comentario.

O QUE ESSE SCRIPT FAZ (so conserta + garante o resto, sem mexer no ViewModel):
  1. ShortsScreen.kt: conserta a linha userScrollEnabled nos 3 estados possiveis:
       - original:  userScrollEnabled = !zoomed,
       - quebrada:  userScrollEnabled = false // SINGLE... , (virgula dentro do comentario)
       - quebrada2: userScrollEnabled = false // SINGLE... (sem virgula)
     -> vira: userScrollEnabled = false, // SINGLE...
     + garante: import VzDescriptionText, showDescription=true, ShortDescriptionText delega p/ VzDescriptionText
  2. LinkifiedText.kt: garante #hashtag (se ainda nao tiver)
  3. Cria VzDescription.kt se ainda nao existir
  4. ChannelAbout.kt: garante uso de VzDescriptionText (se ainda nao tiver)
  5. NAO mexe em ShortsViewModel.kt (deixa teu prefetch V2 / audio PT-BR do edit.py intacto)
  6. VERIFICA no fim: se a linha userScrollEnabled nao tiver "false," -> aborta com ERRO, nao deixa quebrado.

Uso na raiz do projeto:
  python3 edit-2.py --dry
  python3 edit-2.py
Idempotente: rodar 2x nao duplica, nao quebra de novo.
Base: sempre de acordo com o dump atual que tu mandar. Esse foi testado contra o dump do ShortsScreen.
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def read(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print("ERRO: nao achei " + rel); sys.exit(1)
    return p, open(p, encoding="utf-8").read()

def write(p, rel, s):
    if DRY:
        print("DRY - nao gravei " + rel); return
    open(p, "w", encoding="utf-8", newline="\n").write(s)
    print("GRAVADO: " + rel)

# ============ 1. ShortsScreen.kt - FIX PRINCIPAL ============
S_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
sp, ss = read(S_REL)
orig = ss

# --- 1a. FIX userScrollEnabled: troca a LINHA INTEIRA, virgula antes do comentario ---
# Pega qualquer linha que contenha userScrollEnabled e reescreve ela certa, mantendo indentacao.
m = re.search(r"(?m)^([ \t]*)userScrollEnabled.*$", ss)
if not m:
    print("ERRO: nao achei userScrollEnabled em " + S_REL)
    sys.exit(1)
indent = m.group(1)
fixed_line = indent + "userScrollEnabled = false, // SINGLE: sem feed, nao vai p/ proximo / anterior"
if m.group(0).strip() == fixed_line.strip():
    print("OK - ja corrigido, pulei: " + S_REL + " : userScrollEnabled com virgula")
else:
    print("CORRIGINDO: " + S_REL + " : userScrollEnabled")
    print("  ANTES: " + m.group(0).strip())
    print("  DEPOIS: " + fixed_line.strip())
    ss = ss[:m.start()] + fixed_line + ss[m.end():]

# --- 1b. import VzDescriptionText ---
if "VzDescriptionText" not in ss:
    if "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser" in ss:
        ss = ss.replace(
            "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser",
            "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser\nimport com.vztechcore.vztune.ui.components.text.VzDescriptionText",
            1)
        print("OK - " + S_REL + " : import VzDescriptionText")
    else:
        mm = re.search(r"import com\.vztechcore\.vztune\.ui\.components\.text\.[^\n]+", ss)
        if mm:
            ss = ss.replace(mm.group(0), mm.group(0) + "\nimport com.vztechcore.vztune.ui.components.text.VzDescriptionText", 1)
            print("OK - " + S_REL + " : import VzDescriptionText (fallback)")
        else:
            print("AVISO: nao achei import de text em ShortsScreen, pulei import")
else:
    print("OK - ja tem, pulei: " + S_REL + " : import VzDescriptionText")

# --- 1c. showDescription comeca true (linha sem virgula depois, comentario seguro) ---
if "var showDescription by remember { mutableStateOf(true)" in ss:
    print("OK - ja aplicado, pulei: " + S_REL + " : descricao ja vem aberta")
elif "var showDescription by remember { mutableStateOf(false) }" in ss:
    ss = ss.replace(
        "var showDescription by remember { mutableStateOf(false) }",
        "var showDescription by remember { mutableStateOf(true) } // SINGLE: descricao ja vem aberta, fecha com X",
        1)
    print("OK - " + S_REL + " : descricao ja vem aberta")
else:
    print("AVISO: nao achei showDescription em " + S_REL + ", pulei (verifica manual)")

# --- 1d. ShortDescriptionText delega p/ VzDescriptionText (so a DEFINICAO, a ultima) ---
if "VzDescriptionText(text = text)" in ss and "private fun ShortDescriptionText" in ss:
    print("OK - ja aplicado, pulei: " + S_REL + " : ShortDescriptionText ja delega")
elif "private fun ShortDescriptionText" in ss:
    start = ss.rfind("private fun ShortDescriptionText")
    comp_start = ss.rfind("@Composable", 0, start)
    if comp_start == -1:
        comp_start = start
    brace_start = ss.find("{", start)
    depth = 0
    end_idx = -1
    for _i in range(brace_start, len(ss)):
        if ss[_i] == "{":
            depth += 1
        elif ss[_i] == "}":
            depth -= 1
            if depth == 0:
                end_idx = _i
                break
    if end_idx != -1:
        new_func = """@Composable
private fun ShortDescriptionText(text: String) {
    // Antes: regex proprio so p/ hashtag + URL direto. Agora: mesmo sistema do canal.
    // URL marinho + sheet, email/nick azul claro copia, telefone verde copia WhatsApp.
    VzDescriptionText(text = text)
}
"""
        ss = ss[:comp_start] + new_func + ss[end_idx+1:]
        print("OK - " + S_REL + " : ShortDescriptionText delega p/ VzDescriptionText")
    else:
        print("AVISO: nao consegui delimitar ShortDescriptionText, pulei")
else:
    print("AVISO: nao achei ShortDescriptionText em ShortsScreen")

# --- 1e. VERIFICACAO FINAL: a linha tem que ter "false," antes do comentario ---
mm2 = re.search(r"(?m)^.*userScrollEnabled.*$", ss)
if mm2:
    line = mm2.group(0)
    if "userScrollEnabled = false," in line:
        print("VERIFICADO: " + S_REL + " : linha certa -> " + line.strip())
    else:
        print("ERRO FATAL: linha userScrollEnabled ainda sem virgula: " + line)
        print("Nao gravei nada de ShortsScreen pra nao deixar quebrado.")
        sys.exit(1)
if ss != orig:
    write(sp, S_REL, ss)
else:
    print("OK - nada mudou em " + S_REL)

# ============ 2. LinkifiedText.kt - garante hashtag ============
LINK_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/LinkifiedText.kt"
lp, ls = read(LINK_REL)
orig2 = ls
if "HASHTAG" not in ls:
    def rep(old, new, name):
        global_ls = None
        return None
    # Faz na mao com replaces simples, cada um checado
    if "private enum class LinkKind { EMAIL, NICK, PHONE, URL }" in ls:
        ls = ls.replace("private enum class LinkKind { EMAIL, NICK, PHONE, URL }",
                        "private enum class LinkKind { EMAIL, NICK, PHONE, URL, HASHTAG }", 1)
        print("OK - " + LINK_REL + " : enum ganha HASHTAG")
    if "HashtagRegex" not in ls and "// @nick so vale" in ls:
        ls = ls.replace("// @nick so vale",
                        "// #hashtag: mesma cor do nick, sem acao. Nao pega # dentro de URL (prioridade menor).\nprivate val HashtagRegex = Regex(\"#[A-Za-z0-9_\\u00C0-\\u00FF]+\")\n// @nick so vale", 1)
        print("OK - " + LINK_REL + " : HashtagRegex")
    if "LinkKind.HASHTAG" not in ls:
        if "    NickRegex.findAll(text).forEach { m ->" in ls:
            ls = ls.replace("    NickRegex.findAll(text).forEach { m ->",
                            "    HashtagRegex.findAll(text).forEach { m ->\n        candidates.add(LinkSpan(m.range.first, m.range.last + 1, LinkKind.HASHTAG, m.value) to 4)\n    }\n    NickRegex.findAll(text).forEach { m ->", 1)
            print("OK - " + LINK_REL + " : findLinks ganha hashtag")
        if "LinkKind.URL -> SpanStyle(color = UrlColor" in ls:
            ls = ls.replace("LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)",
                            "LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)\n                LinkKind.HASHTAG -> SpanStyle(color = EmailNickColor)", 1)
            print("OK - " + LINK_REL + " : buildLinkedString hashtag cor")
        if "LinkKind.URL.name -> sheetUrl = value" in ls:
            ls = ls.replace("LinkKind.URL.name -> sheetUrl = value",
                            "LinkKind.URL.name -> sheetUrl = value\n                        LinkKind.HASHTAG.name -> Unit", 1)
            print("OK - " + LINK_REL + " : click hashtag ignora")
    if ls != orig2:
        write(lp, LINK_REL, ls)
else:
    print("OK - ja aplicado, pulei: " + LINK_REL + " : HASHTAG ja existe")

# ============ 3. VzDescription.kt - cria se nao existir ============
VZ_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzDescription.kt"
vz_path = os.path.join(ROOT, VZ_REL)
if os.path.exists(vz_path):
    print("OK - ja existe, pulei: " + VZ_REL)
else:
    vz_code = """package com.vztechcore.vztune.ui.components.text

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close

/**
 * VzDescription - componente compartilhado de descricao.
 * Usa o MESMO sistema do canal (LinkifiedText):
 *  URL = azul marinho 0xFF2F6BFF, sheet Copiar / Abrir no navegador
 *  E-mail e @nick = azul claro 0xFF5AB0FF, clica -> copia
 *  Telefone / WhatsApp = verde 0xFF3DDC84, clica -> copia como WhatsApp
 *  #hashtag = azul claro, so cor
 */
@Composable
fun VzDescriptionText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.White.copy(alpha = 0.85f),
    maxLines: Int = Int.MAX_VALUE,
    onPlainClick: (() -> Unit)? = null,
) {
    LinkifiedText(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        onPlainClick = onPlainClick,
    )
}

@Composable
fun VzDescStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzDescriptionSheet(
    title: String,
    description: String,
    channelName: String = "",
    channelHandle: String? = null,
    channelAvatarUrl: String? = null,
    likeText: String? = null,
    viewText: String? = null,
    publishedText: String? = null,
    onClose: () -> Unit,
    onOpenChannel: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121829),
        contentColor = Color.White,
        scrimColor = Color.Transparent,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    Icon(VzIcons.Close, "Fechar descricao", tint = Color.White)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (channelName.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = onOpenChannel != null) { onOpenChannel?.invoke() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                        if (!channelAvatarUrl.isNullOrBlank()) {
                            AsyncImage(model = channelAvatarUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(channelName, style = MaterialTheme.typography.bodyLarge, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!channelHandle.isNullOrBlank()) {
                            Text(channelHandle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                        }
                    }
                }
            }
            if (likeText != null || viewText != null || publishedText != null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    VzDescStat(likeText ?: "\\u2014", "Marcacoes Gostei")
                    VzDescStat(viewText ?: "\\u2014", "Visualizacoes")
                    VzDescStat(publishedText ?: "\\u2014", "Atras")
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(12.dp)
            ) {
                VzDescriptionText(text = description)
            }
        }
    }
}
"""
    if not DRY:
        os.makedirs(os.path.dirname(vz_path), exist_ok=True)
        open(vz_path, "w", encoding="utf-8", newline="\n").write(vz_code)
    print("GRAVADO: " + VZ_REL + " (novo arquivo)")

# ============ 4. ChannelAbout.kt ============
CA_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ChannelAbout.kt"
cp, cs = read(CA_REL)
if "VzDescriptionText" not in cs:
    if "import com.vztechcore.vztune.ui.components.text.LinkifiedText" in cs:
        cs = cs.replace("import com.vztechcore.vztune.ui.components.text.LinkifiedText",
                        "import com.vztechcore.vztune.ui.components.text.VzDescriptionText", 1)
        cs = cs.replace("LinkifiedText(", "VzDescriptionText(", 1)
        write(cp, CA_REL, cs)
        print("OK - " + CA_REL + " : usa VzDescriptionText")
    else:
        print("AVISO: ChannelAbout sem LinkifiedText, pulei")
else:
    print("OK - ja aplicado, pulei: " + CA_REL)

print("")
print("=== FIM edit-2.py ===")
print("Nao mexi em ShortsViewModel.kt pra nao desfazer teu prefetch V2 / audio PT-BR do edit.py.")
print("Roda o build de novo: se der outro erro, manda o log com numero da linha que eu corrijo no edit-3.py.")
