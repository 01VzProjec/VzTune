/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.music

enum class VerifiedKind { NONE, VERIFIED, OFFICIAL_ARTIST }

fun VerifiedKind.mergeVerification(other: VerifiedKind): VerifiedKind = when {
    this == VerifiedKind.OFFICIAL_ARTIST || other == VerifiedKind.OFFICIAL_ARTIST -> VerifiedKind.OFFICIAL_ARTIST
    this == VerifiedKind.VERIFIED || other == VerifiedKind.VERIFIED -> VerifiedKind.VERIFIED
    else -> VerifiedKind.NONE
}
