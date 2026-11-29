#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-4.py - VzTune: FIX do ERRO FATAL falso no --dry + mesmo fix do edit-3.py

ERRO QUE TU MANDOU:
  VzDescription.kt:136:147 Unresolved reference 'fillMaxSize'.
  :app:compileDebugKotlin FAILED

CAUSA RAIZ (meu erro no edit_shorts_single.py / edit-2.py):
  No VzDescription.kt eu importei:
    import androidx.compose.foundation.layout.fillMaxWidth
  mas NAO importei:
    import androidx.compose.foundation.layout.fillMaxSize
  E na linha 136 eu uso:
    AsyncImage(..., modifier = Modifier.fillMaxSize())
    -> o 'fillMaxSize' comeca exatamente na coluna 147 dessa linha.
  Como os imports sao explicitos (nao tem `import ...layout.*`), o Kotlin nao acha
  o fillMaxSize e da "Unresolved reference".
  O edit-2.py nao corrigiu porque ele pulava a criacao com "ja existe, pulei" -
  o arquivo quebrado do primeiro script continuou la.

CORRECAO:
  Adicionar 1 linha de import, depois do fillMaxWidth:
    import androidx.compose.foundation.layout.fillMaxSize
  Nao precisa trocar nenhum codigo, o uso ja estava certo.

O QUE ERA O ERRO FATAL DO --dry (que tu mandou):
  NAO era erro do teu arquivo nem do build. Era bug MEU de verificacao:
    CORRIGINDO: ... adicionado import -> ele achou o fix, certo
    DRY - nao gravei ... -> certo, no --dry ele NAO pode gravar
    ERRO FATAL: ... ainda sem import -> ERRADO, falso alarme
  Por que: pra verificar eu relia o arquivo DO DISCO. Mas no --dry eu nao gravei,
  entao o disco ainda estava sem o import, e ele achou que o fix falhou.
  No modo normal (sem --dry) ele grava e depois le o disco, ai passa.
  No edit-4.py a verificacao olha o conteudo JA CORRIGIDO na memoria,
  nao o disco. No --dry nao vai mais dar ERRO FATAL.
  Ou seja: teu arquivo estava certo, o script que te assustou a toa.

O QUE ESSE SCRIPT FAZ:
  1. VzDescription.kt: se nao existir, cria ja CORRETO (com fillMaxSize).
     Se existir e faltar o import, adiciona o import (vale p/ versao do
     edit_shorts_single com fillMaxSize na linha 136 E p/ versao do edit-2.py
     com fillMaxSize na linha 127 - acha pelo conteudo, nao pela linha).
     Se ja tiver o import, pula.
  2. Re-garante o fix do edit-2.py em ShortsScreen.kt (virgula antes do // em
     userScrollEnabled), caso tu tenha voltado o arquivo do dump.
  3. Re-garante LinkifiedText hashtag + ChannelAbout VzDescriptionText.
  4. NAO mexe em ShortsViewModel.kt (deixa teu prefetch V2 / audio PT-BR do edit.py intacto).
  5. VERIFICA no fim: todo uso de Modifier.fillMaxSize tem que ter o import.

Uso na raiz do projeto:
  python3 edit-4.py --dry
  python3 edit-4.py
Idempotente: rodar 2x nao duplica o import.
Base: dump atual que tu mandar. Testado contra as 2 versoes do VzDescription.kt.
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

VZ_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzDescription.kt"
VZ_CODE_CORRETO = """package com.vztechcore.vztune.ui.components.text

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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

# ============ 1. VzDescription.kt - FIX PRINCIPAL ============
vz_path = os.path.join(ROOT, VZ_REL)
if not os.path.exists(vz_path):
    if not DRY:
        os.makedirs(os.path.dirname(vz_path), exist_ok=True)
        open(vz_path, "w", encoding="utf-8", newline="\n").write(VZ_CODE_CORRETO)
    print("GRAVADO: " + VZ_REL + " (criado ja correto, com import fillMaxSize)")
else:
    p, s = read(VZ_REL)
    orig = s
    if "import androidx.compose.foundation.layout.fillMaxSize" in s:
        print("OK - ja corrigido, pulei: " + VZ_REL + " : import fillMaxSize ja existe")
    else:
        # Usa fillMaxSize mas nao importou -> adiciona depois do fillMaxWidth se existir,
        # senao depois do primeiro import de layout.
        if "Modifier.fillMaxSize" not in s:
            print("AVISO: " + VZ_REL + " nao usa fillMaxSize, nada pra corrigir, pulei")
        elif "import androidx.compose.foundation.layout.fillMaxWidth" in s:
            s = s.replace(
                "import androidx.compose.foundation.layout.fillMaxWidth",
                "import androidx.compose.foundation.layout.fillMaxSize\nimport androidx.compose.foundation.layout.fillMaxWidth",
                1)
            print("CORRIGINDO: " + VZ_REL + " : adicionado import fillMaxSize depois do fillMaxWidth")
        else:
            m = re.search(r"import androidx\.compose\.foundation\.layout\.[^\n]+\n", s)
            if m:
                s = s[:m.end()] + "import androidx.compose.foundation.layout.fillMaxSize\n" + s[m.end():]
                print("CORRIGINDO: " + VZ_REL + " : adicionado import fillMaxSize (fallback)")
            else:
                print("ERRO: nao achei nenhum import de layout em " + VZ_REL)
                sys.exit(1)
        if s != orig:
            write(p, VZ_REL, s)
    # VERIFICACAO (CORRIGIDA no edit-4.py):
    # Antes eu relia o arquivo DO DISCO pra verificar. No --dry eu NAO gravo,
    # entao o disco ainda estava sem o import e ele gritava ERRO FATAL a toa.
    # Agora verifica na memoria (o conteudo ja corrigido), nao no disco.
    if "Modifier.fillMaxSize" in s and "import androidx.compose.foundation.layout.fillMaxSize" not in s:
        print("ERRO FATAL: " + VZ_REL + " ainda sem import fillMaxSize.")
        sys.exit(1)
    print("VERIFICADO: " + VZ_REL + " : uso de fillMaxSize tem import (verificado na memoria, nao no disco)")

# ============ 2. ShortsScreen.kt - re-garante fix do edit-2.py ============
S_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
sp, ss = read(S_REL)
orig_ss = ss
m = re.search(r"(?m)^([ \t]*)userScrollEnabled.*$", ss)
if m:
    indent = m.group(1)
    fixed_line = indent + "userScrollEnabled = false, // SINGLE: sem feed, nao vai p/ proximo / anterior"
    if m.group(0).strip() != fixed_line.strip():
        print("CORRIGINDO: " + S_REL + " : userScrollEnabled (virgula antes do //)")
        ss = ss[:m.start()] + fixed_line + ss[m.end():]
    else:
        print("OK - ja corrigido, pulei: " + S_REL + " : userScrollEnabled com virgula")
else:
    print("AVISO: nao achei userScrollEnabled em " + S_REL)
if "VzDescriptionText" not in ss:
    if "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser" in ss:
        ss = ss.replace(
            "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser",
            "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser\nimport com.vztechcore.vztune.ui.components.text.VzDescriptionText", 1)
        print("OK - " + S_REL + " : import VzDescriptionText")
    else:
        print("AVISO: nao achei import de text em ShortsScreen, pulei import")
if "var showDescription by remember { mutableStateOf(true)" not in ss and "var showDescription by remember { mutableStateOf(false) }" in ss:
    ss = ss.replace(
        "var showDescription by remember { mutableStateOf(false) }",
        "var showDescription by remember { mutableStateOf(true) } // SINGLE: descricao ja vem aberta, fecha com X", 1)
    print("OK - " + S_REL + " : descricao ja vem aberta")
if "VzDescriptionText(text = text)" not in ss and "private fun ShortDescriptionText" in ss:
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
    VzDescriptionText(text = text)
}
"""
        ss = ss[:comp_start] + new_func + ss[end_idx+1:]
        print("OK - " + S_REL + " : ShortDescriptionText delega p/ VzDescriptionText")
if ss != orig_ss:
    write(sp, S_REL, ss)
else:
    print("OK - nada mudou em " + S_REL)

# ============ 3. LinkifiedText.kt - garante hashtag ============
LINK_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/LinkifiedText.kt"
lp, ls = read(LINK_REL)
if "HASHTAG" not in ls:
    if "private enum class LinkKind { EMAIL, NICK, PHONE, URL }" in ls:
        ls = ls.replace("private enum class LinkKind { EMAIL, NICK, PHONE, URL }",
                        "private enum class LinkKind { EMAIL, NICK, PHONE, URL, HASHTAG }", 1)
    if "HashtagRegex" not in ls and "// @nick so vale" in ls:
        ls = ls.replace("// @nick so vale",
                        "// #hashtag: mesma cor do nick, sem acao.\nprivate val HashtagRegex = Regex(\"#[A-Za-z0-9_\\u00C0-\\u00FF]+\")\n// @nick so vale", 1)
    if "LinkKind.HASHTAG" not in ls:
        if "    NickRegex.findAll(text).forEach { m ->" in ls:
            ls = ls.replace("    NickRegex.findAll(text).forEach { m ->",
                            "    HashtagRegex.findAll(text).forEach { m ->\n        candidates.add(LinkSpan(m.range.first, m.range.last + 1, LinkKind.HASHTAG, m.value) to 4)\n    }\n    NickRegex.findAll(text).forEach { m ->", 1)
        if "LinkKind.URL -> SpanStyle(color = UrlColor" in ls:
            ls = ls.replace("LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)",
                            "LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)\n                LinkKind.HASHTAG -> SpanStyle(color = EmailNickColor)", 1)
        if "LinkKind.URL.name -> sheetUrl = value" in ls:
            ls = ls.replace("LinkKind.URL.name -> sheetUrl = value",
                            "LinkKind.URL.name -> sheetUrl = value\n                        LinkKind.HASHTAG.name -> Unit", 1)
    write(lp, LINK_REL, ls)
    print("OK - " + LINK_REL + " : hashtag garantido")
else:
    print("OK - ja aplicado, pulei: " + LINK_REL + " : HASHTAG ja existe")

# ============ 4. ChannelAbout.kt ============
CA_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ChannelAbout.kt"
cp, cs = read(CA_REL)
if "VzDescriptionText" not in cs and "import com.vztechcore.vztune.ui.components.text.LinkifiedText" in cs:
    cs = cs.replace("import com.vztechcore.vztune.ui.components.text.LinkifiedText",
                    "import com.vztechcore.vztune.ui.components.text.VzDescriptionText", 1)
    cs = cs.replace("LinkifiedText(", "VzDescriptionText(", 1)
    write(cp, CA_REL, cs)
    print("OK - " + CA_REL + " : usa VzDescriptionText")
else:
    print("OK - ja aplicado, pulei: " + CA_REL)

print("")
print("=== FIM edit-4.py ===")
print("Nao mexi em ShortsViewModel.kt pra nao desfazer teu prefetch V2 / audio PT-BR do edit.py.")
print("Roda o build de novo: se der outro erro, manda o log com numero da linha que eu corrijo no edit-5.py.")
