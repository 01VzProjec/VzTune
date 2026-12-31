package com.vztechcore.vztune.ui.icons.actions

import androidx.compose.ui.graphics.vector.ImageVector
import com.vztechcore.vztune.ui.icons.AppIcons

// Convertido do SVG que tu mandou (exclamation-circle, afnizarnur / nataicons, MIT).
// viewBox 20x20 reescalado para o viewport 24 do AppIcons (x1.2).
// O anel usa evenodd no SVG; aqui os dois circulos giram em sentidos opostos
// (sweep 0 e sweep 1), entao o NonZero do AppIcons.icon() deixa o buraco certo.
val AppIcons.ExclamationCircle: ImageVector
    get() = AppIcons.icon(
        name = "ExclamationCircle",
        pathData = "M12 3.6a8.4 8.4 0 1 0 0 16.8 8.4 8.4 0 0 0 0-16.8zm-10.8 8.4a10.8 10.8 0 1 1 21.6 0 10.8 10.8 0 0 1-21.6 0zm12.012 4.8a1.2 1.2 0 0 1-1.2 1.2H12a1.2 1.2 0 1 1 0-2.4h.012a1.2 1.2 0 0 1 1.2 1.2zM13.2 7.2a1.2 1.2 0 1 0-2.4 0v6a1.2 1.2 0 1 0 2.4 0V7.2z"
    )
