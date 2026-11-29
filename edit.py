#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit_shorts_single.py - VzTune: SHORT UNICO + DESCRICAO JA ABERTA + LINKIFIED COMPARTILHADO
SO ADICIONA / AJUSTA, NAO APAGA NADA.

O que faz:
 1. LinkifiedText.kt: ganha #hashtag (azul claro, sem acao) sem perder URL / email / nick / telefone.
    Cores que ja existiam e sao mantidas:
      URL    = 0xFF2F6BFF azul marinho, clica -> sheet Copiar / Abrir no navegador
      EMAIL e @nick = 0xFF5AB0FF azul claro, clica -> copia
      PHONE  = 0xFF3DDC84 verde, clica -> copia como WhatsApp
      HASHTAG = 0xFF5AB0FF azul claro, clica -> nao faz nada (igual antes)
 2. Cria VzDescription.kt novo em ui/components/text/:
      VzDescriptionText(...) -> so chama LinkifiedText (mesmo sistema em todo lugar)
      VzDescriptionSheet(...) -> BottomSheet reutilizavel p/ Shorts, Videos, Musicas, Canais, Artistas
        titulo + canal + stats + descricao com LinkifiedText + botao fechar
 3. ShortsScreen.kt: MODO UNICO
      - VerticalPager userScrollEnabled = false -> nao da pra ir pro proximo / anterior
      - showDescription comeca true -> descricao ja vem aberta, da pra fechar normal
      - ShortDescriptionText passa a delegar p/ LinkifiedText (ganha email / nick / telefone / sheet de URL)
 4. ShortsViewModel.kt: prefetchAround vira no-op (sem feed, sem prefetch)
 5. ChannelAbout.kt: passa a usar VzDescriptionText (prova que e o mesmo componente)

Uso na raiz do projeto:
  python3 edit_shorts_single.py --dry
  python3 edit_shorts_single.py
Idempotente: se ja aplicou, pula.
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

def patch(path, rel, name, old, new):
    s = open(path, encoding="utf-8").read()
    if new in s:
        print("OK - ja aplicado, pulei: " + rel + " : " + name); return s
    if old not in s:
        print("AVISO: trecho nao achado em " + rel + " : " + name + " -> pulei, verifica manual"); return s
    s = s.replace(old, new, 1)
    print("OK - " + rel + " : " + name)
    if not DRY:
        open(path, "w", encoding="utf-8", newline="\n").write(s)
    return s

# ============ 1. LinkifiedText.kt - hashtag ============
LINK_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/LinkifiedText.kt"
lp, ls = read(LINK_REL)
if "HASHTAG" not in ls:
    # enum
    ls = patch(lp, LINK_REL, "enum ganha HASHTAG",
        "private enum class LinkKind { EMAIL, NICK, PHONE, URL }",
        "private enum class LinkKind { EMAIL, NICK, PHONE, URL, HASHTAG }")
    # regex hashtag
    ls = patch(lp, LINK_REL, "HashtagRegex",
        "// @nick so vale",
        "// #hashtag: mesma cor do nick, sem acao. Nao pega # dentro de URL (prioridade menor).\nprivate val HashtagRegex = Regex(\"#[A-Za-z0-9_\\u00C0-\\u00FF]+\")\n// @nick so vale")
    # findLinks: adiciona hashtags com prioridade 4
    ls = patch(lp, LINK_REL, "findLinks ganha hashtag",
        "    NickRegex.findAll(text).forEach { m ->",
        "    HashtagRegex.findAll(text).forEach { m ->\n        candidates.add(LinkSpan(m.range.first, m.range.last + 1, LinkKind.HASHTAG, m.value) to 4)\n    }\n    NickRegex.findAll(text).forEach { m ->")
    # buildLinkedString: estilo hashtag
    ls = patch(lp, LINK_REL, "buildLinkedString hashtag cor",
        "                LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)",
        "                LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)\n                LinkKind.HASHTAG -> SpanStyle(color = EmailNickColor)")
    # click: hashtag nao faz nada
    ls = patch(lp, LINK_REL, "click hashtag ignora",
        "                        LinkKind.URL.name -> sheetUrl = value",
        "                        LinkKind.URL.name -> sheetUrl = value\n                        LinkKind.HASHTAG.name -> Unit")
    # doc do componente
    ls = patch(lp, LINK_REL, "doc hashtag",
        " * - site (azul escuro): clicou, sobe menu",
        " * - #hashtag (azul claro): so cor, sem acao.\n * - site (azul escuro): clicou, sobe menu")
else:
    print("OK - ja aplicado, pulei: " + LINK_REL + " : HASHTAG ja existe")

# ============ 2. Cria VzDescription.kt ============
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
 *
 * Usa em: Descricao de Shorts, Videos, Musicas, Canais, Artistas, etc.
 * Nao duplica regex / cor / sheet em cada tela.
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

/** Uma linha de stat da descricao: valor em cima, label embaixo. */
@Composable
fun VzDescStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

/**
 * BottomSheet de descricao reutilizavel.
 * Shorts usa com showDescription=true inicial. Videos / Musicas / Canais usam do mesmo jeito,
 * so mudando titulo, stats e descricao. Fecha com X ou arrastando.
 */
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

# ============ 3. ShortsScreen.kt ============
S_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
sp, ss = read(S_REL)
# import VzDescription
if "VzDescriptionText" not in ss:
    # adiciona import depois do import de openUrlInBrowser
    if "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser" in ss:
        ss = patch(sp, S_REL, "import VzDescriptionText",
            "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser",
            "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser\nimport com.vztechcore.vztune.ui.components.text.VzDescriptionText")
    else:
        # fallback: primeiro import de components.text
        m = re.search(r"import com\.vztechcore\.vztune\.ui\.components\.text\.[^\n]+", ss)
        if m:
            ss = patch(sp, S_REL, "import VzDescriptionText fallback", m.group(0), m.group(0) + "\nimport com.vztechcore.vztune.ui.components.text.VzDescriptionText")
        else:
            print("AVISO: nao achei import de text em ShortsScreen, pulei import")
# showDescription comeca true
ss = patch(sp, S_REL, "descricao ja vem aberta",
    "var showDescription by remember { mutableStateOf(false) }",
    "var showDescription by remember { mutableStateOf(true) } // SINGLE: descricao ja vem aberta, fecha com X")
# VerticalPager sem scroll = modo unico
if "userScrollEnabled = false // SINGLE" in ss:
    print("OK - ja aplicado, pulei: " + S_REL + " : pager sem scroll")
elif "userScrollEnabled = !zoomed" in ss:
    ss = patch(sp, S_REL, "pager sem scroll = modo unico",
        "userScrollEnabled = !zoomed",
        "userScrollEnabled = false // SINGLE: sem feed, nao vai p/ proximo / anterior")
elif "userScrollEnabled" in ss:
    print("AVISO: userScrollEnabled ja diferente em ShortsScreen, verifica manual")
else:
    print("AVISO: nao achei userScrollEnabled em ShortsScreen")
# ShortDescriptionText delega p/ LinkifiedText (mantem assinatura, troca corpo)
# ATENCAO: tem 2 ocorrencias de ShortDescriptionText: a CHAMADA (ShortDescriptionText(descText))
# e a DEFINICAO (private fun ShortDescriptionText). So troca a DEFINICAO, a ultima.
if "VzDescriptionText(text = text)" in ss and "private fun ShortDescriptionText" in ss:
    print("OK - ja aplicado, pulei: " + S_REL + " : ShortDescriptionText ja delega")
elif "private fun ShortDescriptionText" in ss:
    start = ss.rfind("private fun ShortDescriptionText")
    comp_start = ss.rfind("@Composable", 0, start)
    if comp_start == -1:
        comp_start = start
    # fim da funcao por contagem de chaves a partir do primeiro { da definicao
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
    if comp_start != -1 and end_idx != -1:
        new_func = """@Composable
private fun ShortDescriptionText(text: String) {
    // Antes: regex proprio so p/ hashtag + URL direto. Agora: mesmo sistema do canal.
    // URL marinho + sheet, email/nick azul claro copia, telefone verde copia WhatsApp.
    VzDescriptionText(text = text)
}
"""
        new_ss = ss[:comp_start] + new_func + ss[end_idx+1:]
        if new_ss != ss:
            ss = new_ss
            if not DRY:
                open(sp, "w", encoding="utf-8", newline="\n").write(ss)
            print("OK - " + S_REL + " : ShortDescriptionText delega p/ VzDescriptionText")
        else:
            print("AVISO: ShortDescriptionText nao mudou")
    else:
        print("AVISO: nao consegui delimitar ShortDescriptionText, pulei")
else:
    print("AVISO: nao achei ShortDescriptionText em ShortsScreen")

# ============ 4. ShortsViewModel.kt - desliga prefetch ============
VM_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
vp, vs = read(VM_REL)
if "SINGLE: sem prefetch" not in vs:
    # prefetchAround vira no-op: insere return no inicio
    if "private fun prefetchAround(index: Int)" in vs:
        vs = patch(vp, VM_REL, "prefetchAround no-op",
            "private fun prefetchAround(index: Int) {",
            "private fun prefetchAround(index: Int) {\n        // SINGLE: sem feed, sem prefetch. So carrega o Short atual.\n        return")
    else:
        print("AVISO: nao achei prefetchAround em ViewModel")
else:
    print("OK - ja aplicado, pulei: " + VM_REL + " : prefetch desligado")

# ============ 5. ChannelAbout.kt - usa VzDescriptionText ============
CA_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ChannelAbout.kt"
cp, cs = read(CA_REL)
if "VzDescriptionText" not in cs:
    if "import com.vztechcore.vztune.ui.components.text.LinkifiedText" in cs:
        cs = patch(cp, CA_REL, "import VzDescriptionText",
            "import com.vztechcore.vztune.ui.components.text.LinkifiedText",
            "import com.vztechcore.vztune.ui.components.text.VzDescriptionText")
        cs = patch(cp, CA_REL, "ChannelAbout usa VzDescriptionText",
            "LinkifiedText(",
            "VzDescriptionText(")
    else:
        print("AVISO: ChannelAbout sem LinkifiedText, pulei")
else:
    print("OK - ja aplicado, pulei: " + CA_REL)

print("")
print("=== FIM ===")
if DRY:
    print("DRY-RUN ok. Roda sem --dry: python3 edit_shorts_single.py")
else:
    print("Aplicado. Testa: clica num Short -> abre so ele, sem swipe, descricao ja aberta, fecha com X.")
    print("Na descricao, testa: URL abre sheet Copiar / Abrir no navegador, email / @nick copia, telefone verde copia WhatsApp.")
