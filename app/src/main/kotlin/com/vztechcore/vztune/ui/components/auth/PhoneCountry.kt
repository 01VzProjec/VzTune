/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.auth

import java.util.Locale

/**
 * Adivinhar o pais do numero de WhatsApp.
 * Regra (na ordem):
 *  1. Comeca com + ou 00 + codigo conhecido -> usa esse codigo (ex: +55, 0055, 001).
 *     Se comeca com 00 mas o codigo nao bate com nenhum pais conhecido, devolve null
 *     pra pessoa escolher o pais certo no picker.
 *  2. Sem codigo (ex: (37) 9 9935-6789) -> usa o pais do celular (Locale) como palpite.
 *     No Brasil = +55. Se o Locale nao tiver pais, cai pra +55.
 *  3. Picker: lista curta dos paises mais comuns. Escolheu, usa ele.
 */
data class CountryCallingCode(
    val iso: String,
    val name: String,
    val code: String,
)

val CommonCountryCodes = listOf(
    CountryCallingCode("BR", "Brasil", "55"),
    CountryCallingCode("US", "Estados Unidos", "1"),
    CountryCallingCode("PT", "Portugal", "351"),
    CountryCallingCode("ES", "Espanha", "34"),
    CountryCallingCode("MX", "México", "52"),
    CountryCallingCode("AR", "Argentina", "54"),
    CountryCallingCode("CL", "Chile", "56"),
    CountryCallingCode("CO", "Colômbia", "57"),
    CountryCallingCode("PE", "Peru", "51"),
    CountryCallingCode("VE", "Venezuela", "58"),
    CountryCallingCode("FR", "França", "33"),
    CountryCallingCode("IT", "Itália", "39"),
    CountryCallingCode("DE", "Alemanha", "49"),
    CountryCallingCode("GB", "Reino Unido", "44"),
    CountryCallingCode("CA", "Canadá", "1"),
    CountryCallingCode("JP", "Japão", "81"),
    CountryCallingCode("KR", "Coreia do Sul", "82"),
    CountryCallingCode("IN", "Índia", "91"),
    CountryCallingCode("AO", "Angola", "244"),
    CountryCallingCode("MZ", "Moçambique", "258"),
)

fun guessCountryForPhone(rawPhone: String): CountryCallingCode? {
    val digits = rawPhone.filter { it.isDigit() }
    if (digits.isEmpty()) return null
    val trimmed = rawPhone.trim()
    if (trimmed.startsWith("+") || trimmed.startsWith("00")) {
        val withoutPrefix = when {
            trimmed.startsWith("+") -> digits
            else -> digits.removePrefix("00")
        }
        val match = CommonCountryCodes.sortedByDescending { it.code.length }
            .firstOrNull { withoutPrefix.startsWith(it.code) && withoutPrefix.length > it.code.length }
        return match
    }
    val localeIso = Locale.getDefault().country.uppercase(Locale.ROOT)
    return CommonCountryCodes.firstOrNull { it.iso == localeIso }
        ?: CommonCountryCodes.firstOrNull { it.iso == "BR" }
}

fun stripCountryCode(rawPhone: String, country: CountryCallingCode?): String {
    val digits = rawPhone.filter { it.isDigit() }
    if (digits.isEmpty()) return ""
    val trimmed = rawPhone.trim()
    if (country == null) return digits
    val withoutPrefix = when {
        trimmed.startsWith("+") -> digits
        trimmed.startsWith("00") -> digits.removePrefix("00")
        else -> digits
    }
    return if (withoutPrefix.startsWith(country.code)) withoutPrefix.removePrefix(country.code) else digits
}

fun fullInternationalNumber(rawPhone: String, country: CountryCallingCode?): String {
    if (country == null) return "+" + rawPhone.filter { it.isDigit() }
    val national = stripCountryCode(rawPhone, country).filter { it.isDigit() }
    return "+" + country.code + national
}

fun whatsappDigits(rawPhone: String, country: CountryCallingCode?): String =
    fullInternationalNumber(rawPhone, country).filter { it.isDigit() }
