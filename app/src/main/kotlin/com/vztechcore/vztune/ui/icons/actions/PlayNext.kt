/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.ui.icons.AppIcons

/**
 * PlayNext: seta SOBE. A faixa vai ser a PROXIMA, ou seja, sobe pro topo da fila
 * (logo depois da atual). Nao confundir com AddToQueue, que DESCE pro final.
 * Antes os dois desenhos estavam trocados na fonte (nao no uso).
 */
val AppIcons.PlayNext: ImageVector
    get() = AppIcons.icon(
        name = "PlayNext",
        pathData = "M5.63,4.49Q5.45,4.55 5.3,4.7L2.7,7.3q-0.27,0.27-0.29,0.69T2.7,8.7q0.27,0.27 0.69,0.29T4.1,8.72L5,7.85V18Q5,18.43 5.29,18.71T6,19T6.71,18.71T7,18V7.85l0.9,0.87Q8.18,9 8.59,9T9.3,8.7Q9.58,8.42 9.58,8T9.3,7.3L6.7,4.7q-0.15,-0.15-0.33,-0.21T6,4.42T5.63,4.49Z M13,19q-0.42,0-0.71-0.29Q12,18.43 12,18t0.29-0.71T13,17h8q0.43,0 0.71,0.29T22,18t-0.29,0.71T21,19H13Zm0-6q-0.42,0-0.71-0.29Q12,12.43 12,12t0.29-0.71T13,11h8q0.43,0 0.71,0.29T22,12t-0.29,0.71T21,13H13Zm0-6q-0.42,0-0.71-0.29Q12,6.43 12,6t0.29-0.71T13,5h8q0.43,0 0.71,0.29T22,6T21.71,6.71T21,7H13Z"
    )
