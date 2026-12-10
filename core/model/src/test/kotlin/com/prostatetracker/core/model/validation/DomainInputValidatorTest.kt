package com.prostatetracker.core.model.validation

import com.prostatetracker.core.model.PsaUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

class DomainInputValidatorTest {

    private val today = LocalDate.of(2026, 12, 8)
    private val ptBr = Locale.forLanguageTag("pt-BR")

    @Test
    fun `validatePsaTotal rejects blank, negative, text and non-finite, and never treats empty as zero`() {
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.REQUIRED_VALUE),
            DomainInputValidator.validatePsaTotal("", false, null, PsaUnit.NG_ML, ptBr),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.REQUIRED_VALUE),
            DomainInputValidator.validatePsaTotal("   ", false, null, PsaUnit.NG_ML, ptBr),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.NEGATIVE_VALUE),
            DomainInputValidator.validatePsaTotal("-0,50", false, null, PsaUnit.NG_ML, ptBr),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.NON_FINITE_NUMBER),
            DomainInputValidator.validatePsaTotal("NaN", false, null, PsaUnit.NG_ML, ptBr),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.NON_FINITE_NUMBER),
            DomainInputValidator.validatePsaTotal("Infinity", false, null, PsaUnit.NG_ML, ptBr),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.INVALID_NUMBER_FORMAT),
            DomainInputValidator.validatePsaTotal("quatro", false, null, PsaUnit.NG_ML, ptBr),
        )
    }

    @Test
    fun `validatePsaTotal accepts valid numbers and undetectable with positive detection limit`() {
        val valid = DomainInputValidator.validatePsaTotal("3,45", false, null, PsaUnit.NG_ML, ptBr)
        assertTrue(valid is ValidationResult.Valid)
        val value = (valid as ValidationResult.Valid).value
        assertEquals(BigDecimal("3.45"), value.psaTotalOriginal)
        assertEquals(BigDecimal("3.45"), value.psaTotalNgMl)
        assertFalse(value.isUndetectable)

        val undetectable = DomainInputValidator.validatePsaTotal(null, true, "0,01", PsaUnit.NG_ML, ptBr)
        assertTrue(undetectable is ValidationResult.Valid)
        val undetectableVal = (undetectable as ValidationResult.Valid).value
        assertTrue(undetectableVal.isUndetectable)
        assertNull(undetectableVal.psaTotalNgMl)
        assertEquals(BigDecimal("0.01"), undetectableVal.detectionLimitNgMl)

        val badLimit = DomainInputValidator.validatePsaTotal(null, true, "0", PsaUnit.NG_ML, ptBr)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE), badLimit)
    }

    @Test
    fun `validatePsaFree rejects negative and psaFree greater than psaTotal without silent correction`() {
        val empty = DomainInputValidator.validatePsaFree("", BigDecimal("4.00"), PsaUnit.NG_ML, ptBr)
        assertTrue(empty is ValidationResult.Valid)
        assertNull((empty as ValidationResult.Valid).value.psaFreeNgMl)

        val negative = DomainInputValidator.validatePsaFree("-0.1", BigDecimal("4.00"), PsaUnit.NG_ML, ptBr)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.NEGATIVE_VALUE), negative)

        val exceedsSameUnit = DomainInputValidator.validatePsaFree("4,01", BigDecimal("4.00"), PsaUnit.NG_ML, ptBr)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.PSA_FREE_EXCEEDS_TOTAL), exceedsSameUnit)

        // 500 ng/dL = 5.00 ng/mL > 4.00 ng/mL
        val exceedsCrossUnit = DomainInputValidator.validatePsaFree("500", BigDecimal("4.00"), PsaUnit.NG_DL, ptBr)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.PSA_FREE_EXCEEDS_TOTAL), exceedsCrossUnit)

        val valid = DomainInputValidator.validatePsaFree("0,80", BigDecimal("4.00"), PsaUnit.NG_ML, ptBr)
        assertTrue(valid is ValidationResult.Valid)
        assertEquals(BigDecimal("0.80"), (valid as ValidationResult.Valid).value.psaFreeNgMl)
    }

    @Test
    fun `validateCollectionDate and validateBirthDate reject null, future and before 1900`() {
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.REQUIRED_DATE),
            DomainInputValidator.validateCollectionDate(null, today),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.FUTURE_DATE),
            DomainInputValidator.validateCollectionDate(today.plusDays(1), today),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.DATE_BEFORE_1900),
            DomainInputValidator.validateCollectionDate(LocalDate.of(1899, 12, 31), today),
        )
        assertTrue(DomainInputValidator.validateCollectionDate(today, today) is ValidationResult.Valid)

        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.REQUIRED_DATE),
            DomainInputValidator.validateBirthDate(null, today),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.FUTURE_DATE),
            DomainInputValidator.validateBirthDate(today.plusDays(1), today),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.DATE_BEFORE_1900),
            DomainInputValidator.validateBirthDate(LocalDate.of(1899, 5, 1), today),
        )
        assertTrue(DomainInputValidator.validateBirthDate(LocalDate.of(1960, 4, 20), today) is ValidationResult.Valid)
    }

    @Test
    fun `validateProstateVolume treats blank as null and rejects zero or negative`() {
        val blank = DomainInputValidator.validateProstateVolume("  ", ptBr)
        assertTrue(blank is ValidationResult.Valid)
        assertNull((blank as ValidationResult.Valid).value)

        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE),
            DomainInputValidator.validateProstateVolume("0", ptBr),
        )
        assertEquals(
            ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE),
            DomainInputValidator.validateProstateVolume("-35", ptBr),
        )

        val valid = DomainInputValidator.validateProstateVolume("42,5", ptBr)
        assertTrue(valid is ValidationResult.Valid)
        assertEquals(BigDecimal("42.5"), (valid as ValidationResult.Valid).value)
    }

    @Test
    fun `validateProstateDimensions checks positive values and emits non-destructive divergence warning`() {
        val partial = DomainInputValidator.validateProstateDimensions("4.0", "3.0", "", null, ptBr)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.INCOMPLETE_DIMENSIONS), partial)

        val nonPositive = DomainInputValidator.validateProstateDimensions("4.0", "0", "3.0", null, ptBr)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE), nonPositive)

        // 4.0 * 4.0 * 5.0 * 0.52 = 41.60 cc
        val consistent = DomainInputValidator.validateProstateDimensions(
            lRaw = "4,0",
            wRaw = "4,0",
            hRaw = "5,0",
            volumeInformedCc = BigDecimal("42.0"),
            locale = ptBr,
        )
        assertTrue(consistent is ValidationResult.Valid)
        val consistentVal = (consistent as ValidationResult.Valid).value
        assertEquals(BigDecimal("41.60"), consistentVal.calculatedEllipsoidCc)
        assertFalse(consistentVal.volumeDivergenceWarning)

        // Volume informado 80.0 cc diverge > 20% de 41.60 cc -> emite aviso sem alterar o valor do usuário
        val divergent = DomainInputValidator.validateProstateDimensions(
            lRaw = "4,0",
            wRaw = "4,0",
            hRaw = "5,0",
            volumeInformedCc = BigDecimal("80.0"),
            locale = ptBr,
        )
        assertTrue(divergent is ValidationResult.Valid)
        val divergentVal = (divergent as ValidationResult.Valid).value
        assertEquals(BigDecimal("41.60"), divergentVal.calculatedEllipsoidCc)
        assertTrue(divergentVal.volumeDivergenceWarning)
    }

    @Test
    fun `validatePirads allows exclusively null or 1 to 5`() {
        assertTrue(DomainInputValidator.validatePirads(null) is ValidationResult.Valid)
        for (score in 1..5) {
            val res = DomainInputValidator.validatePirads(score)
            assertTrue(res is ValidationResult.Valid)
            assertEquals(score, (res as ValidationResult.Valid).value)
        }
        for (invalidScore in listOf(-1, 0, 6, 10)) {
            assertEquals(
                ValidationResult.Invalid(ValidationErrorCode.PIRADS_OUT_OF_RANGE),
                DomainInputValidator.validatePirads(invalidScore),
            )
        }
    }

    @Test
    fun `validateTextField preserves Portuguese accents and Unicode and enforces maxLength`() {
        val text = "Laboratório São José — Avaliação Prostática (ação, coração, ç, ã, õ)"
        val valid = DomainInputValidator.validateTextField(text, maxLength = 200)
        assertTrue(valid is ValidationResult.Valid)
        assertEquals(text, (valid as ValidationResult.Valid).value)

        val tooLong = DomainInputValidator.validateTextField("a".repeat(201), maxLength = 200)
        assertEquals(ValidationResult.Invalid(ValidationErrorCode.TEXT_TOO_LONG), tooLong)
    }

    @Test
    fun `validateImportedExamRecord rejects corrupted negative, inverted free-total and invalid or future dates`() {
        val valid = DomainInputValidator.validateImportedExamRecord(
            id = "exam-1",
            patientId = "pat-1",
            collectionDateIso = "2026-11-20",
            originalUnitName = PsaUnit.NG_ML.name,
            isUndetectable = false,
            detectionLimitNgMl = null,
            psaTotalOriginal = "3.20",
            psaTotalNgMl = "3.20",
            psaFreeOriginal = "0.80",
            psaFreeNgMl = "0.80",
            today = today,
        )
        assertTrue(valid.isValid)

        val corrupted = DomainInputValidator.validateImportedExamRecord(
            id = "exam-bad",
            patientId = "pat-1",
            collectionDateIso = "2099-01-01",
            originalUnitName = PsaUnit.NG_ML.name,
            isUndetectable = false,
            detectionLimitNgMl = null,
            psaTotalOriginal = "-2.00",
            psaTotalNgMl = "-2.00",
            psaFreeOriginal = "1.00",
            psaFreeNgMl = "1.00",
            today = today,
        )
        assertFalse(corrupted.isValid)
        assertTrue(ValidationErrorCode.FUTURE_DATE in corrupted.errors)
        assertTrue(ValidationErrorCode.NEGATIVE_VALUE in corrupted.errors)

        val inverted = DomainInputValidator.validateImportedExamRecord(
            id = "exam-inv",
            patientId = "pat-1",
            collectionDateIso = "2026-11-20",
            originalUnitName = PsaUnit.NG_ML.name,
            isUndetectable = false,
            detectionLimitNgMl = null,
            psaTotalOriginal = "2.00",
            psaTotalNgMl = "2.00",
            psaFreeOriginal = "2.50",
            psaFreeNgMl = "2.50",
            today = today,
        )
        assertFalse(inverted.isValid)
        assertTrue(ValidationErrorCode.PSA_FREE_EXCEEDS_TOTAL in inverted.errors)

        val badDate = DomainInputValidator.validateImportedExamRecord(
            id = "exam-date",
            patientId = "pat-1",
            collectionDateIso = "2026-02-30",
            originalUnitName = PsaUnit.NG_ML.name,
            isUndetectable = false,
            detectionLimitNgMl = null,
            psaTotalOriginal = "2.00",
            psaTotalNgMl = "2.00",
            psaFreeOriginal = null,
            psaFreeNgMl = null,
            today = today,
        )
        assertFalse(badDate.isValid)
        assertTrue(ValidationErrorCode.INVALID_DATE_FORMAT in badDate.errors)
    }

    @ParameterizedTest
    @ValueSource(strings = ["1899-01-01", "2099-01-01", "not-a-date"])
    fun `validateImportedProfileRecord rejects invalid birth dates`(birthDateIso: String) {
        val result = DomainInputValidator.validateImportedProfileRecord(
            id = "pat-1",
            birthDateIso = birthDateIso,
            displayName = "João da Silva",
            today = today,
        )
        assertFalse(result.isValid)
    }
}
