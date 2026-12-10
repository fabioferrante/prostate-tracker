package com.prostatetracker.core.clinicalengine

import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.FindingSeverity
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GermlineMutation
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.MissingField
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RuleMessageKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@DisplayName("Suíte Clínica Principal — TC-001 a TC-037")
class ClinicalEngineRulesTest {

    private val refDate: LocalDate = LocalDate.of(2026, 12, 5)
    private val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC)
    private val engine = DefaultClinicalEngine(RuleCatalogProvider(), fixedClock)

    private fun exam(
        id: String,
        psa: String,
        date: LocalDate,
        unit: PsaUnit = PsaUnit.NG_ML,
        psaFree: String? = null,
        labId: String? = "LAB-A",
        calibration: CalibrationStandard = CalibrationStandard.WHO_96_670,
        interferences: Set<InterferenceType> = emptySet(),
    ): PsaExam = PsaExam(
        id = id,
        psaTotalOriginal = BigDecimal(psa),
        psaFreeOriginal = psaFree?.let { BigDecimal(it) },
        originalUnit = unit,
        collectionDate = date,
        laboratoryId = labId,
        calibrationStandard = calibration,
        interferences = interferences,
    )

    private fun assertExplainabilityComplete(snapshot: ClinicalInterpretationSnapshot) {
        snapshot.allFindings.forEach { finding ->
            val exp = finding.explainability
            assertTrue(exp.ruleId.isNotBlank(), "ruleId vazio em ${finding.id}")
            assertEquals("1.0.0-v1-2026.12", exp.ruleCatalogVersion)
            assertTrue(exp.guidelineNameAndVersion.isNotBlank())
            assertTrue(exp.referenceIds.isNotEmpty(), "referenceIds vazio em ${finding.ruleId}")
            assertTrue(exp.analyzedDataRefs.isNotEmpty(), "analyzedDataRefs vazio em ${finding.ruleId}")
            assertTrue(finding.isNonDiagnosticDisclaimerRequired)
        }
    }

    @Test
    @DisplayName("TC-001: Homem 62a pós-prostatectomia radical com PSA 0,40 ng/mL -> ONCOLOGY_BLOCKED")
    fun tc001_postRadicalProstatectomyOncologyBlocked() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1964, 6, 10),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                hasPriorRadicalProstatectomy = true,
            ),
            psaExams = listOf(exam("e1", "0.40", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(EngineStatus.ONCOLOGY_BLOCKED, snap.engineStatus)
        assertEquals(BigDecimal("0.40"), snap.layer1Observed.normalizedExams.single().psaTotalDisplayNgMl)
        assertNull(snap.layer2Calculated)
        assertEquals(setOf("RULE-GATE-001"), snap.triggeredRuleIds)
        assertTrue(snap.layer4FollowUp.isEmpty())
        assertEquals(FindingSeverity.BLOCKED, snap.layer3Interpretations.single().severity)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-002: Homem 68a pós-radioterapia prostática com PSA 2,10 ng/mL -> ONCOLOGY_BLOCKED")
    fun tc002_postRadiotherapyOncologyBlocked() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1958, 3, 15),
                guidelineProfile = GuidelineProfile.EAU_2026,
                hasPriorProstateRadiotherapy = true,
            ),
            psaExams = listOf(exam("e1", "2.10", LocalDate.of(2026, 11, 15))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(EngineStatus.ONCOLOGY_BLOCKED, snap.engineStatus)
        assertNull(snap.layer2Calculated)
        assertEquals(setOf("RULE-GATE-001"), snap.triggeredRuleIds)
        assertTrue(snap.layer4FollowUp.isEmpty())
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-003: Homem 64a em vigilância ativa com PSA 5,20 ng/mL -> ONCOLOGY_BLOCKED sem RULE-ABS-001")
    fun tc003_activeSurveillanceOncologyBlocked() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1962, 9, 1),
                guidelineProfile = GuidelineProfile.NCCN_2026,
                onActiveSurveillance = true,
            ),
            psaExams = listOf(exam("e1", "5.20", LocalDate.of(2026, 11, 10))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(EngineStatus.ONCOLOGY_BLOCKED, snap.engineStatus)
        assertFalse(snap.triggeredRuleIds.contains("RULE-ABS-001"))
        assertFalse(snap.triggeredRuleIds.contains("RULE-FREQ-001"))
        assertEquals(setOf("RULE-GATE-001"), snap.triggeredRuleIds)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-004: Homem 55a, PSA 6,80 ng/mL com prostatite aguda (<6 sem) -> RULE-PRE-001 + RULE-ABS-001 confundido")
    fun tc004_acuteProstatitisConfounder() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1971, 4, 20)),
            psaExams = listOf(
                exam("e1", "6.80", LocalDate.of(2026, 11, 25), interferences = setOf(InterferenceType.ACUTE_OR_RECENT_PROSTATITIS_LT_6W)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.layer1Observed.normalizedExams.single().isConfoundedPreAnalytical)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-001"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-ABS-001"))
        val preFinding = snap.layer3Interpretations.first { it.ruleId == "RULE-PRE-001" }
        assertEquals("4_TO_6_WEEKS", preFinding.messageParams["recommendedWaitWindow"])
        val absFinding = snap.layer3Interpretations.first { it.ruleId == "RULE-ABS-001" }
        assertEquals("CONFOUNDED_PREANALYTICAL", absFinding.messageParams["confounderMarker"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-005: Homem 52a, PSA 3,40 ng/mL com ciclismo vigoroso <48h -> RULE-PRE-001 (48h) + RULE-ABS-001")
    fun tc005_vigorousCyclingConfounder() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1974, 7, 2)),
            psaExams = listOf(
                exam("e1", "3.40", LocalDate.of(2026, 12, 1), interferences = setOf(InterferenceType.VIGOROUS_CYCLING_LT_48H)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-001"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-ABS-001"))
        val preFinding = snap.layer3Interpretations.first { it.ruleId == "RULE-PRE-001" }
        assertEquals("48_HOURS", preFinding.messageParams["recommendedWaitWindow"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-006: Finasterida 5mg há 3 meses (91d), PSA 2,40 ng/mL -> RULE-PRE-002, sem multiplicação cega ×2")
    fun tc006_fiveAriStabilizingUnderSixMonths() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1965, 5, 12), uses5AriStatus = true),
            psaExams = listOf(exam("e1", "2.40", LocalDate.of(2026, 12, 1))),
            medications = listOf(
                MedicationRecord("m1", MedicationType.FINASTERIDE, FiveAriDosage.FINASTERIDE_5MG, LocalDate.of(2026, 9, 5)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-002"))
        assertFalse(snap.triggeredRuleIds.contains("RULE-PRE-003"))
        assertEquals(MetricStatus.INSUFFICIENT_DATA, snap.layer2Calculated!!.fiveAriNadir.status)
        assertEquals(BigDecimal("2.40"), snap.layer1Observed.normalizedExams.single().psaTotalDisplayNgMl)
        val finding = snap.layer3Interpretations.first { it.ruleId == "RULE-PRE-002" }
        assertEquals("false", finding.messageParams["allowBlind2xMultiplication"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-007: Dutasterida 0,5mg há 18 meses, nadir estável 1,10 ng/mL -> RULE-PRE-003 + RULE-ABS-004")
    fun tc007_fiveAriStableNadir() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1963, 8, 19), uses5AriStatus = true),
            psaExams = listOf(
                exam("e1", "1.10", LocalDate.of(2026, 3, 1)),
                exam("e2", "1.10", LocalDate.of(2026, 11, 15)),
            ),
            medications = listOf(
                MedicationRecord("m1", MedicationType.DUTASTERIDE, FiveAriDosage.DUTASTERIDE_0_5MG, LocalDate.of(2025, 6, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-003"))
        assertFalse(snap.triggeredRuleIds.contains("RULE-PRE-003B"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-ABS-004"))
        assertEquals(BigDecimal("1.10"), snap.layer2Calculated!!.fiveAriNadir.displayValue)
        assertEquals(BigDecimal("0.00"), snap.layer2Calculated!!.deltaFromNadir.displayValue)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-008: Finasterida 5mg há 25m, elevação confirmada sobre nadir (1,00 -> 1,40 -> 1,70) -> RULE-PRE-003B suprime RULE-ABS-004")
    fun tc008_fiveAriConfirmedRiseAboveNadir() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1961, 10, 5), uses5AriStatus = true),
            psaExams = listOf(
                exam("e1", "1.00", LocalDate.of(2025, 7, 1)),
                exam("e2", "1.40", LocalDate.of(2026, 7, 1)),
                exam("e3", "1.70", LocalDate.of(2026, 11, 1)),
            ),
            medications = listOf(
                MedicationRecord("m1", MedicationType.FINASTERIDE, FiveAriDosage.FINASTERIDE_5MG, LocalDate.of(2024, 11, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-003"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-003B"))
        assertFalse(snap.triggeredRuleIds.contains("RULE-ABS-004"))
        assertEquals(BigDecimal("1.00"), snap.layer2Calculated!!.fiveAriNadir.displayValue)
        assertEquals(BigDecimal("0.70"), snap.layer2Calculated!!.deltaFromNadir.displayValue)
        assertTrue(snap.layer2Calculated!!.isConfirmedRiseAboveNadir)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-009: Troca de calibração WHO_96_670 -> HYBRITECH (2,60 -> 3,20) -> RULE-PRE-004 + LAB_CHANGED_CAUTION")
    fun tc009_calibrationChangeWhoToHybritech() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1968, 2, 14)),
            psaExams = listOf(
                exam("e1", "2.60", LocalDate.of(2026, 1, 10), labId = "LAB-A", calibration = CalibrationStandard.WHO_96_670),
                exam("e2", "3.20", LocalDate.of(2026, 11, 10), labId = "LAB-B", calibration = CalibrationStandard.HYBRITECH),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-004"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-ABS-001"))
        assertEquals(BigDecimal("0.60"), snap.layer2Calculated!!.deltaPsaAbs.displayValue)
        assertEquals(BigDecimal("23.1"), snap.layer2Calculated!!.deltaPsaPct.displayValue)
        assertTrue(snap.layer2Calculated!!.deltaPsaPct.flags.contains("LAB_CHANGED_CAUTION"))
        val pre4 = snap.layer3Interpretations.first { it.ruleId == "RULE-PRE-004" }
        assertEquals("CALIBRATION", pre4.messageParams["changeType"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-010: Troca de laboratório com calibração UNKNOWN -> RULE-PRE-004 (LAB) + RULE-DATA-002")
    fun tc010_labChangeUnknownCalibration() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1968, 2, 14)),
            psaExams = listOf(
                exam("e1", "2.10", LocalDate.of(2026, 1, 10), labId = "LAB-A", calibration = CalibrationStandard.UNKNOWN),
                exam("e2", "2.50", LocalDate.of(2026, 11, 10), labId = "LAB-B", calibration = CalibrationStandard.UNKNOWN),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-PRE-004"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-DATA-002"))
        val pre4 = snap.layer3Interpretations.first { it.ruleId == "RULE-PRE-004" }
        assertEquals("LAB", pre4.messageParams["changeType"])
        assertTrue(snap.missingDataNotices.any { it.field == MissingField.CALIBRATION_STANDARD })
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-011: Normalização de 3,20 ug/L e 320 ng/dL -> ambos 3,20 ng/mL, delta 0,00")
    fun tc011_unitNormalizationUgLAndNgDl() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1971, 5, 1)),
            psaExams = listOf(
                exam("e1", "3.20", LocalDate.of(2026, 5, 1), unit = PsaUnit.UG_L),
                exam("e2", "320", LocalDate.of(2026, 11, 1), unit = PsaUnit.NG_DL),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(EngineStatus.EVALUATED, snap.engineStatus)
        assertEquals(BigDecimal("3.20"), snap.layer1Observed.normalizedExams[0].psaTotalDisplayNgMl)
        assertEquals(BigDecimal("3.20"), snap.layer1Observed.normalizedExams[1].psaTotalDisplayNgMl)
        assertEquals(BigDecimal("0.00"), snap.layer2Calculated!!.deltaPsaAbs.displayValue)
        assertEquals(BigDecimal("0.0"), snap.layer2Calculated!!.deltaPsaPct.displayValue)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-012: PSA livre (4,50) > PSA total (4,00) -> INVALID_INPUT (PSA_FREE_EXCEEDS_TOTAL)")
    fun tc012_psaFreeExceedsTotalInvalidInput() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1971, 5, 1)),
            psaExams = listOf(exam("e1", "4.00", LocalDate.of(2026, 11, 1), psaFree = "4.50")),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(EngineStatus.INVALID_INPUT, snap.engineStatus)
        val finding = snap.layer3Interpretations.single()
        assertEquals("RULE-PRE-005", finding.ruleId)
        assertEquals("PSA_FREE_EXCEEDS_TOTAL", finding.messageParams["reason"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-013: 1º exame 3,80 ng/mL em BR_CONJUNTAS_2026 -> RULE-ABS-001 (qualitativo D2) + RULE-DATA-001 + divergências")
    fun tc013_firstElevationBrConjuntas() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1972, 3, 10), guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026),
            psaExams = listOf(exam("e1", "3.80", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-ABS-001", "RULE-DATA-001", "RULE-ABS-005", "RULE-FREQ-004")))
        val abs1 = snap.layer3Interpretations.first { it.ruleId == "RULE-ABS-001" }
        assertEquals("CONFIRM_REPEAT_QUALITATIVE", abs1.messageParams["repeatWindow"])
        assertEquals(MetricStatus.INSUFFICIENT_DATA, snap.layer2Calculated!!.deltaPsaAbs.status)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-014: 1º exame 3,00 ng/mL em ACS_2026 (limiar inclusivo >= 3,00) -> RULE-ABS-001 (2 sem a 3 meses)")
    fun tc014_firstElevationAcsInclusiveThreshold() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1972, 3, 10), guidelineProfile = GuidelineProfile.ACS_2026),
            psaExams = listOf(exam("e1", "3.00", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-ABS-001"))
        val abs1 = snap.layer3Interpretations.first { it.ruleId == "RULE-ABS-001" }
        assertEquals("2_WEEKS_TO_3_MONTHS", abs1.messageParams["repeatWindow"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-015: Elevação persistente (3,90 -> 4,20 em 45d) sem RM -> RULE-ABS-002 + RULE-DENS-003 + RULE-DATA-002")
    fun tc015_persistentElevationWithoutMri() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1967, 1, 22), guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026),
            psaExams = listOf(
                exam("e1", "3.90", LocalDate.of(2026, 10, 1)),
                exam("e2", "4.20", LocalDate.of(2026, 11, 15)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-ABS-002", "RULE-DENS-003", "RULE-DATA-002")))
        assertFalse(snap.triggeredRuleIds.contains("RULE-ABS-001"))
        assertTrue(snap.missingDataNotices.any { it.field == MissingField.PROSTATE_VOLUME_FOR_PSAD })
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-016: PSA 14,50 ng/mL (> 10,00) -> RULE-ABS-003 (avaliação prioritária)")
    fun tc016_markedElevationAboveTen() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1960, 6, 30)),
            psaExams = listOf(exam("e1", "14.50", LocalDate.of(2026, 11, 28))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-ABS-003"))
        assertEquals(FindingSeverity.PRIORITY_EVALUATION, snap.layer3Interpretations.first { it.ruleId == "RULE-ABS-003" }.severity)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-017: PSA estável 1,15 -> 1,20 ng/mL em BR_CONJUNTAS_2026 -> RULE-ABS-004 (com ressalva) + RULE-FREQ-001")
    fun tc017_belowThresholdWithNonExclusionCaveat() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1970, 5, 15)),
            psaExams = listOf(
                exam("e1", "1.15", LocalDate.of(2025, 11, 10)),
                exam("e2", "1.20", LocalDate.of(2026, 11, 10)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-ABS-004", "RULE-FREQ-001")))
        val abs4 = snap.layer3Interpretations.first { it.ruleId == "RULE-ABS-004" }
        assertEquals("true", abs4.messageParams["doesNotExcludeCancerDisclaimer"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-018: Assintomático em BR_CONJUNTAS_2026 -> notas de divergência MS_INCA_BR (RULE-ABS-005) e DRE (RULE-FREQ-004)")
    fun tc018_guidelineDivergencesPolicyAndDre() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1971, 8, 8)),
            psaExams = listOf(exam("e1", "1.50", LocalDate.of(2026, 11, 1))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-ABS-005", "RULE-FREQ-004", "RULE-ABS-004")))
        val policyDiv = snap.guidelineDivergences.first { it.ruleId == "RULE-ABS-005" }
        assertTrue(policyDiv.contrastingProfiles.contains(GuidelineProfile.MS_INCA_BR))
        val dreDiv = snap.guidelineDivergences.first { it.ruleId == "RULE-FREQ-004" }
        assertTrue(dreDiv.contrastingProfiles.contains(GuidelineProfile.AUA_SUO_2026))
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-019: Elevação abrupta 1,40 -> 2,60 (+85,7%, +1,20) mesmo lab -> RULE-EVO-001")
    fun tc019_abruptRiseAboveRcv() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1969, 9, 12)),
            psaExams = listOf(
                exam("e1", "1.40", LocalDate.of(2026, 7, 15)),
                exam("e2", "2.60", LocalDate.of(2026, 11, 15)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-EVO-001", "RULE-ABS-004")))
        assertEquals(BigDecimal("1.20"), snap.layer2Calculated!!.deltaPsaAbs.displayValue)
        assertEquals(BigDecimal("85.7"), snap.layer2Calculated!!.deltaPsaPct.displayValue)
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-020: 3 exames em 24m (1,50 -> 1,85 -> 2,10) -> PSAV OLS = +0,30 ng/mL/ano (RULE-EVO-002)")
    fun tc020_psavOlsContextualTrend() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1966, 1, 10)),
            psaExams = listOf(
                exam("e1", "1.50", LocalDate.of(2024, 12, 1)),
                exam("e2", "1.85", LocalDate.of(2025, 12, 1)),
                exam("e3", "2.10", LocalDate.of(2026, 12, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(MetricStatus.APPLICABLE, snap.layer2Calculated!!.psav.status)
        assertEquals(BigDecimal("0.30"), snap.layer2Calculated!!.psav.value)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-EVO-002", "RULE-ABS-004")))
        assertFalse(snap.triggeredRuleIds.contains("RULE-EVO-003"))
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-021: PSAV +0,96 ng/mL/ano (> 0,75) com PSA 2,60 < 3,00 -> Veto explícito RULE-EVO-003")
    fun tc021_psavAloneVetoBiopsy() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1968, 4, 4)),
            psaExams = listOf(
                exam("e1", "1.00", LocalDate.of(2025, 4, 1)),
                exam("e2", "1.80", LocalDate.of(2026, 2, 1)),
                exam("e3", "2.60", LocalDate.of(2026, 12, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("0.96"), snap.layer2Calculated!!.psav.value)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-EVO-002", "RULE-EVO-003", "RULE-ABS-004")))
        val veto = snap.layer3Interpretations.first { it.ruleId == "RULE-EVO-003" }
        assertEquals("false", veto.messageParams["allowBiopsyRecommendationFromPsavAlone"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-022: Queda de PSA 4,10 -> 2,70 (-34,1%) -> RULE-EVO-004 (queda não exclui câncer)")
    fun tc022_psaDropDoesNotExcludeCancer() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1965, 11, 1)),
            psaExams = listOf(
                exam("e1", "4.10", LocalDate.of(2026, 8, 1)),
                exam("e2", "2.70", LocalDate.of(2026, 11, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("-1.40"), snap.layer2Calculated!!.deltaPsaAbs.displayValue)
        assertEquals(BigDecimal("-34.1"), snap.layer2Calculated!!.deltaPsaPct.displayValue)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-EVO-004", "RULE-ABS-004")))
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-023: %fPSA = 12,0% na zona cinzenta (5,50 / 0,66) -> RULE-FREE-001 (LOW_LT_15 + alerta in vitro)")
    fun tc023_freeToTotalLowInGreyZone() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1964, 2, 18)),
            psaExams = listOf(exam("e1", "5.50", LocalDate.of(2026, 11, 15), psaFree = "0.66")),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("12.0"), snap.layer2Calculated!!.freeToTotalRatioPct.value)
        assertTrue(snap.triggeredRuleIds.contains("RULE-FREE-001"))
        val freeFinding = snap.layer3Interpretations.first { it.ruleId == "RULE-FREE-001" }
        assertEquals("LOW_LT_15", freeFinding.messageParams["band"])
        assertEquals("true", freeFinding.messageParams["inVitroInstabilityWarning"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-024: %fPSA = 28,0% na zona cinzenta (6,00 / 1,68) -> RULE-FREE-001 (HIGH_GT_25)")
    fun tc024_freeToTotalHighInGreyZone() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1964, 2, 18)),
            psaExams = listOf(exam("e1", "6.00", LocalDate.of(2026, 11, 15), psaFree = "1.68")),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("28.0"), snap.layer2Calculated!!.freeToTotalRatioPct.value)
        val freeFinding = snap.layer3Interpretations.first { it.ruleId == "RULE-FREE-001" }
        assertEquals("HIGH_GT_25", freeFinding.messageParams["band"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-025: %fPSA = 20,0% com PSA 1,80 (< 2,50) -> RULE-FREE-002 (OUTSIDE_CLINICAL_UTILITY_ZONE)")
    fun tc025_freeToTotalOutsideGreyZone() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1971, 3, 22)),
            psaExams = listOf(exam("e1", "1.80", LocalDate.of(2026, 11, 15), psaFree = "0.36")),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("20.0"), snap.layer2Calculated!!.freeToTotalRatioPct.value)
        assertTrue(snap.layer2Calculated!!.freeToTotalRatioPct.flags.contains("OUTSIDE_CLINICAL_UTILITY_ZONE"))
        assertTrue(snap.triggeredRuleIds.contains("RULE-FREE-002"))
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-026: PSAD 0,083 (5,00 / 60 cm³ RMmp recente) -> RULE-DENS-001 (VERY_LOW)")
    fun tc026_psadVeryLowMri() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1963, 5, 5)),
            psaExams = listOf(exam("e1", "5.00", LocalDate.of(2026, 11, 20))),
            complementaryExams = listOf(
                ComplementaryExam("img1", prostateVolumeCc = BigDecimal("60.0"), modality = ImagingModality.MRI, examDate = LocalDate.of(2026, 10, 20)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("0.083"), snap.layer2Calculated!!.psad.value)
        assertEquals(BigDecimal("0.08"), snap.layer2Calculated!!.psad.displayValue)
        assertFalse(snap.layer2Calculated!!.isStaleVolume)
        val dens1 = snap.layer3Interpretations.first { it.ruleId == "RULE-DENS-001" }
        assertEquals("VERY_LOW", dens1.messageParams["band"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-027: PSAD 0,227 com US abdominal há 18m e Finasterida -> 3 flags simultâneas (STALE, US, 5-ARI)")
    fun tc027_psadHighWithStaleUsAndFiveAri() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1963, 5, 5), uses5AriStatus = true),
            psaExams = listOf(exam("e1", "5.00", LocalDate.of(2026, 11, 20))),
            medications = listOf(
                MedicationRecord("m1", MedicationType.FINASTERIDE, FiveAriDosage.FINASTERIDE_5MG, LocalDate.of(2024, 11, 1)),
            ),
            complementaryExams = listOf(
                ComplementaryExam("img1", prostateVolumeCc = BigDecimal("22.0"), modality = ImagingModality.ABDOMINAL_US, examDate = LocalDate.of(2025, 5, 10)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        val psad = snap.layer2Calculated!!.psad
        assertEquals(BigDecimal("0.227"), psad.value)
        assertTrue(psad.flags.contains("STALE_VOLUME_WARNING"))
        assertTrue(psad.flags.contains("LOW_PRECISION_VOLUME_MODALITY"))
        assertTrue(psad.flags.contains("FIVE_ARI_SUPPRESSION_CAVEAT"))
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-DENS-001", "RULE-PRE-003")))
        val dens1 = snap.layer3Interpretations.first { it.ruleId == "RULE-DENS-001" }
        assertEquals("HIGH", dens1.messageParams["band"])
        assertEquals("true", dens1.messageParams["isStaleVolume"])
        assertEquals("true", dens1.messageParams["uses5ARI"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-028: RMmp PI-RADS 3 + PSAD 0,170 (6,80 / 40 cm³) -> RULE-DENS-001 + RULE-DENS-002")
    fun tc028_piradsThreeWithPsadMatrix() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1962, 7, 11)),
            psaExams = listOf(exam("e1", "6.80", LocalDate.of(2026, 11, 10))),
            complementaryExams = listOf(
                ComplementaryExam("img1", prostateVolumeCc = BigDecimal("40.0"), modality = ImagingModality.MRI, examDate = LocalDate.of(2026, 10, 15), piradsScore = 3),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("0.170"), snap.layer2Calculated!!.psad.value)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-DENS-001", "RULE-DENS-002")))
        val dens2 = snap.layer3Interpretations.first { it.ruleId == "RULE-DENS-002" }
        assertEquals("3", dens2.messageParams["piradsScore"])
        assertEquals("PIRADS_3_PSAD_HIGH_INT_STRONGLY_CONSIDER", dens2.messageParams["matrixCell"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-029: Homem negro 46a, BR_CONJUNTAS_2026, PSA 0,90 -> RULE-RISK-001 (startAge=45) + RULE-ABS-004 + RULE-FREQ-001")
    fun tc029_highRiskBlackAncestry() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1980, 6, 1),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                isBlackOrAfricanAncestry = true,
            ),
            psaExams = listOf(exam("e1", "0.90", LocalDate.of(2026, 11, 15))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-RISK-001", "RULE-ABS-004", "RULE-FREQ-001")))
        val risk1 = snap.layer3Interpretations.first { it.ruleId == "RULE-RISK-001" }
        assertEquals("45", risk1.messageParams["startAge"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-030: Homem 41a BRCA2, EAU_2026, PSA 1,20 (> 1,00 aos 40a) -> RULE-RISK-002 + RULE-FREQ-001 (2 anos)")
    fun tc030_veryHighGeneticRiskBrca2Eau() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1985, 5, 1),
                guidelineProfile = GuidelineProfile.EAU_2026,
                hasBrcaOrHereditaryMutation = true,
                germlineMutations = setOf(GermlineMutation.BRCA2),
            ),
            psaExams = listOf(exam("e1", "1.20", LocalDate.of(2026, 11, 15))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-RISK-002", "RULE-FREQ-001", "RULE-ABS-004")))
        val freq1 = snap.layer4FollowUp.first { it.ruleId == "RULE-FREQ-001" }
        assertEquals("2", freq1.messageParams["intervalMinYears"])
        assertEquals("2", freq1.messageParams["intervalMaxYears"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-031: Homem 58a com hematúria visível e LUTS, PSA 2,10 -> RULE-RISK-003 suprime RULE-ABS-004 e RULE-FREQ-001")
    fun tc031_symptomaticOverridesAsymptomaticFlow() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1968, 3, 3),
                hasVisibleHematuria = true,
                hasLuts = true,
            ),
            psaExams = listOf(exam("e1", "2.10", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.contains("RULE-RISK-003"))
        assertFalse(snap.triggeredRuleIds.contains("RULE-ABS-004"))
        assertFalse(snap.triggeredRuleIds.contains("RULE-FREQ-001"))
        val risk3 = snap.layer3Interpretations.first { it.ruleId == "RULE-RISK-003" }
        assertEquals("true", risk3.messageParams["overrideAsymptomaticInterval"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-032: Homem 61a risco padrão, EAU_2026, PSA 1,50 (< 2,00 aos 60a) -> RULE-FREQ-001 espaçamento até 8 anos")
    fun tc032_eauExtendedIntervalUpToEightYears() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1965, 2, 1),
                guidelineProfile = GuidelineProfile.EAU_2026,
            ),
            psaExams = listOf(exam("e1", "1.50", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-FREQ-001", "RULE-ABS-004")))
        val freq1 = snap.layer4FollowUp.first { it.ruleId == "RULE-FREQ-001" }
        assertEquals("8", freq1.messageParams["intervalMaxYears"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-033: Homem 52a risco padrão, NCCN_2026, PSA 0,80 (< 1,00) -> RULE-FREQ-001 intervalo 2 a 4 anos")
    fun tc033_nccnLowBaselineIntervalTwoToFourYears() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1974, 1, 15),
                guidelineProfile = GuidelineProfile.NCCN_2026,
            ),
            psaExams = listOf(exam("e1", "0.80", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-FREQ-001", "RULE-ABS-004")))
        val freq1 = snap.layer4FollowUp.first { it.ruleId == "RULE-FREQ-001" }
        assertEquals("2", freq1.messageParams["intervalMinYears"])
        assertEquals("4", freq1.messageParams["intervalMaxYears"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-034: Homem 42a risco padrão assintomático, BR_CONJUNTAS_2026 -> RULE-FREQ-002 (< 50a)")
    fun tc034_belowScreeningStartAge() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1984, 10, 10)),
            psaExams = listOf(exam("e1", "0.60", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-FREQ-002", "RULE-ABS-004")))
        assertFalse(snap.triggeredRuleIds.contains("RULE-FREQ-001"))
        val freq2 = snap.layer3Interpretations.first { it.ruleId == "RULE-FREQ-002" }
        assertEquals("50", freq2.messageParams["recommendedStartAge"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-035: Homem 77a, BR_CONJUNTAS_2026, PSA 2,20 -> RULE-FREQ-003 (expectativa de vida não estimada pelo app)")
    fun tc035_olderAgeLifeExpectancyCaveat() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1949, 4, 4)),
            psaExams = listOf(exam("e1", "2.20", LocalDate.of(2026, 11, 20))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-FREQ-003", "RULE-ABS-004")))
        val freq3 = snap.layer3Interpretations.first { it.ruleId == "RULE-FREQ-003" }
        assertEquals("true", freq3.messageParams["appCannotEstimateLifeExpectancy"])
        assertEquals("15", freq3.messageParams["lifeExpectancyThresholdYears"])
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-036: 2 exames em 6 meses (1,50 -> 1,70) -> delta calculado (+0,20 / +13,3%), PSAV INSUFFICIENT_DATA + RULE-DATA-001")
    fun tc036_insufficientSeriesForPsav() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1971, 5, 5)),
            psaExams = listOf(
                exam("e1", "1.50", LocalDate.of(2026, 5, 1)),
                exam("e2", "1.70", LocalDate.of(2026, 11, 1)),
            ),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertEquals(BigDecimal("0.20"), snap.layer2Calculated!!.deltaPsaAbs.displayValue)
        assertEquals(BigDecimal("13.3"), snap.layer2Calculated!!.deltaPsaPct.displayValue)
        assertEquals(MetricStatus.INSUFFICIENT_DATA, snap.layer2Calculated!!.psav.status)
        assertTrue(snap.triggeredRuleIds.contains("RULE-DATA-001"))
        assertExplainabilityComplete(snap)
    }

    @Test
    @DisplayName("TC-037: PSA 4,20 sem lab, sem status 5-ARI e sem volume -> RULE-DATA-002 lista os 3 campos ausentes")
    fun tc037_missingContextualFieldsExplicitList() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(birthDate = LocalDate.of(1967, 7, 7), uses5AriStatus = null),
            psaExams = listOf(exam("e1", "4.20", LocalDate.of(2026, 11, 20), labId = null)),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        assertTrue(snap.triggeredRuleIds.containsAll(setOf("RULE-DATA-002", "RULE-ABS-001", "RULE-DATA-001")))
        val missingFields = snap.missingDataNotices.map { it.field }.toSet()
        assertEquals(
            setOf(MissingField.LABORATORY_ID, MissingField.FIVE_ARI_STATUS, MissingField.PROSTATE_VOLUME_FOR_PSAD),
            missingFields,
        )
        // Determinismo: mesma entrada gera exatamente o mesmo hash SHA-256
        val snapRepeat = engine.evaluate(input)
        assertEquals(snap.snapshotIntegrityHash, snapRepeat.snapshotIntegrityHash)
        assertNotNull(snap.snapshotIntegrityHash)
        assertEquals(64, snap.snapshotIntegrityHash.length)
        assertExplainabilityComplete(snap)
    }
}
