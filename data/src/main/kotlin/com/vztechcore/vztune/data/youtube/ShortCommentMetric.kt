/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.youtube

import java.util.Locale

private val fullShortMetric = Regex("""^([0-9]+|[0-9]{1,3}(?:[., ][0-9]{3})+)(?:\s+(?:coment[aá]rios?|comments?|respostas?|repl(?:y|ies)|likes?|curtidas?))?$""", RegexOption.IGNORE_CASE)
private val compactShortMetric = Regex("""^([0-9]+(?:[.,][0-9]+)?)\s*(milh(?:ão|ões|oes)|mil|mi|bi|k|m|b)(?:\s+(?:coment[aá]rios?|comments?|respostas?|repl(?:y|ies)|likes?|curtidas?))?$""", RegexOption.IGNORE_CASE)

internal fun parseShortMetric(value: String?): Long? {
    val text = value?.replace('\u00a0', ' ')?.replace('\u202f', ' ')?.trim() ?: return null
    fullShortMetric.matchEntire(text)?.let { return it.groupValues[1].filter { c -> c in '0'..'9' }.toLongOrNull() }
    val match = compactShortMetric.matchEntire(text) ?: return null
    val number = match.groupValues[1].replace(',', '.').toBigDecimalOrNull() ?: return null
    val scale = when (match.groupValues[2].lowercase(Locale.ROOT)) {
        "mil", "k" -> 1_000L
        "bi", "b" -> 1_000_000_000L
        else -> 1_000_000L
    }
    val total = number.multiply(scale.toBigDecimal())
    return total.takeIf { it <= Long.MAX_VALUE.toBigDecimal() }?.toLong()
}
