/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.badges

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.core.domain.music.VerifiedKind
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.VerifiedArtist
import com.vztechcore.vztune.ui.icons.actions.VerifiedCheck

@Composable
fun VerifiedBadge(verifiedKind: VerifiedKind, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    if (verifiedKind == VerifiedKind.NONE) return
    Icon(
        imageVector = if (verifiedKind == VerifiedKind.OFFICIAL_ARTIST) AppIcons.VerifiedArtist else AppIcons.VerifiedCheck,
        contentDescription = if (verifiedKind == VerifiedKind.OFFICIAL_ARTIST) "Artista oficial" else "Canal verificado",
        tint = Color.Unspecified,
        modifier = modifier.size(size)
    )
}
