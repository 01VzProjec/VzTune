/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.core.domain.settings

/**
 * Preferred audio quality for streaming and downloads.
 * Maps internally to bitrate/format decisions in the player layer.
 */
enum class AudioQuality {
    LOW,
    MEDIUM,
    HIGH,
}
