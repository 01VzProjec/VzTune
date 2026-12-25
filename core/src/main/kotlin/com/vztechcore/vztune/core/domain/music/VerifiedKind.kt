package com.vztechcore.vztune.core.domain.music

enum class VerifiedKind { NONE, VERIFIED, OFFICIAL_ARTIST }

/** Prefer explicit artist verification over a standard verified badge. */
fun VerifiedKind.mergeVerification(other: VerifiedKind): VerifiedKind = when {
    this == VerifiedKind.OFFICIAL_ARTIST || other == VerifiedKind.OFFICIAL_ARTIST -> VerifiedKind.OFFICIAL_ARTIST
    this == VerifiedKind.VERIFIED || other == VerifiedKind.VERIFIED -> VerifiedKind.VERIFIED
    else -> VerifiedKind.NONE
}
