package com.prostatetracker.core.clinicalengine

import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@DisplayName("Precisão Matemática, Divisão por Zero, Indetectáveis e Limites — TC-038 a TC-050")
class ClinicalMathIndicatorsTest {

    private val refDate: LocalDate = LocalDate.of(2026, 12, 5)
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC)
    private val engine = DefaultClinicalEngine(RuleCatalogProvider(), fixedClock)

    private fun simpleExam(
        id: String,
        psa: String,
        date: LocalDate,
        unit: PsaUnit = PsaUnit.NG_ML,
        psaFree: String? = null,
        isUndetectable: Boolean = false,
        detectionLimit: String? = null,
        interferences: Set<InterferenceType> = emptySet(),
    ): PsaExam = PsaExam(
        id = id,
        psaTotalOriginal = BigDecimal(psa),
        psaFreeOriginal = psaFree?.let { BigDecimal(it) },
        originalUnit = unit,
        isUndetectable = isUndetectable,
        detectionLimitNgMl = detectionLimit?.let { BigDecimal(it) },
        collectionDate = date,
        laboratoryId = "LAB-A",
        calibrationStandard = CalibrationStandard.WHO_96_670,
        interferences = interferences,
    )

    @Test
    @DisplayName("TC-038: Divisão por zero / Indetectável (< 0,01 ng/mL -> 0,12 ng/mL) -> NOT_APPLICABLE_ZERO_BASELINE")
    fun tc038_undetectableBaselineDeltaPctGuard() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1966, 5, 1)),
            psaExams = listOf(
                simpleExam("e1", "0.01", LocalDate.of(2026, 1, 10), isUndetectable = true, detectionLimit = "0.01"),
                simpleExam("e2", "0.12", LocalDate.of(2026, 11, 10)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.layer1Observed.normalizedExams[0].isUndetectable)
        assertEquals(BigDecimal("0.01"), snap.layer1Observed.normalizedExams[0].detectionLimitNgMl)
        assertEquals(MetricStatus.NOT_APPLICABLE_ZERO_BASELINE, snap.layer2Calculated!!.deltaPsaPct.status)
    }

    @Test
    @DisplayName("TC-039: Indetectável em %fPSA (psaTotal=0.00 indetectável, psaFree=0.00) -> NOT_APPLICABLE_ZERO_TOTAL")
    fun tc039_undetectableFreeToTotalRatioGuard() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1966, 5, 1)),
            psaExams = listOf(
                simpleExam("e1", "0.00", LocalDate.of(2026, 11, 10), psaFree = "0.00", isUndetectable = true, detectionLimit = "0.05"),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(EngineStatus.EVALUATED, snap.engineStatus)
        assertEquals(MetricStatus.NOT_APPLICABLE_ZERO_TOTAL, snap.layer2Calculated!!.freeToTotalRatioPct.status)
    }

    @Test
    @DisplayName("TC-040: Volume Elipsoide (4.8 × 5.2 × 3.9 × 0.52 = 50.61888) + PSAD (6.20 / 50.61888 = 0.122 -> 0.12)")
    fun tc040_ellipsoidVolumeAndPsadHalfUp() {
        val volExact = ClinicalMath.calculateEllipsoidVolumeCc(
            BigDecimal("4.8"),
            BigDecimal("5.2"),
            BigDecimal("3.9"),
        )
        assertEquals(0, volExact.compareTo(BigDecimal("50.61888")))
        assertEquals(BigDecimal("50.6"), ClinicalMath.roundVolumeDisplayCc(volExact))

        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1964, 5, 1)),
            psaExams = listOf(simpleExam("e1", "6.20", LocalDate.of(2026, 11, 10))),
            complementaryExams = listOf(
                ComplementaryExam(
                    id = "img1",
                    lengthCm = BigDecimal("4.8"),
                    widthCm = BigDecimal("5.2"),
                    heightCm = BigDecimal("3.9"),
                    modality = ImagingModality.MRI,
                    examDate = LocalDate.of(2026, 10, 15),
                ),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        val calc = snap.layer2Calculated!!
        assertEquals(0, calc.psadVolumeCcExact!!.compareTo(BigDecimal("50.61888")))
        assertEquals(BigDecimal("50.6"), calc.psadVolumeCcDisplay)
        assertEquals(BigDecimal("0.122"), calc.psad.value)
        assertEquals(BigDecimal("0.12"), calc.psad.displayValue)
    }

    @Test
    @DisplayName("TC-041: Conversão pg/mL e HALF_UP (3450 -> 3.45, 3455 -> 3.46, diff +0.005 -> +0.01)")
    fun tc041_pgMlConversionAndHalfUp() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1970, 1, 1)),
            psaExams = listOf(
                simpleExam("e1", "3450", LocalDate.of(2026, 1, 1), unit = PsaUnit.PG_ML),
                simpleExam("e2", "3455", LocalDate.of(2026, 7, 1), unit = PsaUnit.PG_ML),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("3.45"), snap.layer1Observed.normalizedExams[0].psaTotalDisplayNgMl)
        assertEquals(BigDecimal("3.46"), snap.layer1Observed.normalizedExams[1].psaTotalDisplayNgMl)
        assertEquals(0, snap.layer2Calculated!!.deltaPsaAbs.value!!.compareTo(BigDecimal("0.005")))
        assertEquals(BigDecimal("0.01"), snap.layer2Calculated!!.deltaPsaAbs.displayValue)
    }

    @Test
    @DisplayName("TC-042: Limiar 2.99 vs 3.00 vs 3.01 (BR_CONJUNTAS_2026 estrito > 3.00 vs ACS_2026 inclusivo >= 3.00)")
    fun tc042_thresholdBoundary299vs300vs301() {
        val birth = LocalDate.of(1971, 6, 1)
        val br299 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth, guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026), listOf(simpleExam("e1", "2.99", LocalDate.of(2026, 11, 1))), referenceDate = refDate))
        val br300 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth, guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026), listOf(simpleExam("e1", "3.00", LocalDate.of(2026, 11, 1))), referenceDate = refDate))
        val br301 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth, guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026), listOf(simpleExam("e1", "3.01", LocalDate.of(2026, 11, 1))), referenceDate = refDate))

        assertTrue(br299.triggeredRuleIds.contains("RULE-ABS-004"))
        assertTrue(br300.triggeredRuleIds.contains("RULE-ABS-004"))
        assertTrue(br301.triggeredRuleIds.contains("RULE-ABS-001"))

        val acs299 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth, guidelineProfile = GuidelineProfile.ACS_2026), listOf(simpleExam("e1", "2.99", LocalDate.of(2026, 11, 1))), referenceDate = refDate))
        val acs300 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth, guidelineProfile = GuidelineProfile.ACS_2026), listOf(simpleExam("e1", "3.00", LocalDate.of(2026, 11, 1))), referenceDate = refDate))
        val acs301 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth, guidelineProfile = GuidelineProfile.ACS_2026), listOf(simpleExam("e1", "3.01", LocalDate.of(2026, 11, 1))), referenceDate = refDate))

        assertTrue(acs299.triggeredRuleIds.contains("RULE-ABS-004"))
        assertTrue(acs300.triggeredRuleIds.contains("RULE-ABS-001"))
        assertTrue(acs301.triggeredRuleIds.contains("RULE-ABS-001"))
    }

    @Test
    @DisplayName("TC-043: Limiar 3.99 vs 4.00 vs 4.01 em NCCN_2026 > 75 anos (estrito > 4.00)")
    fun tc043_nccnOver75ThresholdBoundary() {
        val birth76 = LocalDate.of(1950, 6, 1)
        val s399 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth76, guidelineProfile = GuidelineProfile.NCCN_2026), listOf(simpleExam("e1", "3.99", LocalDate.of(2026, 11, 1))), referenceDate = refDate))
        val s400 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth76, guidelineProfile = GuidelineProfile.NCCN_2026), listOf(simpleExam("e1", "4.00", LocalDate.of(2026, 11, 1))), referenceDate = refDate))
        val s401 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth76, guidelineProfile = GuidelineProfile.NCCN_2026), listOf(simpleExam("e1", "4.01", LocalDate.of(2026, 11, 1))), referenceDate = refDate))

        assertTrue(s399.triggeredRuleIds.containsAll(setOf("RULE-ABS-004", "RULE-FREQ-003")))
        assertTrue(s400.triggeredRuleIds.containsAll(setOf("RULE-ABS-004", "RULE-FREQ-003")))
        assertTrue(s401.triggeredRuleIds.contains("RULE-ABS-001"))
    }

    @Test
    @DisplayName("TC-044: Limiar 9.99 vs 10.00 vs 10.01 (RULE-ABS-003 e zona cinzenta %fPSA)")
    fun tc044_thresholdTenBoundary() {
        val birth = LocalDate.of(1964, 5, 1)
        val s999 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth), listOf(simpleExam("e1", "9.99", LocalDate.of(2026, 11, 1), psaFree = "1.50")), referenceDate = refDate))
        val s1000 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth), listOf(simpleExam("e1", "10.00", LocalDate.of(2026, 11, 1), psaFree = "1.50")), referenceDate = refDate))
        val s1001 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = birth), listOf(simpleExam("e1", "10.01", LocalDate.of(2026, 11, 1), psaFree = "1.50")), referenceDate = refDate))

        assertTrue(s999.triggeredRuleIds.contains("RULE-FREE-001"))
        assertFalse(s999.triggeredRuleIds.contains("RULE-ABS-003"))

        assertTrue(s1000.triggeredRuleIds.contains("RULE-FREE-001"))
        assertFalse(s1000.triggeredRuleIds.contains("RULE-ABS-003"))

        assertTrue(s1001.triggeredRuleIds.containsAll(setOf("RULE-ABS-003", "RULE-FREE-002")))
    }

    @Test
    @DisplayName("TC-045: Limiar físico PSA_livre == PSA_total (100,0%), data futura e volume 0,0 -> rejeições")
    fun tc045_physicalBoundariesAndRejections() {
        val birth = LocalDate.of(1970, 1, 1)
        // (a) psaFree == psaTotal -> 100.0%
        val snapA = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(birthDate = birth),
                psaExams = listOf(simpleExam("e1", "2.00", LocalDate.of(2026, 11, 1), psaFree = "2.00")),
                referenceDate = refDate,
            ),
        )
        assertEquals(EngineStatus.EVALUATED, snapA.engineStatus)
        assertEquals(BigDecimal("100.0"), snapA.layer2Calculated!!.freeToTotalRatioPct.value)

        // (b) data futura
        val snapB = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(birthDate = birth),
                psaExams = listOf(simpleExam("e1", "2.00", LocalDate.of(2026, 12, 6))),
                referenceDate = refDate,
            ),
        )
        assertEquals(EngineStatus.INVALID_INPUT, snapB.engineStatus)
        assertEquals("FUTURE_EXAM_DATE", snapB.layer3Interpretations.single().messageParams["reason"])

        // (c) volume prostático 0.0
        val snapC = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(birthDate = birth),
                psaExams = listOf(simpleExam("e1", "2.00", LocalDate.of(2026, 11, 1))),
                complementaryExams = listOf(
                    ComplementaryExam("img1", prostateVolumeCc = BigDecimal("0.0"), modality = ImagingModality.MRI, examDate = LocalDate.of(2026, 10, 1)),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(EngineStatus.INVALID_INPUT, snapC.engineStatus)
        assertEquals("NON_POSITIVE_VOLUME", snapC.layer3Interpretations.single().messageParams["reason"])
    }

    @Test
    @DisplayName("TC-046: Idades limítrofes exatas na referenceDate 2026-12-05 (44/45, 49/50, 69/70)")
    fun tc046_exactAgeBoundaries() {
        val examOk = listOf(simpleExam("e1", "1.50", LocalDate.of(2026, 11, 1)))

        // (a) Alto risco 44 vs 45
        val hr44 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = LocalDate.of(1981, 12, 6), isBlackOrAfricanAncestry = true), examOk, referenceDate = refDate))
        val hr45 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = LocalDate.of(1981, 12, 5), isBlackOrAfricanAncestry = true), examOk, referenceDate = refDate))
        assertEquals(44, hr44.layer1Observed.patientAgeYears)
        assertTrue(hr44.triggeredRuleIds.contains("RULE-FREQ-002"))
        assertEquals(45, hr45.layer1Observed.patientAgeYears)
        assertTrue(hr45.triggeredRuleIds.contains("RULE-FREQ-001"))

        // (b) Risco padrão 49 vs 50
        val std49 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = LocalDate.of(1976, 12, 6)), examOk, referenceDate = refDate))
        val std50 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = LocalDate.of(1976, 12, 5)), examOk, referenceDate = refDate))
        assertEquals(49, std49.layer1Observed.patientAgeYears)
        assertTrue(std49.triggeredRuleIds.contains("RULE-FREQ-002"))
        assertEquals(50, std50.layer1Observed.patientAgeYears)
        assertTrue(std50.triggeredRuleIds.contains("RULE-FREQ-001"))

        // (c) Risco padrão 69 vs 70
        val std69 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = LocalDate.of(1956, 12, 6)), examOk, referenceDate = refDate))
        val std70 = engine.evaluate(ClinicalEngineInput(PatientProfile(birthDate = LocalDate.of(1956, 12, 5)), examOk, referenceDate = refDate))
        assertEquals(69, std69.layer1Observed.patientAgeYears)
        assertFalse(std69.triggeredRuleIds.contains("RULE-FREQ-003"))
        assertEquals(70, std70.layer1Observed.patientAgeYears)
        assertTrue(std70.triggeredRuleIds.contains("RULE-FREQ-003"))
    }

    @Test
    @DisplayName("TC-047: Janela mínima PSAV (547 dias -> INSUFFICIENT_DATA vs 548 dias -> APPLICABLE)")
    fun tc047_psavMinSpanBoundary547vs548Days() {
        val profile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1))
        val series547 = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(
                    simpleExam("e1", "1.20", LocalDate.of(2025, 6, 6)),
                    simpleExam("e2", "1.50", LocalDate.of(2026, 3, 1)),
                    simpleExam("e3", "1.80", LocalDate.of(2026, 12, 5)),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(547L, series547.layer2Calculated!!.psavSpanDays)
        assertEquals(MetricStatus.INSUFFICIENT_DATA, series547.layer2Calculated!!.psav.status)
        assertTrue(series547.triggeredRuleIds.contains("RULE-DATA-001"))

        val series548 = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(
                    simpleExam("e1", "1.20", LocalDate.of(2025, 6, 5)),
                    simpleExam("e2", "1.50", LocalDate.of(2026, 3, 1)),
                    simpleExam("e3", "1.80", LocalDate.of(2026, 12, 5)),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(548L, series548.layer2Calculated!!.psavSpanDays)
        assertEquals(MetricStatus.APPLICABLE, series548.layer2Calculated!!.psav.status)
        assertTrue(series548.triggeredRuleIds.contains("RULE-EVO-002"))
    }

    @Test
    @DisplayName("TC-048: Estabilização 5-ARI (179d -> RULE-PRE-002 vs 180d -> RULE-PRE-003 com nadir)")
    fun tc048_fiveAriStabilizationBoundary179vs180Days() {
        val med = listOf(MedicationRecord("m1", MedicationType.FINASTERIDE, FiveAriDosage.FINASTERIDE_5MG, LocalDate.of(2026, 6, 8)))
        val profile = PatientProfile(birthDate = LocalDate.of(1964, 5, 1), uses5AriStatus = true)

        val day179 = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(simpleExam("e1", "1.80", LocalDate.of(2026, 12, 4))),
                medications = med,
                referenceDate = refDate,
            ),
        )
        assertTrue(day179.triggeredRuleIds.contains("RULE-PRE-002"))
        assertEquals(MetricStatus.INSUFFICIENT_DATA, day179.layer2Calculated!!.fiveAriNadir.status)

        val day180 = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(simpleExam("e1", "1.80", LocalDate.of(2026, 12, 5))),
                medications = med,
                referenceDate = refDate,
            ),
        )
        assertTrue(day180.triggeredRuleIds.contains("RULE-PRE-003"))
        assertEquals(MetricStatus.APPLICABLE, day180.layer2Calculated!!.fiveAriNadir.status)
        assertEquals(BigDecimal("1.80"), day180.layer2Calculated!!.fiveAriNadir.displayValue)
    }

    @Test
    @DisplayName("TC-049: Intervalo de confirmação RULE-ABS-002 (13d não confirma; 14d com ITU bloqueia; 14d limpo confirma)")
    fun tc049_confirmationIntervalAndConfounderBoundary() {
        val profile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1))
        val ex1 = simpleExam("e1", "3.60", LocalDate.of(2026, 11, 1))

        val snap13d = engine.evaluate(
            ClinicalEngineInput(profile, listOf(ex1, simpleExam("e2", "3.80", LocalDate.of(2026, 11, 14))), referenceDate = refDate),
        )
        assertFalse(snap13d.triggeredRuleIds.contains("RULE-ABS-002"))
        assertTrue(snap13d.triggeredRuleIds.contains("RULE-ABS-001"))

        val snap14dConfounded = engine.evaluate(
            ClinicalEngineInput(
                profile,
                listOf(ex1, simpleExam("e2", "3.80", LocalDate.of(2026, 11, 15), interferences = setOf(InterferenceType.UTI_ACTIVE_OR_LT_6W))),
                referenceDate = refDate,
            ),
        )
        assertFalse(snap14dConfounded.triggeredRuleIds.contains("RULE-ABS-002"))
        assertTrue(snap14dConfounded.triggeredRuleIds.containsAll(setOf("RULE-PRE-001", "RULE-ABS-001")))

        val snap14dClean = engine.evaluate(
            ClinicalEngineInput(profile, listOf(ex1, simpleExam("e2", "3.80", LocalDate.of(2026, 11, 15))), referenceDate = refDate),
        )
        assertTrue(snap14dClean.triggeredRuleIds.contains("RULE-ABS-002"))
    }

    @Test
    @DisplayName("TC-050: Transição de 5-ARI no meio da série PSAV -> NOT_APPLICABLE_5ARI_TRANSITION")
    fun tc050_fiveAriTransitionInPsavSeries() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1965, 1, 1), uses5AriStatus = true),
            psaExams = listOf(
                simpleExam("e1", "3.20", LocalDate.of(2024, 12, 1)),
                simpleExam("e2", "1.70", LocalDate.of(2025, 12, 1)),
                simpleExam("e3", "1.60", LocalDate.of(2026, 12, 1)),
            ),
            medications = listOf(
                MedicationRecord("m1", MedicationType.FINASTERIDE, FiveAriDosage.FINASTERIDE_5MG, LocalDate.of(2025, 6, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(MetricStatus.NOT_APPLICABLE_5ARI_TRANSITION, snap.layer2Calculated!!.psav.status)
        assertFalse(snap.triggeredRuleIds.contains("RULE-EVO-002"))
    }
}
