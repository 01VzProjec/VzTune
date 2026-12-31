/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.text

import com.vztechcore.vztune.ui.components.auth.CommonCountryCodes
import com.vztechcore.vztune.ui.components.auth.CountryCallingCode
import com.vztechcore.vztune.ui.components.auth.fullInternationalNumber
import com.vztechcore.vztune.ui.components.auth.guessCountryForPhone
import com.vztechcore.vztune.ui.components.auth.whatsappDigits

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ContentCopy
import com.vztechcore.vztune.ui.icons.actions.Mail
import com.vztechcore.vztune.ui.icons.actions.OpenInNew
import com.vztechcore.vztune.ui.icons.actions.PersonAdd
import com.vztechcore.vztune.ui.icons.actions.WhatsApp

private const val LINK_TAG = "vz_link"
private val EmailNickColor = Color(0xFF5AB0FF)
private val PhoneColor = Color(0xFF3DDC84)
private val UrlColor = Color(0xFF2F6BFF)
private enum class LinkKind { EMAIL, NICK, PHONE, URL, HASHTAG }
private data class LinkSpan(val start: Int, val end: Int, val kind: LinkKind, val value: String)
private val UrlRegex = Regex("(?:https?://|www\\.)[^\\s<>\"'']+", RegexOption.IGNORE_CASE)
private val EmailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(?:\\.[A-Za-z0-9\\-]+)+")
private val PhoneRegex = Regex("(?:\\+\\d{1,3}\\s?|00\\d{1,3}\\s?|\\+55\\s?)?\\(\\d{2}\\)\\s?(?:\\d\\s)?\\d{4,5}-\\d{4}|(?:\\+|00)\\d{10,15}")
private val HashtagRegex = Regex("#[A-Za-z0-9_\u00C0-\u00FF]+")
private val NickRegex = Regex("(?<![A-Za-z0-9._%+\\-@])@[A-Za-z0-9_.\\-]{2,}")

private fun findLinks(text: String): List<LinkSpan> {
    val candidates = mutableListOf<Pair<LinkSpan, Int>>()
    UrlRegex.findAll(text).forEach { m ->
        val trimmed = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
        if (trimmed.length > 4) candidates.add(LinkSpan(m.range.first, m.range.first + trimmed.length, LinkKind.URL, trimmed) to 0)
    }
    EmailRegex.findAll(text).forEach { m -> candidates.add(LinkSpan(m.range.first, m.range.last + 1, LinkKind.EMAIL, m.value) to 1) }
    PhoneRegex.findAll(text).forEach { m -> candidates.add(LinkSpan(m.range.first, m.range.last + 1, LinkKind.PHONE, m.value) to 2) }
    HashtagRegex.findAll(text).forEach { m -> candidates.add(LinkSpan(m.range.first, m.range.last + 1, LinkKind.HASHTAG, m.value) to 4) }
    NickRegex.findAll(text).forEach { m ->
        val trimmed = m.value.trimEnd('.', '-')
        if (trimmed.length >= 3) candidates.add(LinkSpan(m.range.first, m.range.first + trimmed.length, LinkKind.NICK, trimmed) to 3)
    }
    val sorted = candidates.sortedWith(compareBy({ it.first.start }, { it.second }))
    val out = mutableListOf<LinkSpan>()
    var lastEnd = 0
    for ((span, _) in sorted) {
        if (span.start >= lastEnd) { out.add(span); lastEnd = span.end }
    }
    return out
}

private fun buildLinkedString(text: String): AnnotatedString {
    val links = findLinks(text)
    return buildAnnotatedString {
        var cursor = 0
        for (link in links) {
            if (link.start > cursor) append(text.substring(cursor, link.start))
            val style = when (link.kind) {
                LinkKind.EMAIL, LinkKind.NICK -> SpanStyle(color = EmailNickColor)
                LinkKind.PHONE -> SpanStyle(color = PhoneColor)
                LinkKind.URL -> SpanStyle(color = UrlColor, textDecoration = TextDecoration.Underline)
                LinkKind.HASHTAG -> SpanStyle(color = EmailNickColor)
            }
            val startIndex = length
            withStyle(style) { append(text.substring(link.start, link.end)) }
            addStringAnnotation(LINK_TAG, link.kind.name + "|" + link.value, startIndex, length)
            cursor = link.end
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}

fun copyToClipboard(context: Context, value: String, message: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("VzTune", value))
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

fun openUrlInBrowser(context: Context, url: String) {
    val full = if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) url else "https://$url"
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: ActivityNotFoundException) { Toast.makeText(context, "Nenhum navegador encontrado", Toast.LENGTH_SHORT).show() }
}

fun openEmailApp(context: Context, email: String) {
    try { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: ActivityNotFoundException) { Toast.makeText(context, "Nenhum app de e-mail encontrado", Toast.LENGTH_SHORT).show() }
}

fun openWhatsApp(context: Context, rawPhone: String, country: CountryCallingCode?) {
    val digits = whatsappDigits(rawPhone, country)
    if (digits.isEmpty()) { Toast.makeText(context, "Número inválido", Toast.LENGTH_SHORT).show(); return }
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: ActivityNotFoundException) { Toast.makeText(context, "WhatsApp não encontrado", Toast.LENGTH_SHORT).show() }
}

fun savePhoneNumber(context: Context, rawPhone: String, country: CountryCallingCode?) {
    val full = fullInternationalNumber(rawPhone, country)
    try {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, full)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) { Toast.makeText(context, "Nenhum app de contatos encontrado", Toast.LENGTH_SHORT).show() }
}

/**
 * Texto com links clicaveis:
 * - e-mail (azul claro): sheet "Enviar e-mail" / "Copiar e-mail". Ganha "Enviar e-mail".
 * - telefone (verde): sheet "Salvar número" (adivinha o pais, ou 00 + picker) / "Copiar" / "Abrir no WhatsApp".
 * - @usuario (azul claro): copia.
 * - #hashtag (azul claro): so cor, sem acao.
 * - site (azul escuro): sheet "Copiar" / "Abrir no navegador".
 */
@Composable
fun LinkifiedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = Color.White.copy(alpha = 0.7f),
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onPlainClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val annotated = remember(text) { buildLinkedString(text) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var sheetUrl by remember { mutableStateOf<String?>(null) }
    var sheetEmail by remember { mutableStateOf<String?>(null) }
    var sheetPhone by remember { mutableStateOf<String?>(null) }
    val currentPlainClick by rememberUpdatedState(onPlainClick)
    sheetUrl?.let { url -> UrlActionsSheet(url = url, onCopy = { copyToClipboard(context, url, "Link copiado") }, onOpen = { openUrlInBrowser(context, url) }, onDismiss = { sheetUrl = null }) }
    sheetEmail?.let { email -> EmailActionsSheet(email = email, onSend = { openEmailApp(context, email) }, onCopy = { copyToClipboard(context, email, "E-mail copiado") }, onDismiss = { sheetEmail = null }) }
    sheetPhone?.let { phone -> PhoneActionsSheet(phone = phone, onSave = { country -> savePhoneNumber(context, phone, country) }, onCopy = { country -> copyToClipboard(context, fullInternationalNumber(phone, country), "Número copiado") }, onWhatsApp = { country -> openWhatsApp(context, phone, country) }, onDismiss = { sheetPhone = null }) }
    Text(
        text = annotated, style = style, color = color, maxLines = maxLines, overflow = overflow,
        onTextLayout = { layout = it },
        modifier = modifier.pointerInput(annotated) {
            detectTapGestures { position ->
                val offset = layout?.getOffsetForPosition(position)
                val hit = offset?.let { annotated.getStringAnnotations(LINK_TAG, it, it).firstOrNull() }
                if (hit == null) { currentPlainClick?.invoke() } else {
                    val kind = hit.item.substringBefore("|")
                    val value = hit.item.substringAfter("|")
                    when (kind) {
                        LinkKind.EMAIL.name -> sheetEmail = value
                        LinkKind.NICK.name -> copyToClipboard(context, value, "Usuário copiado")
                        LinkKind.PHONE.name -> sheetPhone = value
                        LinkKind.URL.name -> sheetUrl = value
                        LinkKind.HASHTAG.name -> Unit
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UrlActionsSheet(url: String, onCopy: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(text = url, style = MaterialTheme.typography.bodySmall, color = UrlColor, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SheetOptionRow(icon = AppIcons.ContentCopy, label = "Copiar", onClick = { onCopy(); onDismiss() })
            SheetOptionRow(icon = AppIcons.OpenInNew, label = "Abrir no navegador", onClick = { onOpen(); onDismiss() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmailActionsSheet(email: String, onSend: () -> Unit, onCopy: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(text = email, style = MaterialTheme.typography.bodyMedium, color = EmailNickColor, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SheetOptionRow(icon = AppIcons.Mail, label = "Enviar e-mail", subtitle = "Abre seu app de e-mail", iconTint = Color.White, onClick = { onSend(); onDismiss() })
            SheetOptionRow(icon = AppIcons.ContentCopy, label = "Copiar e-mail", onClick = { onCopy(); onDismiss() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneActionsSheet(phone: String, onSave: (CountryCallingCode?) -> Unit, onCopy: (CountryCallingCode?) -> Unit, onWhatsApp: (CountryCallingCode?) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val guessed = remember(phone) { guessCountryForPhone(phone) }
    var selectedCountry by remember(phone) { mutableStateOf(guessed) }
    var showCountryPicker by remember { mutableStateOf(false) }
    val effectiveCountry = selectedCountry ?: guessed
    val needsPick = guessed == null && selectedCountry == null
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(text = phone, style = MaterialTheme.typography.bodyMedium, color = PhoneColor, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { showCountryPicker = !showCountryPicker }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = if (effectiveCountry != null) "País: " + effectiveCountry.name + " (+" + effectiveCountry.code + ")" else "País: 00 — toque para escolher", style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.Medium)
                    Text(text = if (effectiveCountry != null && guessed != null && selectedCountry == null) "Adivinhado pelo número / celular" else if (effectiveCountry != null) "Número completo: " + fullInternationalNumber(phone, effectiveCountry) else "Sem o país certo, o número pode ir errado", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
                }
                Spacer(Modifier.width(8.dp))
                Icon(AppIcons.OpenInNew, contentDescription = "Trocar país", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
            }
            if (showCountryPicker || needsPick) {
                Text(text = "Escolha o país", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                LazyColumn(Modifier.fillMaxWidth().height(220.dp)) {
                    items(CommonCountryCodes, key = { it.iso + it.code }) { country ->
                        Row(Modifier.fillMaxWidth().clickable { selectedCountry = country; showCountryPicker = false }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text = country.name + " (+" + country.code + ")", style = MaterialTheme.typography.bodyMedium, color = if (effectiveCountry?.iso == country.iso && effectiveCountry?.code == country.code) PhoneColor else Color.White, fontWeight = if (effectiveCountry?.iso == country.iso) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                            if (effectiveCountry?.iso == country.iso) { Text(text = "✓", color = PhoneColor, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            SheetOptionRow(icon = AppIcons.PersonAdd, label = "Salvar número", subtitle = if (effectiveCountry != null) "Salvar " + fullInternationalNumber(phone, effectiveCountry) + " nos contatos" else "Escolha o país primeiro", iconTint = PhoneColor, onClick = { if (effectiveCountry != null) { onSave(effectiveCountry); onDismiss() } else { showCountryPicker = true } })
            SheetOptionRow(icon = AppIcons.WhatsApp, label = "Abrir no WhatsApp", subtitle = "Conversar com esse número", iconTint = Color.Unspecified, onClick = { if (effectiveCountry != null) { onWhatsApp(effectiveCountry); onDismiss() } else { showCountryPicker = true } })
            SheetOptionRow(icon = AppIcons.ContentCopy, label = "Copiar número", subtitle = if (effectiveCountry != null) fullInternationalNumber(phone, effectiveCountry) else phone, onClick = { onCopy(effectiveCountry); onDismiss() })
        }
    }
}
