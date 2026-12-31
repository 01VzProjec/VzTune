/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.navigation.HomeFilled
import com.vztechcore.vztune.ui.icons.navigation.HomeOutline
import com.vztechcore.vztune.ui.icons.player.PlayCircleFilled
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicFilled
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicOutline
import com.vztechcore.vztune.ui.icons.navigation.Search

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("Home", AppIcons.HomeFilled, AppIcons.HomeOutline),
    FEED("Feed", AppIcons.PlayCircleFilled, AppIcons.PlayCircleFilled),
    LIBRARY("Library", AppIcons.LibraryMusicFilled, AppIcons.LibraryMusicOutline),
    SEARCH("Search", AppIcons.Search, AppIcons.Search),
}
