/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.account.channel

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.feedback.ImageViewerOverlay
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBack
import com.vztechcore.vztune.ui.icons.actions.Info
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.actions.OpenInNew
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.actions.SettingsGear
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.navigation.Search
import com.vztechcore.vztune.ui.screens.account.buildResizeUrl
import com.vztechcore.vztune.ui.screens.account.rememberAvatarAccentColor

private val CardSurface = Color.White.copy(alpha = 0.06f)
private val CardBorder = Color.White.copy(alpha = 0.10f)
private val MenuSurface = Color(0xFF1A1A1D)
private val MutedText = Color.White.copy(alpha = 0.68f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountChannelScreen(
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val account by AccountRepo.account.collectAsStateWithLifecycle()

    val channelId = account.channelId.orEmpty()
    val channelName = account.channelName?.takeIf { it.isNotBlank() } ?: "Meu canal"
    val handle = Auth.channelHandle?.takeIf { it.isNotBlank() }
        ?: "@${channelName.lowercase().replace(Regex("\\s+"), "")}"
    val bannerUrl = account.bannerUrl?.takeIf { it.isNotBlank() }
    val avatarUrl = account.avatarUrl?.takeIf { it.isNotBlank() }
    val description = Auth.channelDescription?.takeIf { it.isNotBlank() }
        ?: "Nenhuma descrição adicionada ao canal."
    val accentColor = rememberAvatarAccentColor(avatarUrl)

    var showMoreMenu by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (viewerImageUrl != null) Modifier.blur(16.dp) else Modifier),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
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
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = AppIcons.MoreVert,
                                contentDescription = "Mais opções",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = MenuSurface,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.SettingsGear,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Configurações gerais", color = Color.White, fontSize = 14.sp)
                                    }
                                },
                                onClick = { showMoreMenu = false },
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.Share,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Compartilhar", color = Color.White, fontSize = 14.sp)
                                    }
                                },
                                onClick = {
                                    showMoreMenu = false
                                    if (channelId.isNotBlank()) {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/channel/$channelId")
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Compartilhar canal"))
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.Info,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Sobre o canal", color = Color.White, fontSize = 14.sp)
                                    }
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showAboutSheet = true
                                },
                            )
                        }
                    }
                }
            }

            item {
                val bannerShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .aspectRatio(16f / 5.2f)
                        .clip(bannerShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF1F2937), Color(0xFF111827), Color(0xFF09090B)),
                            ),
                        )
                        .border(BorderStroke(1.dp, CardBorder), bannerShape)
                        .clickable(enabled = bannerUrl != null) {
                            bannerUrl?.let { viewerImageUrl = it }
                        },
                ) {
                    if (bannerUrl != null) {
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
                Spacer(Modifier.height(16.dp))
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
                            color = accentColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable { descriptionExpanded = !descriptionExpanded },
                ) {
                    Text(
                        text = description,
                        color = MutedText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        maxLines = if (descriptionExpanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!descriptionExpanded && description.length > 40) {
                        Text(
                            text = "...mais",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else if (descriptionExpanded) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Mostrar menos",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (showAboutSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAboutSheet = false },
                sheetState = sheetState,
                containerColor = MenuSurface,
                contentColor = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Sobre o canal",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Descrição", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(description, color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Identificação", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Arroba: $handle", color = MutedText, fontSize = 13.sp)
                        if (channelId.isNotBlank()) {
                            Text("ID do canal: $channelId", color = MutedText, fontSize = 13.sp)
                        }
                    }

                    if (avatarUrl != null || bannerUrl != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Imagens e proporções", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            if (avatarUrl != null) {
                                AboutLinkRow("Avatar (HD 900x900)") {
                                    buildResizeUrl(avatarUrl, 900)?.let { openUrl(context, it) }
                                }
                            }
                            if (bannerUrl != null) {
                                AboutLinkRow("Banner (2560px)") {
                                    buildResizeUrl(bannerUrl, 2560)?.let { openUrl(context, it) }
                                }
                                AboutLinkRow("Banner (1280px)") {
                                    buildResizeUrl(bannerUrl, 1280)?.let { openUrl(context, it) }
                                }
                            }
                        }
                    }

                    if (channelId.isNotBlank()) {
                        AboutLinkRow("Abrir canal no YouTube") {
                            openUrl(context, "https://www.youtube.com/channel/$channelId")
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
private fun AboutLinkRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardSurface)
            .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = AppIcons.OpenInNew,
            contentDescription = null,
            tint = MutedText,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}
