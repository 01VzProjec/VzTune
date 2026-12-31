/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Artist
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.ui.components.cards.ArtistCircleCard
import com.vztechcore.vztune.ui.components.feedback.Loading
import com.vztechcore.vztune.ui.components.rows.SheetOptionRow
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Share
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.media.ArtistIcon
import com.vztechcore.vztune.ui.icons.media.Groups

private val ProfileSheetColor = Color(0xFF121829)

/**
 * Menu de 3 pontinhos das telas de Canal e de Artista (sobe de baixo pra cima, igual aos outros).
 *
 * SO tem 2 linhas agora:
 *  - "Outros encontrados" (icone Groups) -> abre o segundo menu com tudo junto
 *  - "Compartilhar"
 *
 * Antes, a secao "Outros" (mesmo nome + relacionados) ficava DENTRO deste menu,
 * misturada, sem foto e limitada a 5. Agora ela mora so no segundo menu
 * (FoundProfilesSheet), com foto, nome e a fileira de relacionados.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileOptionsSheet(
    isYouTubeChannel: Boolean,
    foundCount: Int,
    isLoadingFound: Boolean,
    onFoundProfilesClick: () -> Unit,
    onShareClick: () -> Unit,
    onDismiss: () -> Unit,
    // Legado: nao usados mais. Mantidos pra nao quebrar quem ainda passa eles.
    // Relacionados + mesmo nome agora vivem em FoundProfilesSheet.
    relatedArtists: List<Artist> = emptyList(),
    foundArtists: List<Artist> = emptyList(),
    foundChannels: List<Artist> = emptyList(),
    onOtherProfileClick: (Artist) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ProfileSheetColor,
        contentColor = Color.White,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            SheetOptionRow(
                icon = AppIcons.Groups,
                label = "Outros encontrados",
                subtitle = when {
                    isLoadingFound -> "Procurando..."
                    foundCount > 0 -> "$foundCount com o mesmo nome"
                    else -> "Nenhum com o mesmo nome"
                },
                onClick = onFoundProfilesClick,
            )
            SheetOptionRow(
                icon = AppIcons.Share,
                label = "Compartilhar",
                onClick = {
                    onShareClick()
                    onDismiss()
                },
            )
        }
    }
}

/**
 * Segundo menu: "Outros encontrados".
 *  - "Com o mesmo nome": lista vertical, COM FOTO (circulo) + nome + tipo/inscritos.
 *  - "Relacionados": fileira horizontal de circulos com foto + nome (igual a da tela).
 * Sem foto = icone Person/Artist dentro do circulo, nunca circulo vazio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoundProfilesSheet(
    isYouTubeChannel: Boolean,
    profiles: List<Artist>,
    isLoading: Boolean,
    onProfileClick: (Artist) -> Unit,
    onDismiss: () -> Unit,
    relatedArtists: List<Artist> = emptyList(),
    onRelatedClick: (Artist) -> Unit = onProfileClick,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ProfileSheetColor,
        contentColor = Color.White,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(bottom = 24.dp),
        ) {
            item {
                Text(
                    text = "Outros encontrados",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            when {
                isLoading -> item {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Loading(Modifier.size(96.dp))
                    }
                }

                profiles.isEmpty() && relatedArtists.isEmpty() -> item {
                    Text(
                        text = "Nenhum outro perfil com o mesmo nome foi encontrado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }

                else -> {
                    if (profiles.isNotEmpty()) {
                        item {
                            Text(
                                text = "Com o mesmo nome",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                        items(profiles, key = { it.source.name + "_" + it.id }) { profile ->
                            FoundProfileRow(profile = profile, onClick = { onProfileClick(profile) })
                        }
                    }
                    if (relatedArtists.isNotEmpty()) {
                        item {
                            Text(
                                text = "Relacionados",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                            )
                        }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                            ) {
                                items(relatedArtists, key = { it.source.name + "_" + it.id }) { related ->
                                    ArtistCircleCard(
                                        name = related.name,
                                        verifiedKind = related.verifiedKind,
                                        imageUrl = related.thumbnailUrl,
                                        onClick = { onRelatedClick(related) },
                                        size = 96.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FoundProfileRow(profile: Artist, onClick: () -> Unit) {
    val kind = if (profile.source == Source.YOUTUBE) "Canal do YouTube" else "Artista do YT Music"
    val subtitle = listOfNotNull(kind, profile.subscribers?.takeIf { it.isNotBlank() }).joinToString(" • ")
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!profile.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = profile.thumbnailUrl,
                    contentDescription = profile.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp),
                )
            } else {
                Icon(
                    imageVector = if (profile.source == Source.YOUTUBE) AppIcons.Person else AppIcons.ArtistIcon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = profile.name,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
