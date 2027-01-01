#!/usr/bin/env python3
"""
update_account_channel.py — Atualiza AccountScreen / AccountChannelScreen no VzTune:
1. fetchLiked() usa Auth.browseWebAuthenticated("VLLL") para corrigir o contador 0 em "Vídeos favoritados"
2. Adiciona ícone AppIcons.Edit2 (Edit 2 by Vlad Cristea, CC Attribution — https://www.svgrepo.com/svg/522525/edit-2/)
3. AccountChannelScreen:
   - Sem banner: avatar centralizado com nome e @handle abaixo
   - @handle em cinza normal (sem cor de destaque do avatar)
   - Descrição usando LinkifiedText (mesmo sistema de descrições e comentários dos Shorts)
   - Botão pílula branco "Gerenciar canal" com AppIcons.Edit2 (abre YouTube Studio ou YouTube no canal)
   - Menu de 3 pontinhos como ModalBottomSheet azul marinho (0xFF121829)
   - Sheet "Sobre o canal" azul marinho (0xFF121829), descrição com LinkifiedText,
     @handle e ID do canal em azul claro clicáveis para copiar,
     e "Avatar" / "Banner" separados com botões pílula só com dimensões

Uso:
  python3 update_account_channel.py
  (ou passe o caminho raiz do repositório como primeiro argumento)
"""

from pathlib import Path
import sys


EDIT2_ICON_KT = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Icon: Edit 2 by Vlad Cristea (SVG Repo, CC Attribution)
 * Source: https://www.svgrepo.com/svg/522525/edit-2/
 */

package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.AppIcons

val AppIcons.Edit2: ImageVector
    get() {
        val existing = cachedEdit2
        if (existing != null) return existing
        val built = ImageVector.Builder(
            name = "Edit2",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20.1497f, 7.93997f)
                lineTo(8.27971f, 19.81f)
                curveTo(7.21971f, 20.88f, 4.04971f, 21.3699f, 3.27971f, 20.6599f)
                curveTo(2.50971f, 19.9499f, 3.06969f, 16.78f, 4.12969f, 15.71f)
                lineTo(15.9997f, 3.84f)
                curveTo(16.5478f, 3.31801f, 17.2783f, 3.03097f, 18.0351f, 3.04019f)
                curveTo(18.7919f, 3.04942f, 19.5151f, 3.35418f, 20.0503f, 3.88938f)
                curveTo(20.5855f, 4.42457f, 20.8903f, 5.14781f, 20.8995f, 5.90463f)
                curveTo(20.9088f, 6.66146f, 20.6217f, 7.39189f, 20.0997f, 7.93997f)
                horizontalLineTo(20.1497f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(21f, 21f)
                horizontalLineTo(12f)
            }
        }.build()
        cachedEdit2 = built
        return built
    }

private var cachedEdit2: ImageVector? = null
"""


ACCOUNT_CHANNEL_SCREEN_KT = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.account.channel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.components.sheets.SheetContainerColor
import com.vztechcore.vztune.ui.components.text.LinkifiedText
import com.vztechcore.vztune.ui.components.text.copyToClipboard
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBack
import com.vztechcore.vztune.ui.icons.actions.Edit2
import com.vztechcore.vztune.ui.icons.actions.Info
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.icons.actions.SettingsGear
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.screens.account.buildResizeUrl

private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.12f)
private val MutedText = Color.White.copy(alpha = 0.68f)
private val LightBlueLink = Color(0xFF5AB0FF)
private val DarkBg = Color(0xFF0A0F1C)
private val ManageButtonInk = Color(0xFF0F172A)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountChannelScreen(
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val context = LocalContext.current
    val account by AccountRepo.account.collectAsState()

    val channelName = account.channelName?.takeIf { it.isNotBlank() }
        ?: Auth.channelName?.takeIf { it.isNotBlank() }
        ?: "Meu canal"
    val channelId = account.channelId?.takeIf { it.isNotBlank() }
        ?: Auth.channelId.orEmpty()
    val avatarUrl = account.avatarUrl?.takeIf { it.isNotBlank() }
        ?: Auth.channelAvatarUrl?.takeIf { it.isNotBlank() }
    val bannerUrl = account.bannerUrl?.takeIf { it.isNotBlank() }
        ?: Auth.channelBannerUrl?.takeIf { it.isNotBlank() }
    val handle = Auth.channelHandle?.takeIf { it.isNotBlank() }
        ?: ("@" + channelName.lowercase().replace(Regex("\\\\s+"), ""))
    val description = Auth.channelDescription?.takeIf { it.isNotBlank() }
        ?: "Nenhuma descrição adicionada ao canal."

    var showMoreSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var descriptionExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF101828), DarkBg, Color.Black),
                ),
            ),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppIcons.ArrowBack,
                            contentDescription = "Voltar",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenSearch) {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = "Pesquisar",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(onClick = { showMoreSheet = true }) {
                        Icon(
                            imageVector = AppIcons.MoreVert,
                            contentDescription = "Mais opções",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            if (bannerUrl != null) {
                item {
                    val bannerShape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .aspectRatio(16f / 5.2f)
                            .clip(bannerShape)
                            .background(CardSurface)
                            .border(BorderStroke(1.dp, CardBorder), bannerShape)
                            .clickable { viewerImageUrl = bannerUrl },
                    ) {
                        AsyncImage(
                            model = bannerUrl,
                            contentDescription = "Banner do canal",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(if (bannerUrl != null) 16.dp else 10.dp))
                if (bannerUrl == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(CardSurface)
                                .border(BorderStroke(2.dp, Color.White.copy(alpha = 0.22f)), CircleShape)
                                .clickable(enabled = avatarUrl != null) {
                                    avatarUrl?.let { viewerImageUrl = it }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatarUrl != null) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = channelName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = AppIcons.Person,
                                    contentDescription = null,
                                    tint = MutedText,
                                    modifier = Modifier.size(42.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = channelName,
                            color = Color.White,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = handle,
                            color = MutedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(CardSurface)
                                .border(BorderStroke(2.dp, Color.White.copy(alpha = 0.22f)), CircleShape)
                                .clickable(enabled = avatarUrl != null) {
                                    avatarUrl?.let { viewerImageUrl = it }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatarUrl != null) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = channelName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = AppIcons.Person,
                                    contentDescription = null,
                                    tint = MutedText,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = channelName,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = handle,
                                color = MutedText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    LinkifiedText(
                        text = description,
                        style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
                        color = MutedText,
                        maxLines = if (descriptionExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        onPlainClick = { descriptionExpanded = !descriptionExpanded },
                    )
                    if (!descriptionExpanded && description.length > 60) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "...mais",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { descriptionExpanded = true },
                        )
                    } else if (descriptionExpanded) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Mostrar menos",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { descriptionExpanded = false },
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable { openManageChannel(context, channelId) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Edit2,
                        contentDescription = null,
                        tint = ManageButtonInk,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Gerenciar canal",
                        color = ManageButtonInk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (showMoreSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                sheetState = sheetState,
                containerColor = SheetContainerColor,
                contentColor = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                ) {
                    SheetOptionRow(
                        icon = AppIcons.SettingsGear,
                        label = "Configurações gerais",
                        onClick = { showMoreSheet = false },
                    )
                    SheetOptionRow(
                        icon = AppIcons.Share,
                        label = "Compartilhar",
                        onClick = {
                            showMoreSheet = false
                            if (channelId.isNotBlank()) {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/channel/$channelId")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Compartilhar canal"))
                            }
                        },
                    )
                    SheetOptionRow(
                        icon = AppIcons.Info,
                        label = "Sobre o canal",
                        onClick = {
                            showMoreSheet = false
                            showAboutSheet = true
                        },
                    )
                }
            }
        }

        if (showAboutSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAboutSheet = false },
                sheetState = sheetState,
                containerColor = SheetContainerColor,
                contentColor = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = "Sobre o canal",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Descrição",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LinkifiedText(
                            text = description,
                            style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
                            color = MutedText,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Identificação",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Arroba:", color = MutedText, fontSize = 13.sp)
                            Text(
                                text = handle,
                                color = LightBlueLink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        copyToClipboard(context, handle, "Arroba copiado")
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                        if (channelId.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("ID do canal:", color = MutedText, fontSize = 13.sp)
                                Text(
                                    text = channelId,
                                    color = LightBlueLink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            copyToClipboard(context, channelId, "ID do canal copiado")
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    if (avatarUrl != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Avatar",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DimensionPillButton("900x900") {
                                    buildResizeUrl(avatarUrl, 900)?.let { openUrl(context, it) }
                                }
                                DimensionPillButton("512x512") {
                                    buildResizeUrl(avatarUrl, 512)?.let { openUrl(context, it) }
                                }
                            }
                        }
                    }

                    if (bannerUrl != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Banner",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DimensionPillButton("2560x1440") {
                                    buildResizeUrl(bannerUrl, 2560)?.let { openUrl(context, it) }
                                }
                                DimensionPillButton("1280x720") {
                                    buildResizeUrl(bannerUrl, 1280)?.let { openUrl(context, it) }
                                }
                            }
                        }
                    }
                }
            }
        }

        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )
    }
}

@Composable
private fun DimensionPillButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(CardSurface)
            .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun openManageChannel(context: Context, channelId: String) {
    val pm = context.packageManager
    val studioIntent = pm.getLaunchIntentForPackage("com.google.android.apps.youtube.creator")
    if (studioIntent != null) {
        studioIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(studioIntent)
            return
        }
    }

    val channelUrl = if (channelId.isNotBlank()) {
        "https://www.youtube.com/channel/$channelId"
    } else {
        "https://www.youtube.com"
    }

    val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse(channelUrl)).apply {
        setPackage("com.google.android.youtube")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(ytIntent) }.isSuccess) return

    openUrl(context, channelUrl)
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}
"""


def replace_once(content: str, old: str, new: str, label: str, path: Path) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"[{path}] Esperado 1 ocorrência de '{label}', encontrado {count}")
    return content.replace(old, new, 1)


def patch_cookie_account_repo(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt"
    text = p.read_text(encoding="utf-8")

    old_fn = """    private suspend fun fetchLiked(): Set<String> {
        val res = postInnerTube("browse", buildBody().apply { put("browseId", "VLLL") })
        return collectVideoIds(res)
    }"""

    new_fn = """    private suspend fun fetchLiked(): Set<String> {
        val webRes = Auth.browseWebAuthenticated("VLLL")
        val res = webRes ?: postInnerTube("browse", buildBody().apply { put("browseId", "VLLL") })
        val parsed = runCatching {
            YouTubePlaylistParser.parsePlaylistPage(res, ownerFallback = Auth.channelName.orEmpty())
        }.getOrNull()
        val parsedIds = parsed?.tracks?.map { it.id }?.toSet().orEmpty()
        return if (parsedIds.isNotEmpty()) parsedIds else collectVideoIds(res)
    }"""

    text = replace_once(text, old_fn, new_fn, "fetchLiked", p)
    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def write_edit2_icon(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/actions/Edit2.kt"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(EDIT2_ICON_KT, encoding="utf-8")
    print(f"OK: {p}")


def write_account_channel_screen(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/channel/AccountChannelScreen.kt"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(ACCOUNT_CHANNEL_SCREEN_KT, encoding="utf-8")
    print(f"OK: {p}")


def main() -> None:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(".").resolve()
    patch_cookie_account_repo(root)
    write_edit2_icon(root)
    write_account_channel_screen(root)
    print("\nTodos os arquivos foram atualizados com sucesso!")


if __name__ == "__main__":
    main()