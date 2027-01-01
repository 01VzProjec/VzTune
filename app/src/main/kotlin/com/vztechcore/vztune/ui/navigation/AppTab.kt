/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Person
import com.vztechcore.vztune.ui.icons.navigation.FeedFilled
import com.vztechcore.vztune.ui.icons.navigation.FeedOutline
import com.vztechcore.vztune.ui.icons.navigation.HomeFilled
import com.vztechcore.vztune.ui.icons.navigation.HomeOutline
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicFilled
import com.vztechcore.vztune.ui.icons.navigation.LibraryMusicOutline
import com.vztechcore.vztune.ui.icons.navigation.Search

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("Home", AppIcons.HomeFilled, AppIcons.HomeOutline),
    FEED("Feed", AppIcons.FeedFilled, AppIcons.FeedOutline),
    LIBRARY("Library", AppIcons.LibraryMusicFilled, AppIcons.LibraryMusicOutline),
    ACCOUNT("Account", AppIcons.Person, AppIcons.Person),
    SEARCH("Search", AppIcons.Search, AppIcons.Search),
}
