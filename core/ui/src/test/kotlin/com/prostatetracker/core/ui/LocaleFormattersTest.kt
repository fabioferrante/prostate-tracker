package com.prostatetracker.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Testes unitários de formatação regional de datas e parsing decimal estrito (`LocaleFormatters`).
 */
class LocaleFormattersTest {

    private val ptBr = Locale.forLanguageTag("pt-BR")
    private val enUs = Locale.US
    private val enGb = Locale.UK
    private val enAu = Locale.forLanguageTag("en-AU")

    @Test
    fun `formatDate SHORT_NUMERIC respects pt-BR, en-US, en-GB and en-AU regional conventions`() {
        val date = LocalDate.of(2026, 12, 8)

        assertEquals("08/12/2026", LocaleFormatters.formatDate(date, ptBr, PtDateStyle.SHORT_NUMERIC))
        assertEquals("12/08/2026", LocaleFormatters.formatDate(date, enUs, PtDateStyle.SHORT_NUMERIC))
        assertEquals("08/12/2026", LocaleFormatters.formatDate(date, enGb, PtDateStyle.SHORT_NUMERIC))
        assertEquals("08/12/2026", LocaleFormatters.formatDate(date, enAu, PtDateStyle.SHORT_NUMERIC))
    }

    @Test
    fun `dateInputPattern and isMonthFirstDateLocale distinguish en-US from non-US English and pt-BR`() {
        assertFalse(LocaleFormatters.isMonthFirstDateLocale(ptBr))
        assertTrue(LocaleFormatters.isMonthFirstDateLocale(enUs))
        assertFalse(LocaleFormatters.isMonthFirstDateLocale(enGb))
        assertFalse(LocaleFormatters.isMonthFirstDateLocale(enAu))

        assertEquals("dd/MM/yyyy", LocaleFormatters.dateInputPattern(ptBr))
        assertEquals("MM/dd/yyyy", LocaleFormatters.dateInputPattern(enUs))
        assertEquals("dd/MM/yyyy", LocaleFormatters.dateInputPattern(enGb))
        assertEquals("dd/MM/yyyy", LocaleFormatters.dateInputPattern(enAu))
    }

    @Test
    fun `formatted SHORT_NUMERIC dates preserve exact LocalDate across locales without day-month swap`() {
        val sampleDates = listOf(
            LocalDate.of(2026, 1, 5),
            LocalDate.of(2026, 12, 8),
            LocalDate.of(2024, 2, 29),
            LocalDate.of(2025, 11, 3),
        )
        val locales = listOf(ptBr, enUs, enGb, enAu)

        for (locale in locales) {
            val pattern = LocaleFormatters.dateInputPattern(locale)
            val parser = DateTimeFormatter.ofPattern(pattern, locale)
            for (date in sampleDates) {
                val formatted = LocaleFormatters.formatDate(date, locale, PtDateStyle.SHORT_NUMERIC)
                val parsed = LocalDate.parse(formatted, parser)
                assertEquals(
                    "Round-trip falhou para locale=${locale.toLanguageTag()} e data=$date (texto=$formatted)",
                    date,
                    parsed,
                )
            }
        }
    }

    @Test
    fun `formatDate MEDIUM uses month-first only for month-first locales`() {
        val date = LocalDate.of(2026, 12, 8)
        val usMedium = LocaleFormatters.formatDate(date, enUs, PtDateStyle.MEDIUM)
        val gbMedium = LocaleFormatters.formatDate(date, enGb, PtDateStyle.MEDIUM)
        val ptMedium = LocaleFormatters.formatDate(date, ptBr, PtDateStyle.MEDIUM)

        assertEquals("Dec 08, 2026", usMedium)
        assertEquals("08 Dec 2026", gbMedium)
        assertTrue("Esperado '08 dez 2026' (case-insensitive), obtido '$ptMedium'", ptMedium.equals("08 dez 2026", ignoreCase = true))
    }

    @Test
    fun `parseLocalizedDecimal parses valid localized and ultrasensitive PSA values`() {
        assertEquals(BigDecimal("6.00"), LocaleFormatters.parseLocalizedDecimal("6,00", ptBr))
        assertEquals(BigDecimal("6.00"), LocaleFormatters.parseLocalizedDecimal("6.00", enUs))
        assertEquals(BigDecimal("6.00"), LocaleFormatters.parseLocalizedDecimal("6.00", ptBr))
        assertEquals(BigDecimal("0.005"), LocaleFormatters.parseLocalizedDecimal("0,005", ptBr))
        assertEquals(BigDecimal("0.005"), LocaleFormatters.parseLocalizedDecimal("0.005", enUs))
        assertEquals(BigDecimal("1234.56"), LocaleFormatters.parseLocalizedDecimal("1.234,56", ptBr))
        assertEquals(BigDecimal("1234.56"), LocaleFormatters.parseLocalizedDecimal("1,234.56", enUs))
        assertEquals(BigDecimal("0.5"), LocaleFormatters.parseLocalizedDecimal(",5", ptBr))
        assertEquals(BigDecimal("-1.25"), LocaleFormatters.parseLocalizedDecimal("  -1,25  ", ptBr))
        assertEquals(BigDecimal("42"), LocaleFormatters.parseLocalizedDecimal("42", enGb))
    }

    @Test
    fun `parseLocalizedDecimal strictly rejects empty, corrupted, ambiguous and non-finite inputs`() {
        val invalidInputs = listOf(
            "",
            "   ",
            "\t\n",
            "abc",
            "3.4ng/mL",
            "3,42%",
            "3 42",
            "1,2.3",
            "1.2,3",
            "1..2",
            "1,,2",
            "1.,2",
            "1,.2",
            "1.23.45",
            "1,23,45",
            "12,34.56",
            "3.",
            "3,",
            ".",
            ",",
            "+",
            "-",
            "+-1.2",
            "NaN",
            "nan",
            "Infinity",
            "-Infinity",
            "+Infinity",
            "1e5",
            "2E-3",
        )

        invalidInputs.forEach { raw ->
            assertNull("Entrada inválida deveria retornar null em pt-BR: '$raw'", LocaleFormatters.parseLocalizedDecimal(raw, ptBr))
            assertNull("Entrada inválida deveria retornar null em en-US: '$raw'", LocaleFormatters.parseLocalizedDecimal(raw, enUs))
        }
    }
}
