package com.prostatetracker.app

import androidx.compose.ui.text.AnnotatedString
import com.prostatetracker.app.ui.components.DateMaskVisualTransformation
import com.prostatetracker.app.ui.components.filterDateDigits
import com.prostatetracker.app.ui.components.filterDecimalInput
import com.prostatetracker.app.ui.components.formatLocalDateToDigits
import com.prostatetracker.app.ui.components.parseMaskedDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InputMasksTest {

    @Test
    fun `DateMaskVisualTransformation formats all lengths 0 to 8 and maintains strict bidirectional OffsetMapping`() {
        val transformation = DateMaskVisualTransformation()
        val expectedByInput = listOf(
            "" to "",
            "1" to "1",
            "15" to "15",
            "150" to "15/0",
            "1504" to "15/04",
            "15041" to "15/04/1",
            "150419" to "15/04/19",
            "1504196" to "15/04/196",
            "15041968" to "15/04/1968",
        )

        for ((raw, expectedFormatted) in expectedByInput) {
            val result = transformation.filter(AnnotatedString(raw))
            assertEquals("Formatted text mismatch for '$raw'", expectedFormatted, result.text.text)

            val origLen = raw.length
            val transLen = result.text.length
            val mapping = result.offsetMapping

            // originalToTransformed: bounds, monotonicity, and exact round-trip
            var prevMapped = -1
            for (o in 0..origLen) {
                val mapped = mapping.originalToTransformed(o)
                assertTrue("o=$o mapped=$mapped out of 0..$transLen for '$raw'", mapped in 0..transLen)
                assertTrue("o=$o not monotonic ($mapped < $prevMapped) for '$raw'", mapped >= prevMapped)
                assertEquals("Round-trip failed for '$raw' at o=$o", o, mapping.transformedToOriginal(mapped))
                prevMapped = mapped
            }

            // transformedToOriginal: bounds and monotonicity
            var prevOrig = -1
            for (t in 0..transLen) {
                val orig = mapping.transformedToOriginal(t)
                assertTrue("t=$t orig=$orig out of 0..$origLen for '$raw'", orig in 0..origLen)
                assertTrue("t=$t not monotonic ($orig < $prevOrig) for '$raw'", orig >= prevOrig)
                prevOrig = orig
            }
        }
    }

    @Test
    fun `DateMaskVisualTransformation safely truncates inputs longer than 8 characters`() {
        val transformation = DateMaskVisualTransformation()
        val result = transformation.filter(AnnotatedString("15041968999"))
        assertEquals("15/04/1968", result.text.text)
        assertEquals(10, result.offsetMapping.originalToTransformed(11))
        assertEquals(8, result.offsetMapping.transformedToOriginal(10))
    }

    @Test
    fun `filterDateDigits keeps only digits up to 8 characters`() {
        assertEquals("15041968", filterDateDigits("15/04/1968"))
        assertEquals("15041968", filterDateDigits("ab15-04-196899"))
        assertEquals("", filterDateDigits("abc///"))
    }

    @Test
    fun `formatLocalDateToDigits pads day month and year and handles null`() {
        assertEquals("05041968", formatLocalDateToDigits(LocalDate.of(1968, 4, 5)))
        assertEquals("31122026", formatLocalDateToDigits(LocalDate.of(2026, 12, 31)))
        assertEquals("", formatLocalDateToDigits(null))
    }

    @Test
    fun `parseMaskedDate validates strict calendar dates leap years and ISO fallback`() {
        // Valid 8-digit dates
        assertEquals(LocalDate.of(1968, 4, 15), parseMaskedDate("15041968"))
        assertEquals(LocalDate.of(2024, 2, 29), parseMaskedDate("29022024")) // leap year

        // Invalid calendar dates
        assertNull(parseMaskedDate("29022023")) // non-leap year
        assertNull(parseMaskedDate("31022024")) // Feb 31
        assertNull(parseMaskedDate("31042024")) // Apr 31
        assertNull(parseMaskedDate("00012024")) // day 00
        assertNull(parseMaskedDate("15132024")) // month 13

        // Year bounds (1900..2100)
        assertEquals(LocalDate.of(1900, 1, 1), parseMaskedDate("01011900"))
        assertEquals(LocalDate.of(2100, 12, 31), parseMaskedDate("31122100"))
        assertNull(parseMaskedDate("15041899"))
        assertNull(parseMaskedDate("15042101"))

        // ISO and BR formatted fallbacks
        assertEquals(LocalDate.of(1968, 4, 15), parseMaskedDate("1968-04-15"))
        assertEquals(LocalDate.of(1968, 4, 15), parseMaskedDate("15/04/1968"))
        assertNull(parseMaskedDate("2024-02-31"))

        // Incomplete or blank
        assertNull(parseMaskedDate(""))
        assertNull(parseMaskedDate("   "))
        assertNull(parseMaskedDate("1504196"))
    }

    @Test
    fun `formatLocalDateToDigits and parseMaskedDate support monthFirst for en-US vs dayFirst for pt-BR`() {
        val date = LocalDate.of(2026, 4, 15)

        // pt-BR / en-GB (day-first)
        assertEquals("15042026", formatLocalDateToDigits(date, monthFirst = false))
        assertEquals(date, parseMaskedDate("15042026", monthFirst = false))
        assertEquals(date, parseMaskedDate("15/04/2026", monthFirst = false))
        assertNull(parseMaskedDate("04152026", monthFirst = false)) // month 15 invalid

        // en-US (month-first)
        assertEquals("04152026", formatLocalDateToDigits(date, monthFirst = true))
        assertEquals(date, parseMaskedDate("04152026", monthFirst = true))
        assertEquals(date, parseMaskedDate("04/15/2026", monthFirst = true))
        assertEquals(date, parseMaskedDate("2026-04-15", monthFirst = true)) // ISO fallback preserved
        assertNull(parseMaskedDate("15042026", monthFirst = true)) // month 15 invalid in MM/dd/yyyy
        assertEquals(LocalDate.of(2024, 2, 29), parseMaskedDate("02292024", monthFirst = true))
        assertNull(parseMaskedDate("02292023", monthFirst = true))
    }

    @Test
    fun `filterDecimalInput allows digits single decimal separator and enforces max fraction digits`() {
        assertEquals("3,14", filterDecimalInput("3,14"))
        assertEquals("3.14", filterDecimalInput("3.14"))
        assertEquals("3,145", filterDecimalInput("3,14.5"))
        assertEquals("3.141", filterDecimalInput("3.14159", maxFractionDigits = 3))
        assertEquals("12,5", filterDecimalInput("abc12,5xyz"))
        assertEquals("0,01", filterDecimalInput("0,01,99", maxFractionDigits = 2))
        assertEquals("42", filterDecimalInput("42.99", maxFractionDigits = 0))
    }
}
