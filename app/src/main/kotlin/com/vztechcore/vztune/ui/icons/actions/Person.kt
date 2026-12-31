/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.ui.icons.AppIcons

/**
 * Person (pessoa): cabeca + ombros, limpo, igual o do Material.
 * O desenho antigo tinha o corpo quebrado (parecia uma "mancha"/blob).
 */
val AppIcons.Person: ImageVector
    get() = AppIcons.icon(
        name = "Person",
        pathData = "M12,12c2.21,0,4-1.79,4-4s-1.79-4-4-4-4,1.79-4,4,1.79,4,4,4zm0,2c-2.67,0-8,1.34-8,4v2h16v-2c0-2.66-5.33-4-8-4z"
    )
