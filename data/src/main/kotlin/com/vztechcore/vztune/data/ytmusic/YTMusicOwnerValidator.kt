/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.ytmusic

object YTMusicOwnerValidator {

    fun isValidOwnerName(text: String?): Boolean = YTMusicTextUtils.isValidOwnerName(text)
}
