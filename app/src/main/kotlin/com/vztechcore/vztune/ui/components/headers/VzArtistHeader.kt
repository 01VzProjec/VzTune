/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Renders the artist hero, verified audience stats, subscriptions, and shuffle.
package com.vztechcore.vztune.ui.components.headers

import com.vztechcore.vztune.ui.components.badges.VerifiedBadge
import com.vztechcore.vztune.ui.screens.artist.ArtistSubscriptionUi
import com.vztechcore.vztune.ui.screens.artist.ArtistUiState

import com.vztechcore.vztune.ui.components.subscribe.SubscribePlatform
import com.vztechcore.vztune.ui.components.subscribe.VzSubscribeButton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.vztechcore.vztune.ui.components.auth.VzAuth
import com.vztechcore.vztune.ui.components.auth.VzAuthGateSheet
import com.vztechcore.vztune.ui.components.auth.VzLoginExplainerSheet
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vztechcore.vztune.ui.components.feedback.fadeOutBottom
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import com.vztechcore.vztune.ui.icons.actions.MoreVert
import com.vztechcore.vztune.ui.icons.media.ArtistIcon
import com.vztechcore.vztune.ui.icons.player.Shuffle
import com.vztechcore.vztune.ui.screens.medialist.MediaListCircleButton

internal val ArtistActionHeight = 44.dp

// Camaleão desativado - sempre preto AMOLED. Mantido pra compatibilidade.
@Composable
fun rememberArtistAccent(thumbnailUrl: String?): Color = Color.Black

// Camaleão desativado - sempre preto sólido. Mantido pra compatibilidade.
@Composable
fun rememberArtistChameleonBrush(accent: Color): Brush =
    Brush.verticalGradient(listOf(Color.Black, Color.Black))

/**
 * Hero do artista como era antes: foto cheia em cima, nome e stats embaixo à esquerda,
 * botões pill embaixo: Seguir na esquerda, Aleatório na direita.
 * Fundo sempre preto AMOLED, sem camaleão.
 * Barra superior: Voltar na esquerda, 3 pontinhos (menu) na direita.
 */
@Composable
fun ArtistHeader(
    state: ArtistUiState,
    accent: Color,
    onBackClick: () -> Unit,
    onRandomClick: () -> Unit,
    onFollowClick: () -> Unit,
    onMoreClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    subscription: ArtistSubscriptionUi? = null,
) {
    val hasPlayableItems = state.topSongs.isNotEmpty() || state.livePerformances.isNotEmpty()
    val channelId = subscription?.channelId
    val count = state.subscribers?.trim()
        ?.replace(Regex("(?i)\\s*(?:de\\s+)?(?:inscrit[oa]s?|subscribers?)$"), "")
        ?.takeIf { it.any(Char::isDigit) && !it.contains('•') }
    var showLogin by remember { mutableStateOf(false) }
    var showExplainer by remember { mutableStateOf(false) }
    if (showLogin) VzAuthGateSheet(title = "Entre para se inscrever no YT Music", onDismiss = { showLogin = false }, onGoLogin = { showLogin = false; showExplainer = true })
    if (showExplainer) VzLoginExplainerSheet(onDismiss = { showExplainer = false })

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
    ) {
        // Foto quadrada 1:1, nunca esticada como retângulo
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            ArtistPhoto(imageUrl = state.thumbnailUrl, name = state.name)

            // Sombra em cima pra barra ficar legível
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                        )
                    )
            )

            // Barra superior: Voltar esquerda, 3 pontinhos direita
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MediaListCircleButton(VzIcons.ArrowBackIos, "Voltar", onBackClick)
                MediaListCircleButton(VzIcons.MoreVert, "Mais opções", onMoreClick)
            }

            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = state.name,
                        style = MaterialTheme.typography.displaySmall.copy(
                            letterSpacing = (-0.5).sp,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.45f),
                                offset = Offset(0f, 3f),
                                blurRadius = 12f,
                            ),
                        ),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    VerifiedBadge(state.verifiedKind, 20.dp, Modifier.padding(start = 4.dp))
                }
                state.monthlyListeners?.let { listeners ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = listeners,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Botões como era antes, mas com Seguir na esquerda e Aleatório na direita
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VzSubscribeButton(
                    platform = SubscribePlatform.ARTISTA,
                vzSubscribed = state.isFollowing,
                ytSubscribed = subscription?.subscribed,
                hasAccount = subscription?.hasAccount == true,
                checking = subscription?.checking == true,
                onRecheck = { subscription?.retry?.invoke() },
                onVzToggle = onFollowClick,
                onYtClick = { channelId?.let { VzAuth.openSubscribe(it) } },
                onNeedLogin = { showLogin = true },
                allowYouTube = channelId != null,
                count = count,
            )
            if (hasPlayableItems) {
                PillButton(
                    label = "Aleatório",
                    icon = VzIcons.Shuffle,
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    onClick = onRandomClick,
                )
            }
        }
    }
}

/**
 * Foto quadrada 1:1, FillBounds (esticada, sem zoom, sem cortar), com fade pra preto embaixo.
 * Sem foto, ícone grande no fundo preto.
 */
@Composable
private fun ArtistPhoto(imageUrl: String?, name: String) {
    if (imageUrl.isNullOrBlank()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = VzIcons.ArtistIcon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.12f),
                modifier = Modifier.size(140.dp),
            )
        }
        return
    }
    val context = LocalContext.current
    val request = remember(imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(400)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = name,
        contentScale = ContentScale.FillBounds,
        alignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .fadeOutBottom(fadeFraction = 0.55f),
    )
}

/** Pill com ícone + texto. Igual era antes. */
@Composable
private fun PillButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    borderColor: Color? = null,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .height(ArtistActionHeight)
            .clip(shape)
            .background(containerColor)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            fontWeight = FontWeight.Bold,
        )
    }
}
