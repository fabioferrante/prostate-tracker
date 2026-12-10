package com.prostatetracker.core.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

enum class PtDateStyle {
    SHORT_NUMERIC,
    MEDIUM,
    MONTH_YEAR,
}

/**
 * Formatadores numéricos e temporais sensíveis ao `Locale` ativo (PT-BR, EN-US, EN-GB e outros).
 * - PT-BR: vírgula decimal (`3,42`, `21,1%`), data `14 nov 2026` / `14/11/2026`.
 * - EN-US: ponto decimal (`3.42`, `21.1%`), data `Nov 14, 2026` / `11/14/2026`.
 * - EN-GB / EN-AU e demais locales dia-primeiro: ponto decimal (`3.42`), data `14 Nov 2026` / `14/11/2026`.
 */
object LocaleFormatters {

    private val strictNumberRegex = Regex("^[+-]?(\\d+(\\.\\d+)?|\\.\\d+)$")
    private val groupingPtRegex = Regex("^[+-]?\\d{1,3}(\\.\\d{3})+,\\d+$")
    private val groupingEnRegex = Regex("^[+-]?\\d{1,3}(,\\d{3})+\\.\\d+$")
    private val monthFirstCountries = setOf("US", "PH", "FM", "MH", "PW", "AS", "GU", "MP", "PR", "VI", "UM")

    fun formatPsaValue(
        value: BigDecimal,
        locale: Locale = Locale.getDefault(),
        fractionDigits: Int = 2,
    ): String {
        val scaled = value.setScale(fractionDigits, RoundingMode.HALF_UP)
        val symbols = DecimalFormatSymbols.getInstance(locale)
        val pattern = if (fractionDigits > 0) "0.${"0".repeat(fractionDigits)}" else "0"
        val formatter = DecimalFormat(pattern, symbols).apply {
            roundingMode = RoundingMode.HALF_UP
            isGroupingUsed = false
        }
        return formatter.format(scaled)
    }

    fun formatSignedPsaDelta(
        value: BigDecimal,
        locale: Locale = Locale.getDefault(),
        fractionDigits: Int = 2,
    ): String {
        val formatted = formatPsaValue(value, locale, fractionDigits)
        return if (value.compareTo(BigDecimal.ZERO) > 0) "+$formatted" else formatted
    }

    fun formatPercent(
        value: BigDecimal,
        locale: Locale = Locale.getDefault(),
        fractionDigits: Int = 1,
    ): String {
        val formattedNumber = formatPsaValue(value, locale, fractionDigits)
        return "$formattedNumber%"
    }

    /**
     * Retorna `true` apenas para `en-US` e locales cuja convenção regional curta é mês-primeiro (`MM/dd/yyyy`).
     * Nunca assume que todo idioma inglês é mês-primeiro (`en-GB` e `en-AU` retornam `false`).
     */
    fun isMonthFirstDateLocale(locale: Locale = Locale.getDefault()): Boolean {
        if (locale.language.equals("pt", ignoreCase = true)) return false
        val country = locale.country.uppercase(Locale.ROOT)
        if (locale.language.equals("en", ignoreCase = true) && country == "US") return true
        if (country.isNotEmpty() && country in monthFirstCountries) return true

        val localizedShortPattern = runCatching {
            DateTimeFormatterBuilder.getLocalizedDateTimePattern(
                FormatStyle.SHORT,
                null,
                IsoChronology.INSTANCE,
                locale,
            )
        }.getOrNull() ?: return false

        // Ignora literais entre aspas simples ao inspecionar a ordem de mês (M/L) vs dia (d)
        val unquoted = localizedShortPattern.replace(Regex("'[^']*'"), "")
        val monthIndex = unquoted.indexOfFirst { it == 'M' || it == 'L' }
        val dayIndex = unquoted.indexOf('d')
        val yearIndex = unquoted.indexOfFirst { it == 'y' || it == 'u' }
        if (monthIndex < 0 || dayIndex < 0) return false
        // Formatos ano-primeiro (ex.: yyyy-MM-dd) não são mês-primeiro
        if (yearIndex in 0 until monthIndex) return false
        return monthIndex < dayIndex
    }

    /**
     * Retorna o padrão textual esperado para entrada/exibição numérica curta de datas:
     * `"MM/dd/yyyy"` para `en-US` e locales mês-primeiro; `"dd/MM/yyyy"` para `pt-BR`, `en-GB`, `en-AU`, etc.
     */
    fun dateInputPattern(locale: Locale = Locale.getDefault()): String =
        if (isMonthFirstDateLocale(locale)) "MM/dd/yyyy" else "dd/MM/yyyy"

    fun formatDate(
        date: LocalDate,
        locale: Locale = Locale.getDefault(),
        style: PtDateStyle = PtDateStyle.MEDIUM,
    ): String {
        val monthFirst = isMonthFirstDateLocale(locale)
        val pattern = when (style) {
            PtDateStyle.SHORT_NUMERIC -> dateInputPattern(locale)
            PtDateStyle.MEDIUM -> if (monthFirst) "MMM dd, yyyy" else "dd MMM yyyy"
            PtDateStyle.MONTH_YEAR -> "MMM yyyy"
        }
        val formatter = DateTimeFormatter.ofPattern(pattern, locale)
        return date.format(formatter).replace(".", "")
    }

    /**
     * Faz o parsing estrito de entrada decimal localizada (`TC-081`):
     * - Rejeita strings vazias, espaços internos, letras, caracteres especiais, múltiplos
     *   separadores inválidos, `NaN`, `Infinity` e notação científica.
     * - Aceita `,` ou `.` como separador decimal único (preservando precisão de PSA ultrassensível
     *   como `0.005` / `0,005` sem confundir 3 casas decimais com separador de milhar).
     * - Trata separadores de milhares apenas quando acompanhados de separador decimal inequívoco
     *   (`1.234,56` ou `1,234.56`), rejeitando formatos ambíguos/corrompidos como `1,2.3` ou `1..2`.
     */
    fun parseLocalizedDecimal(
        raw: String,
        locale: Locale = Locale.getDefault(),
    ): BigDecimal? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("NaN", ignoreCase = true)) return null
        if (trimmed.contains("Infinity", ignoreCase = true)) return null
        if (trimmed.any { it.isWhitespace() }) return null

        val localeDecimalSeparator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val hasComma = trimmed.contains(',')
        val hasDot = trimmed.contains('.')

        val normalized = when {
            hasComma && hasDot -> when {
                groupingPtRegex.matches(trimmed) -> trimmed.replace(".", "").replace(',', '.')
                groupingEnRegex.matches(trimmed) -> trimmed.replace(",", "")
                else -> return null
            }
            hasComma -> {
                if (trimmed.count { it == ',' } > 1) return null
                trimmed.replace(',', '.')
            }
            hasDot -> {
                if (trimmed.count { it == '.' } > 1) return null
                trimmed
            }
            localeDecimalSeparator != '.' && localeDecimalSeparator != ',' && trimmed.contains(localeDecimalSeparator) -> {
                if (trimmed.count { it == localeDecimalSeparator } > 1) return null
                trimmed.replace(localeDecimalSeparator, '.')
            }
            else -> trimmed
        }

        if (!strictNumberRegex.matches(normalized)) return null
        return runCatching { BigDecimal(normalized) }.getOrNull()
    }
}
