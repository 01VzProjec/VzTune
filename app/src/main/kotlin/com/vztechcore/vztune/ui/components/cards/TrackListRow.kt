/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vztechcore.vztune.core.domain.music.Track

@Composable
fun TrackListRow(
    track: Track,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
) {
    TrackRow(track = track, onClick = onClick, onMoreClick = onMoreClick, number = number, modifier = modifier)
}
