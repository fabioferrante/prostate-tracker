package com.prostatetracker.core.model.personal

import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

class PersonalAttentionEvaluatorTest {

    @Test
    fun `default config is strictly disabled with null threshold and never defaults to 0_40`() {
        val defaultConfig = PersonalAttentionConfig()

        assertEquals("USER-INDICATOR-001", USER_INDICATOR_ID)
        assertFalse(defaultConfig.enabled)
        assertNull(defaultConfig.absoluteDeltaThresholdNgMl)
        assertFalse(defaultConfig.isActive)
    }

    @Test
    fun `inactive or unconfigured indicator produces zero matches even on large PSA jump`() {
        val exams = listOf(
            exam(id = "e1", date = LocalDate.of(2025, 1, 10), psa = "1.00"),
            exam(id = "e2", date = LocalDate.of(2025, 7, 10), psa = "5.00"),
        )

        val defaultEval = PersonalAttentionEvaluator.evaluate(PersonalAttentionConfig(), exams)
        assertFalse(defaultEval.isActive)
        assertTrue(defaultEval.triggeredMatches.isEmpty())
        assertNull(defaultEval.latestMatch)
        assertTrue(defaultEval.triggeredExamIds.isEmpty())

        val enabledWithoutThreshold = PersonalAttentionEvaluator.evaluate(
            PersonalAttentionConfig(enabled = true, absoluteDeltaThresholdNgMl = null),
            exams,
        )
        assertFalse(enabledWithoutThreshold.isActive)
        assertTrue(enabledWithoutThreshold.triggeredMatches.isEmpty())

        val disabledWithThreshold = PersonalAttentionEvaluator.evaluate(
            PersonalAttentionConfig(enabled = false, absoluteDeltaThresholdNgMl = BigDecimal("0.40")),
            exams,
        )
        assertFalse(disabledWithThreshold.isActive)
        assertTrue(disabledWithThreshold.triggeredMatches.isEmpty())
    }

    @Test
    fun `validateThresholdInput accepts comma and dot decimals up to 4 decimal places`() {
        val ptBr = Locale.forLanguageTag("pt-BR")
        val enUs = Locale.US

        val validComma = PersonalAttentionEvaluator.validateThresholdInput("0,40", ptBr)
        assertTrue(validComma is PersonalThresholdValidationResult.Valid)
        assertEquals(0, BigDecimal("0.40").compareTo((validComma as PersonalThresholdValidationResult.Valid).thresholdNgMl))

        val validDot = PersonalAttentionEvaluator.validateThresholdInput("0.75", enUs)
        assertTrue(validDot is PersonalThresholdValidationResult.Valid)
        assertEquals(0, BigDecimal("0.75").compareTo((validDot as PersonalThresholdValidationResult.Valid).thresholdNgMl))

        val validFourDecimals = PersonalAttentionEvaluator.validateThresholdInput("0.1234", enUs)
        assertTrue(validFourDecimals is PersonalThresholdValidationResult.Valid)
        assertEquals(BigDecimal("0.1234"), (validFourDecimals as PersonalThresholdValidationResult.Valid).thresholdNgMl)

        val validInteger = PersonalAttentionEvaluator.validateThresholdInput("2", ptBr)
        assertTrue(validInteger is PersonalThresholdValidationResult.Valid)
        assertEquals(0, BigDecimal("2").compareTo((validInteger as PersonalThresholdValidationResult.Valid).thresholdNgMl))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "   ", "\t"])
    fun `validateThresholdInput rejects empty or whitespace-only inputs`(input: String) {
        val result = PersonalAttentionEvaluator.validateThresholdInput(input, Locale.forLanguageTag("pt-BR"))
        assertEquals(PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.EMPTY), result)
    }

    @ParameterizedTest
    @ValueSource(strings = ["0", "0.0", "0,00", "-0", "-0.40", "-1", "-2,5"])
    fun `validateThresholdInput rejects zero and negative numbers`(input: String) {
        val result = PersonalAttentionEvaluator.validateThresholdInput(input, Locale.forLanguageTag("pt-BR"))
        assertEquals(PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.ZERO_OR_NEGATIVE), result)
    }

    @ParameterizedTest
    @ValueSource(strings = ["NaN", "nan", "Infinity", "-Infinity", "+Infinity", "INF"])
    fun `validateThresholdInput rejects non-finite tokens`(input: String) {
        val result = PersonalAttentionEvaluator.validateThresholdInput(input, Locale.US)
        assertEquals(PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.NON_FINITE), result)
    }

    @ParameterizedTest
    @ValueSource(strings = ["abc", "0.4a", " 0.40", "0.40 ", "0. 40", "1.000,50", "1,000.50", "1.2.3", ".5", "5.", "+0.40"])
    fun `validateThresholdInput rejects malformed numbers, spaces, text and ambiguous thousand separators`(input: String) {
        val result = PersonalAttentionEvaluator.validateThresholdInput(input, Locale.forLanguageTag("pt-BR"))
        assertEquals(PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.INVALID_FORMAT), result)
    }

    @Test
    fun `validateThresholdInput rejects excessive decimal precision beyond 4 places`() {
        val result = PersonalAttentionEvaluator.validateThresholdInput("0.12345", Locale.US)
        assertEquals(
            PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.EXCESSIVE_PRECISION),
            result,
        )
    }

    @Test
    fun `evaluate triggers exact BigDecimal threshold without floating point drift`() {
        // 2.50 - 2.10 = 0.40 exato (em Double seria 0.3999999999999999)
        val exams = listOf(
            exam(id = "e2", date = LocalDate.of(2025, 8, 1), psa = "2.50"),
            exam(id = "e1", date = LocalDate.of(2025, 2, 1), psa = "2.10"),
        )
        val config = PersonalAttentionConfig(
            enabled = true,
            absoluteDeltaThresholdNgMl = BigDecimal("0.40"),
        )

        val evaluation = PersonalAttentionEvaluator.evaluate(config, exams)

        assertTrue(evaluation.isActive)
        assertEquals(1, evaluation.triggeredMatches.size)
        assertEquals(setOf("e2"), evaluation.triggeredExamIds)
        assertNotNull(evaluation.latestMatch)
        assertEquals("e2", evaluation.latestMatch!!.examId)
        assertEquals("e1", evaluation.latestMatch!!.previousExamId)
        assertEquals(BigDecimal("0.40"), evaluation.latestMatch!!.deltaNgMl)
    }

    @Test
    fun `evaluate converts units accurately in BigDecimal across NG_ML, UG_L, NG_DL, PG_ML`() {
        val exams = listOf(
            // 200 ng/dL = 2.00 ng/mL
            exam(id = "e1", date = LocalDate.of(2025, 1, 1), psa = "200", unit = PsaUnit.NG_DL),
            // 2600 pg/mL = 2.60 ng/mL -> delta = +0.60 ng/mL
            exam(id = "e2", date = LocalDate.of(2025, 6, 1), psa = "2600", unit = PsaUnit.PG_ML),
            // 2.80 ug/L = 2.80 ng/mL -> delta = +0.20 ng/mL (< 0.50)
            exam(id = "e3", date = LocalDate.of(2025, 12, 1), psa = "2.80", unit = PsaUnit.UG_L),
        )
        val config = PersonalAttentionConfig(
            enabled = true,
            absoluteDeltaThresholdNgMl = BigDecimal("0.50"),
        )

        val evaluation = PersonalAttentionEvaluator.evaluate(config, exams)

        assertEquals(1, evaluation.triggeredMatches.size)
        assertEquals("e2", evaluation.triggeredMatches.first().examId)
        assertEquals(BigDecimal("0.60"), evaluation.triggeredMatches.first().deltaNgMl)
        assertEquals(setOf("e2"), evaluation.triggeredExamIds)
        // Último exame (e3) não disparou, logo latestMatch deve ser null
        assertNull(evaluation.latestMatch)
    }

    @Test
    fun `evaluate skips incompatible WHO vs Hybritech calibration pairs without false alert`() {
        val exams = listOf(
            exam(
                id = "e1",
                date = LocalDate.of(2025, 1, 1),
                psa = "2.00",
                calibration = CalibrationStandard.WHO_96_670,
            ),
            exam(
                id = "e2",
                date = LocalDate.of(2025, 6, 1),
                psa = "2.80",
                calibration = CalibrationStandard.HYBRITECH,
            ),
            exam(
                id = "e3",
                date = LocalDate.of(2025, 12, 1),
                psa = "3.40",
                calibration = CalibrationStandard.HYBRITECH,
            ),
        )
        val config = PersonalAttentionConfig(
            enabled = true,
            absoluteDeltaThresholdNgMl = BigDecimal("0.50"),
        )

        val evaluation = PersonalAttentionEvaluator.evaluate(config, exams)

        assertEquals(1, evaluation.skippedIncomparablePairsCount)
        assertEquals(1, evaluation.triggeredMatches.size)
        assertEquals("e3", evaluation.triggeredMatches.first().examId)
        assertEquals("e2", evaluation.triggeredMatches.first().previousExamId)
        assertEquals(BigDecimal("0.60"), evaluation.triggeredMatches.first().deltaNgMl)
        assertNotNull(evaluation.latestMatch)
    }

    @Test
    fun `evaluate ignores undetectable and null numeric exams safely`() {
        val exams = listOf(
            exam(id = "e1", date = LocalDate.of(2025, 1, 1), psa = "1.00"),
            exam(id = "e2", date = LocalDate.of(2025, 4, 1), psa = null, isUndetectable = true),
            exam(id = "e3", date = LocalDate.of(2025, 7, 1), psa = null, isUndetectable = false),
            exam(id = "e4", date = LocalDate.of(2025, 10, 1), psa = "1.20"),
        )
        val config = PersonalAttentionConfig(
            enabled = true,
            absoluteDeltaThresholdNgMl = BigDecimal("0.50"),
        )

        val evaluation = PersonalAttentionEvaluator.evaluate(config, exams)

        assertTrue(evaluation.isActive)
        assertTrue(evaluation.triggeredMatches.isEmpty())
        assertNull(evaluation.latestMatch)
    }

    private fun exam(
        id: String,
        date: LocalDate,
        psa: String?,
        unit: PsaUnit = PsaUnit.NG_ML,
        isUndetectable: Boolean = false,
        calibration: CalibrationStandard = CalibrationStandard.WHO_96_670,
    ): PsaExam = PsaExam(
        id = id,
        psaTotalOriginal = psa?.let(::BigDecimal),
        originalUnit = unit,
        isUndetectable = isUndetectable,
        collectionDate = date,
        calibrationStandard = calibration,
    )
}
