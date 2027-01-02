/*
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
import com.vztechcore.vztune.ui.components.auth.LocalAccountSetupSheet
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
    val sessionGen by Auth.sessionGeneration.collectAsState()
    val isLocalAccount = sessionGen >= 0L &&
        Auth.activeAccountType == Auth.AccountType.LOCAL &&
        Auth.activeAccountId == Auth.LOCAL_ACCOUNT_ID

    val channelName = if (isLocalAccount) {
        Auth.channelName?.takeIf { it.isNotBlank() } ?: "Conta local"
    } else {
        account.channelName?.takeIf { it.isNotBlank() }
            ?: Auth.channelName?.takeIf { it.isNotBlank() }
            ?: "Meu canal"
    }
    val channelId = if (isLocalAccount) {
        ""
    } else {
        account.channelId?.takeIf { it.isNotBlank() } ?: Auth.channelId.orEmpty()
    }
    val avatarUrl = if (isLocalAccount) {
        Auth.channelAvatarUrl?.takeIf { it.isNotBlank() }
    } else {
        account.avatarUrl?.takeIf { it.isNotBlank() }
            ?: Auth.channelAvatarUrl?.takeIf { it.isNotBlank() }
    }
    val bannerUrl = if (isLocalAccount) {
        null
    } else {
        account.bannerUrl?.takeIf { it.isNotBlank() }
            ?: Auth.channelBannerUrl?.takeIf { it.isNotBlank() }
    }
    val handle = if (isLocalAccount) {
        "Conta local"
    } else {
        Auth.channelHandle?.takeIf { it.isNotBlank() }
            ?: ("@" + channelName.lowercase().replace(Regex("\\s+"), ""))
    }
    val description = if (isLocalAccount) {
        "Perfil local salvo somente neste aparelho."
    } else {
        Auth.channelDescription?.takeIf { it.isNotBlank() }
            ?: "Nenhuma descrição adicionada ao canal."
    }

    var showMoreSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var showLocalSetupSheet by remember { mutableStateOf(false) }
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
                        .clickable {
                            if (isLocalAccount) showLocalSetupSheet = true
                            else openManageChannel(context, channelId)
                        }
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
                        text = if (isLocalAccount) "Editar conta local" else "Gerenciar canal",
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

        if (showLocalSetupSheet) {
            LocalAccountSetupSheet(
                onCreate = { name, uri ->
                    Auth.createOrUpdateLocalAccount(context, name, uri)
                    showLocalSetupSheet = false
                },
                onSkip = { showLocalSetupSheet = false },
                onGoYouTubeLogin = { showLocalSetupSheet = false },
            )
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
