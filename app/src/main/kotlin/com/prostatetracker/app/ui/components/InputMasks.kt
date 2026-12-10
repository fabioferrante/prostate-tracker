package com.prostatetracker.app.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Máscara visual para datas no formato `DD/MM/AAAA` a partir de até 8 dígitos (`DDMMAAAA`).
 *
 * Mantém um [OffsetMapping] bidirecional estrito para que o cursor nunca trave nem pule
 * incorretamente ao digitar, selecionar ou apagar caracteres.
 */
class DateMaskVisualTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text.take(MAX_DATE_DIGITS)
        val formatted = buildString(digits.length + 2) {
            for (index in digits.indices) {
                if (index == 2 || index == 4) {
                    append('/')
                }
                append(digits[index])
            }
        }

        val originalLength = digits.length
        val transformedLength = formatted.length

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, originalLength)
                val mapped = when {
                    clamped <= 2 -> clamped
                    clamped <= 4 -> clamped + 1
                    else -> clamped + 2
                }
                return mapped.coerceIn(0, transformedLength)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transformedLength)
                val mapped = when {
                    clamped <= 2 -> clamped
                    clamped == 3 -> 2
                    clamped <= 5 -> clamped - 1
                    clamped == 6 -> 4
                    else -> clamped - 2
                }
                return mapped.coerceIn(0, originalLength)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }

    private companion object {
        const val MAX_DATE_DIGITS = 8
    }
}

/**
 * Mantém apenas dígitos numéricos limitados aos 8 dígitos de uma data (`DDMMAAAA`).
 */
fun filterDateDigits(raw: String): String = raw.filter { it.isDigit() }.take(8)

/**
 * Converte [LocalDate] para os 8 dígitos `DDMMAAAA` (quando `monthFirst = false`)
 * ou `MMDDAAAA` (quando `monthFirst = true`), ou string vazia se `null`.
 */
fun formatLocalDateToDigits(date: LocalDate?, monthFirst: Boolean = false): String {
    if (date == null) return ""
    return if (monthFirst) {
        "%02d%02d%04d".format(Locale.US, date.monthValue, date.dayOfMonth, date.year)
    } else {
        "%02d%02d%04d".format(Locale.US, date.dayOfMonth, date.monthValue, date.year)
    }
}

private val STRICT_BR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.US).withResolverStyle(ResolverStyle.STRICT)

private val STRICT_US_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM/dd/uuuu", Locale.US).withResolverStyle(ResolverStyle.STRICT)

private val STRICT_ISO_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.US).withResolverStyle(ResolverStyle.STRICT)

/**
 * Faz o parse estrito de uma data a partir de 8 dígitos (`DDMMAAAA` ou `MMDDAAAA` conforme [monthFirst]),
 * aceitando também fallback `DD/MM/AAAA` (`MM/DD/AAAA` quando [monthFirst]) ou ISO `AAAA-MM-DD`.
 *
 * Valida rigorosamente o calendário (incluindo anos bissextos) e restringe o ano a `1900..2100`.
 */
fun parseMaskedDate(digitsOrIso: String, monthFirst: Boolean = false): LocalDate? {
    val trimmed = digitsOrIso.trim()
    if (trimmed.isEmpty()) return null

    val parsed: LocalDate? = when {
        trimmed.length == 8 && trimmed.all { it.isDigit() } -> {
            val first = trimmed.substring(0, 2).toInt()
            val second = trimmed.substring(2, 4).toInt()
            val year = trimmed.substring(4, 8).toInt()
            val day = if (monthFirst) second else first
            val month = if (monthFirst) first else second
            runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        else -> {
            val slashFormatter = if (monthFirst) STRICT_US_FORMATTER else STRICT_BR_FORMATTER
            runCatching { LocalDate.parse(trimmed, slashFormatter) }.getOrNull()
                ?: runCatching { LocalDate.parse(trimmed, STRICT_ISO_FORMATTER) }.getOrNull()
        }
    }

    return parsed?.takeIf { it.year in 1900..2100 }
}

/**
 * Filtra entrada decimal permitindo apenas dígitos (`0-9`) e no máximo um separador
 * decimal (`,` ou `.`), limitando a quantidade de casas decimais a [maxFractionDigits].
 */
fun filterDecimalInput(raw: String, maxFractionDigits: Int = 3): String {
    val safeMaxFraction = maxFractionDigits.coerceAtLeast(0)
    var hasSeparator = false
    var fractionCount = 0

    return buildString(raw.length) {
        for (ch in raw) {
            when {
                ch.isDigit() -> {
                    if (!hasSeparator) {
                        append(ch)
                    } else if (fractionCount < safeMaxFraction) {
                        append(ch)
                        fractionCount++
                    }
                }
                (ch == ',' || ch == '.') && !hasSeparator -> {
                    hasSeparator = true
                    if (safeMaxFraction > 0) {
                        append(ch)
                    }
                }
            }
        }
    }
}
