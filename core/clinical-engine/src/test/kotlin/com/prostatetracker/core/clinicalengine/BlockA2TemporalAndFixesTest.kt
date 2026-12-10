package com.prostatetracker.core.clinicalengine

import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GermlineMutation
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PreAnalyticalInterferenceEvent
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.personal.PersonalAttentionConfig
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluator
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

@DisplayName("Bloco A.2 — Correções Clínicas D1-D9 e Contrato Temporal Tipado")
class BlockA2TemporalAndFixesTest {

    private val refDate = LocalDate.of(2026, 12, 9)
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC)
    private val engine = DefaultClinicalEngine(RuleCatalogProvider(), fixedClock)

    private fun psaExam(
        id: String,
        value: String?,
        date: LocalDate,
        unit: PsaUnit = PsaUnit.NG_ML,
        isUndetectable: Boolean = false,
        detectionLimitNgMl: String? = null,
        interferences: Set<InterferenceType> = emptySet(),
    ) = PsaExam(
        id = id,
        psaTotalOriginal = value?.let(::BigDecimal),
        originalUnit = unit,
        isUndetectable = isUndetectable,
        detectionLimitNgMl = detectionLimitNgMl?.let(::BigDecimal),
        collectionDate = date,
        laboratoryId = "lab-a",
        interferences = interferences,
    )

    @Test
    @DisplayName("D1: BR_CONJUNTAS_2026 não emite intervalo numérico artificial (qualitativo individualizado)")
    fun d1_brConjuntasQualitativeWithoutArtificialYears() {
        val input = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1962, 5, 1), // 64a
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            ),
            psaExams = listOf(psaExam("e1", "0.80", LocalDate.of(2026, 11, 15))),
            referenceDate = refDate,
        )
        val snap = engine.evaluate(input)
        val freq = snap.layer4FollowUp.first { it.ruleId == "RULE-FREQ-001" }
        assertNull(freq.messageParams["intervalMinYears"])
        assertNull(freq.messageParams["intervalMaxYears"])
        assertEquals("BR_2026_AGE_GT_60_PSA_LT_1_EXTENDED_QUALITATIVE", freq.messageParams["basis"])

        val guidance = assertNotNullAndReturn(snap.temporalGuidance)
        assertEquals(TemporalPriority.P4_PERIODIC_PREVENTIVE, guidance.priority)
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, guidance.kind)
        assertNull(guidance.window)
        assertEquals(TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL, guidance.blockReason)
        assertTrue(guidance.allowsManualPhysicianDate)
    }

    @Test
    @DisplayName("D2: RULE-ABS-001 qualitativo na BR/EAU/AUA e com janela 2 sem–3m apenas na ACS_2026")
    fun d2_abs001QualitativeExceptAcs() {
        val brInput = ClinicalEngineInput(
            patientProfile = PatientProfile(
                birthDate = LocalDate.of(1970, 1, 1),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            ),
            psaExams = listOf(psaExam("e1", "4.10", LocalDate.of(2026, 12, 1))),
            referenceDate = refDate,
        )
        val brSnap = engine.evaluate(brInput)
        val brGuidance = assertNotNullAndReturn(brSnap.temporalGuidance)
        assertEquals(TemporalPriority.P2_CONFIRMATORY_REPEAT, brGuidance.priority)
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, brGuidance.kind)
        assertNull(brGuidance.window)
        assertEquals(TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL, brGuidance.blockReason)

        val acsInput = brInput.copy(
            patientProfile = brInput.patientProfile.copy(guidelineProfile = GuidelineProfile.ACS_2026),
            guidelineProfile = GuidelineProfile.ACS_2026,
        )
        val acsSnap = engine.evaluate(acsInput)
        val acsGuidance = assertNotNullAndReturn(acsSnap.temporalGuidance)
        assertEquals(TemporalPriority.P2_CONFIRMATORY_REPEAT, acsGuidance.priority)
        assertEquals(TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION, acsGuidance.kind)
        assertNotNull(acsGuidance.window)
        assertEquals(14, acsGuidance.window!!.minAmount)
        assertEquals(90, acsGuidance.window!!.maxAmount)
        assertEquals(TemporalUnit.DAYS, acsGuidance.window!!.unit)
        assertEquals(LocalDate.of(2026, 12, 15), acsGuidance.window!!.earliestDate)
        assertEquals(LocalDate.of(2027, 3, 1), acsGuidance.window!!.latestDate)
    }

    @Test
    @DisplayName("D3: EAU_2026 emite apenas 2 anos (risco), até 8 anos (sem piso artificial) e qualitativo no ramo intermediário")
    fun d3_eauOnlyPublishedBenchmarks() {
        // Marco 1: 62a, PSA 2.40 -> 2 anos
        val highSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(
                    birthDate = LocalDate.of(1964, 1, 1),
                    guidelineProfile = GuidelineProfile.EAU_2026,
                ),
                psaExams = listOf(psaExam("e1", "2.40", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        val highWindow = highSnap.temporalGuidance!!.window!!
        assertEquals(2, highWindow.minAmount)
        assertEquals(2, highWindow.maxAmount)
        assertEquals(TemporalUnit.YEARS, highWindow.unit)

        // Marco 2: 62a, PSA 1.20 -> até 8 anos (minAmount = null, sem piso artificial de 4 anos)
        val lowSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(
                    birthDate = LocalDate.of(1964, 1, 1),
                    guidelineProfile = GuidelineProfile.EAU_2026,
                ),
                psaExams = listOf(psaExam("e1", "1.20", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        val lowWindow = lowSnap.temporalGuidance!!.window!!
        assertNull(lowWindow.minAmount)
        assertEquals(8, lowWindow.maxAmount)
        assertNull(lowWindow.earliestDate)
        assertEquals(LocalDate.of(2034, 11, 1), lowWindow.latestDate)

        // Ramo intermediário: 52a, PSA 1.80 -> sem interpolação (qualitativo)
        val midSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(
                    birthDate = LocalDate.of(1974, 1, 1),
                    guidelineProfile = GuidelineProfile.EAU_2026,
                ),
                psaExams = listOf(psaExam("e1", "1.80", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, midSnap.temporalGuidance!!.kind)
        assertNull(midSnap.temporalGuidance!!.window)
    }

    @Test
    @DisplayName("D4: USPSTF_2018 não inventa periodicidade numérica de 2-4 anos")
    fun d4_uspstfNoInventedInterval() {
        val snap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(
                    birthDate = LocalDate.of(1966, 1, 1), // 60a
                    guidelineProfile = GuidelineProfile.USPSTF_2018,
                ),
                psaExams = listOf(psaExam("e1", "1.40", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        val freq = snap.layer4FollowUp.first { it.ruleId == "RULE-FREQ-001" }
        assertNull(freq.messageParams["intervalMinYears"])
        assertNull(freq.messageParams["intervalMaxYears"])
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, snap.temporalGuidance!!.kind)
        assertNull(snap.temporalGuidance!!.window)
    }

    @Test
    @DisplayName("D5: UK_NSC_NICE_2026 exige BRCA2 + 45-61a + histórico familiar (não amplia por inferência)")
    fun d5_ukNscRequiresFamilyHistoryWithBrca2() {
        val baseProfile = PatientProfile(
            birthDate = LocalDate.of(1976, 1, 1), // 50a
            guidelineProfile = GuidelineProfile.UK_NSC_NICE_2026,
            germlineMutations = setOf(GermlineMutation.BRCA2),
            hasFamilyHistoryProstateCancer = false,
        )
        val withoutFh = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = baseProfile,
                psaExams = listOf(psaExam("e1", "1.10", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, withoutFh.temporalGuidance!!.kind)
        assertEquals(TemporalBlockReason.NON_SCREENING_POLICY, withoutFh.temporalGuidance!!.blockReason)
        assertNull(withoutFh.temporalGuidance!!.window)

        val withFh = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = baseProfile.copy(hasFamilyHistoryProstateCancer = true),
                psaExams = listOf(psaExam("e1", "1.10", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        assertEquals(TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION, withFh.temporalGuidance!!.kind)
        assertEquals(2, withFh.temporalGuidance!!.window!!.minAmount)
        assertEquals(2, withFh.temporalGuidance!!.window!!.maxAmount)
    }

    @Test
    @DisplayName("D6: 5-ARI distingue 1ª elevação isolada acima do nadir (P3 informativa) de elevação confirmada (RULE-PRE-003B P1)")
    fun d6_fiveAriIsolatedVsConfirmedRise() {
        val med = MedicationRecord(
            id = "m1",
            type = MedicationType.FINASTERIDE,
            dosage = FiveAriDosage.FINASTERIDE_5MG,
            startDate = LocalDate.of(2025, 1, 1),
            isContinuousUse = true,
            isActive = true,
        )
        val profile = PatientProfile(
            birthDate = LocalDate.of(1966, 1, 1),
            guidelineProfile = GuidelineProfile.EAU_2026,
            uses5AriStatus = true,
        )
        // 1ª elevação isolada sobre nadir (1.00 -> 1.40)
        val isolatedSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                medications = listOf(med),
                psaExams = listOf(
                    psaExam("e1", "1.00", LocalDate.of(2025, 10, 1)),
                    psaExam("e2", "1.40", LocalDate.of(2026, 11, 1)),
                ),
                referenceDate = refDate,
            ),
        )
        assertFalse("RULE-PRE-003B" in isolatedSnap.triggeredRuleIds)
        assertFalse("RULE-FREQ-001" in isolatedSnap.triggeredRuleIds)
        assertTrue(isolatedSnap.layer3Interpretations.any { it.messageKey == RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR })
        assertEquals(TemporalPriority.P3_CONDITIONED_FOLLOW_UP, isolatedSnap.temporalGuidance!!.priority)
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, isolatedSnap.temporalGuidance!!.kind)
        assertNull(isolatedSnap.temporalGuidance!!.window)

        // 2ª elevação consecutiva sobre nadir (1.00 -> 1.40 -> 1.65) -> RULE-PRE-003B (P1)
        val confirmedSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                medications = listOf(med),
                psaExams = listOf(
                    psaExam("e1", "1.00", LocalDate.of(2025, 10, 1)),
                    psaExam("e2", "1.40", LocalDate.of(2026, 10, 1)),
                    psaExam("e3", "1.65", LocalDate.of(2026, 11, 20)),
                ),
                referenceDate = refDate,
            ),
        )
        assertTrue("RULE-PRE-003B" in confirmedSnap.triggeredRuleIds)
        assertEquals(TemporalPriority.P1_PRIORITY_MEDICAL_EVALUATION, confirmedSnap.temporalGuidance!!.priority)
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, confirmedSnap.temporalGuidance!!.kind)
        assertNull(confirmedSnap.temporalGuidance!!.window)
    }

    @Test
    @DisplayName("D7 + MT-01 + MT-02: ITU sem resolvedDate bloqueia janela; com resolvedDate sugere 4-6 sem pós-resolução e prevalece sobre ABS-001/FREQ-001")
    fun d7_mt01_mt02_interferenceResolutionAndPrecedence() {
        val profile = PatientProfile(
            birthDate = LocalDate.of(1966, 1, 1),
            guidelineProfile = GuidelineProfile.ACS_2026,
        )
        val examDate = LocalDate.of(2026, 11, 20)
        // Sem resolvedDate: bloqueia janela e prevalece sobre ABS-001
        val unresolvedSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(psaExam("e1", "4.80", examDate, interferences = setOf(InterferenceType.UTI_ACTIVE_OR_LT_6W))),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent(
                        id = "ev1",
                        examId = "e1",
                        type = InterferenceType.UTI_ACTIVE_OR_LT_6W,
                        eventDate = LocalDate.of(2026, 11, 15),
                        resolvedDate = null,
                    ),
                ),
                referenceDate = refDate,
            ),
        )
        assertFalse("RULE-FREQ-001" in unresolvedSnap.triggeredRuleIds)
        val abs1 = unresolvedSnap.layer3Interpretations.first { it.ruleId == "RULE-ABS-001" }
        assertEquals("true", abs1.messageParams["suppressedByPreAnalytical"])
        val g1 = unresolvedSnap.temporalGuidance!!
        assertEquals(TemporalPriority.P3_CONDITIONED_FOLLOW_UP, g1.priority)
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, g1.kind)
        assertEquals(TemporalBlockReason.MISSING_INTERFERENCE_RESOLUTION_DATE, g1.blockReason)
        assertEquals("RULE-PRE-001", g1.sourceRuleId)
        assertTrue("RULE-ABS-001" in g1.suppressedRuleIds)

        // Com resolvedDate: sugere 4-6 semanas a partir de resolvedDate
        val resolvedDate = LocalDate.of(2026, 11, 25)
        val resolvedSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(psaExam("e1", "4.80", examDate, interferences = setOf(InterferenceType.UTI_ACTIVE_OR_LT_6W))),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent(
                        id = "ev1",
                        examId = "e1",
                        type = InterferenceType.UTI_ACTIVE_OR_LT_6W,
                        eventDate = LocalDate.of(2026, 11, 15),
                        resolvedDate = resolvedDate,
                    ),
                ),
                referenceDate = refDate,
            ),
        )
        val g2 = resolvedSnap.temporalGuidance!!
        assertEquals(TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION, g2.kind)
        assertEquals(TemporalAnchorType.INTERFERENCE_RESOLUTION_DATE, g2.window!!.anchorType)
        assertEquals(resolvedDate, g2.window!!.anchorDate)
        assertEquals(resolvedDate.plusWeeks(4), g2.window!!.earliestDate)
        assertEquals(resolvedDate.plusWeeks(6), g2.window!!.latestDate)
    }

    @Test
    @DisplayName("MT-01: RULE-PRE-002 (5-ARI < 6 meses) suprime RULE-FREQ-001")
    fun mt01_fiveAriStabilizingSuppressesFreq001() {
        val snap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(
                    birthDate = LocalDate.of(1966, 1, 1),
                    guidelineProfile = GuidelineProfile.NCCN_2026,
                    uses5AriStatus = true,
                ),
                medications = listOf(
                    MedicationRecord(
                        id = "m1",
                        type = MedicationType.FINASTERIDE,
                        startDate = LocalDate.of(2026, 9, 1),
                        isContinuousUse = true,
                        isActive = true,
                    ),
                ),
                psaExams = listOf(psaExam("e1", "1.80", LocalDate.of(2026, 11, 20))),
                referenceDate = refDate,
            ),
        )
        assertTrue("RULE-PRE-002" in snap.triggeredRuleIds)
        assertFalse("RULE-FREQ-001" in snap.triggeredRuleIds)
        val g = snap.temporalGuidance!!
        assertEquals(TemporalPriority.P3_CONDITIONED_FOLLOW_UP, g.priority)
        assertEquals("RULE-PRE-002", g.sourceRuleId)
        assertEquals(TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION, g.kind)
        assertEquals(6, g.window!!.minAmount)
        assertEquals(12, g.window!!.maxAmount)
        assertEquals(TemporalUnit.MONTHS, g.window!!.unit)
    }

    @Test
    @DisplayName("MT-03: PSA indetectável com detectionLimitNgMl nas unidades NG_DL e PG_ML não sofre dupla conversão")
    fun mt03_undetectableNoDoubleConversion() {
        val ngDlSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1)),
                psaExams = listOf(
                    psaExam(
                        id = "e1",
                        value = null,
                        date = LocalDate.of(2026, 11, 1),
                        unit = PsaUnit.NG_DL,
                        isUndetectable = true,
                        detectionLimitNgMl = "0.05",
                    ),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(0, BigDecimal("0.05").compareTo(ngDlSnap.layer1Observed.normalizedExams.single().psaTotalNgMl))

        val pgMlSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1)),
                psaExams = listOf(
                    psaExam(
                        id = "e2",
                        value = null,
                        date = LocalDate.of(2026, 11, 1),
                        unit = PsaUnit.PG_ML,
                        isUndetectable = true,
                        detectionLimitNgMl = "0.05",
                    ),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(0, BigDecimal("0.05").compareTo(pgMlSnap.layer1Observed.normalizedExams.single().psaTotalNgMl))
    }

    @Test
    @DisplayName("Bloqueio temporal absoluto para ONCOLOGY_BLOCKED e isolamento total de USER-INDICATOR-001")
    fun oncologyBlockedAndPersonalIndicatorIsolation() {
        val oncSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(
                    birthDate = LocalDate.of(1964, 1, 1),
                    hasPriorProstateCancerDiagnosis = true,
                ),
                psaExams = listOf(psaExam("e1", "0.20", LocalDate.of(2026, 11, 1))),
                referenceDate = refDate,
            ),
        )
        val g = assertNotNullAndReturn(oncSnap.temporalGuidance)
        assertEquals(TemporalPriority.P0_BLOCKED, g.priority)
        assertEquals(TemporalGuidanceKind.BLOCKED, g.kind)
        assertEquals(TemporalBlockReason.ONCOLOGY_BLOCKED, g.blockReason)
        assertNull(g.window)
        assertFalse(g.allowsManualPhysicianDate)
        assertTrue(g.isPersonalIndicatorExcluded)

        // Indicador Pessoal ativo e disparado não gera TemporalFollowUpGuidance nem altera o motor
        val personalEval = PersonalAttentionEvaluator.evaluate(
            config = PersonalAttentionConfig(enabled = true, absoluteDeltaThresholdNgMl = BigDecimal("0.40")),
            chronologicalExams = listOf(
                psaExam("e1", "1.10", LocalDate.of(2025, 11, 1)),
                psaExam("e2", "1.60", LocalDate.of(2026, 11, 1)),
            ),
        )
        assertTrue(personalEval.isActive)
        assertNotNull(personalEval.latestMatch)
        assertTrue(oncSnap.temporalGuidance!!.isPersonalIndicatorExcluded)
    }

    @Test
    @DisplayName("A-01: snapshotIntegrityHash e snapshotId mudam quando resolvedDate é informada")
    fun a01_snapshotIntegrityHashReflectsTemporalGuidanceAndResolvedDate() {
        val profile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1), guidelineProfile = GuidelineProfile.ACS_2026)
        val examDate = LocalDate.of(2026, 11, 20)
        val snapWithout = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(psaExam("e1", "4.20", examDate, interferences = setOf(InterferenceType.UTI_ACTIVE_OR_LT_6W))),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent("ev1", "e1", InterferenceType.UTI_ACTIVE_OR_LT_6W, LocalDate.of(2026, 11, 15), null),
                ),
                referenceDate = refDate,
            ),
        )
        val snapWith = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(psaExam("e1", "4.20", examDate, interferences = setOf(InterferenceType.UTI_ACTIVE_OR_LT_6W))),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent("ev1", "e1", InterferenceType.UTI_ACTIVE_OR_LT_6W, LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 25)),
                ),
                referenceDate = refDate,
            ),
        )
        assertTrue(snapWithout.snapshotIntegrityHash != snapWith.snapshotIntegrityHash)
        assertTrue(snapWithout.snapshotId != snapWith.snapshotId)
    }

    @Test
    @DisplayName("A-02: Múltiplas interferências simultâneas (ITU resolvida + biópsia recente) escolhem janela mais conservadora; 2º evento sem resolvedDate bloqueia")
    fun a02_multipleInterferencesChooseMostConservativeAndRequireAllResolved() {
        val profile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1), guidelineProfile = GuidelineProfile.EAU_2026)
        val examDate = LocalDate.of(2026, 11, 28)
        // ITU resolvida em 01/11 (earliest 29/11) + biópsia em 25/11 (earliest 06/01/2027) -> deve prevalecer biópsia!
        val mixedSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(
                    psaExam(
                        "e1",
                        "5.00",
                        examDate,
                        interferences = setOf(
                            InterferenceType.UTI_ACTIVE_OR_LT_6W,
                            InterferenceType.PROSTATE_BIOPSY_OR_CYSTOSCOPY_OR_SURGERY_LT_6W,
                        ),
                    ),
                ),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent("ev1", "e1", InterferenceType.UTI_ACTIVE_OR_LT_6W, LocalDate.of(2026, 10, 25), LocalDate.of(2026, 11, 1)),
                    PreAnalyticalInterferenceEvent("ev2", "e1", InterferenceType.PROSTATE_BIOPSY_OR_CYSTOSCOPY_OR_SURGERY_LT_6W, LocalDate.of(2026, 11, 25), null),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION, mixedSnap.temporalGuidance!!.kind)
        assertEquals(LocalDate.of(2027, 1, 6), mixedSnap.temporalGuidance!!.window!!.earliestDate)

        // Dois eventos de ITU: um resolvido e outro sem resolvedDate -> deve bloquear!
        val partialSnap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = profile,
                psaExams = listOf(psaExam("e1", "5.00", examDate, interferences = setOf(InterferenceType.UTI_ACTIVE_OR_LT_6W))),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent("ev1", "e1", InterferenceType.UTI_ACTIVE_OR_LT_6W, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10)),
                    PreAnalyticalInterferenceEvent("ev2", "e1", InterferenceType.UTI_ACTIVE_OR_LT_6W, LocalDate.of(2026, 11, 20), null),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(TemporalGuidanceKind.INFORMATIONAL_ONLY, partialSnap.temporalGuidance!!.kind)
        assertEquals(TemporalBlockReason.MISSING_INTERFERENCE_RESOLUTION_DATE, partialSnap.temporalGuidance!!.blockReason)
    }

    @Test
    @DisplayName("A-03: resolvedDate anterior a eventDate é rejeitada no Estágio 1 com INVALID_INPUT")
    fun a03_invalidResolvedDateBeforeEventRejectedAtStage1() {
        val snap = engine.evaluate(
            ClinicalEngineInput(
                patientProfile = PatientProfile(birthDate = LocalDate.of(1966, 1, 1)),
                psaExams = listOf(psaExam("e1", "4.00", LocalDate.of(2026, 11, 20))),
                interferenceEvents = listOf(
                    PreAnalyticalInterferenceEvent(
                        id = "ev-bad",
                        examId = "e1",
                        type = InterferenceType.UTI_ACTIVE_OR_LT_6W,
                        eventDate = LocalDate.of(2026, 11, 15),
                        resolvedDate = LocalDate.of(2026, 11, 10),
                    ),
                ),
                referenceDate = refDate,
            ),
        )
        assertEquals(com.prostatetracker.core.model.EngineStatus.INVALID_INPUT, snap.engineStatus)
        assertEquals(TemporalPriority.P0_BLOCKED, snap.temporalGuidance!!.priority)
    }

    private fun <T> assertNotNullAndReturn(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
