package com.prostatetracker.core.clinicalengine

import com.prostatetracker.core.guidelines.GuidelineProfileSpec
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ClinicalFinding
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.PreAnalyticalInterferenceEvent
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.TemporalWindowSpec
import java.time.temporal.ChronoUnit

/**
 * Resolvedor determinístico do contrato tipado `TemporalFollowUpGuidance` (Bloco A.2).
 *
 * Aplica rigorosamente a taxonomia P0-P5 e a matriz de precedência do Bloco A.1:
 * `P0 (Bloqueio) > P1 (Avaliação prioritária) > P3 (Condicionantes pré-analíticos/5-ARI) > P2 (Confirmação) > P4 (Periodicidade) > P5 (Informativo)`
 *
 * Invariantes:
 * - Jamais inventa datas ou prazos numéricos fora da fonte primária verificada.
 * - Jamais é influenciado pelo Indicador Pessoal de Atenção (`USER-INDICATOR-001`).
 * - Toda sugestão temporal condicional é estritamente opt-in (`requiresUserConfirmation = true`).
 */
internal object TemporalGuidanceResolver {

    fun resolve(
        input: ClinicalEngineInput,
        spec: GuidelineProfileSpec,
        catalogProvider: RuleCatalogProvider,
        status: EngineStatus,
        snapshotId: String,
        observedLayer: ObservedLayer,
        interpretations: List<ClinicalFinding>,
        followUps: List<ClinicalFinding>,
    ): TemporalFollowUpGuidance {
        val allFindings = interpretations + followUps
        val triggeredIds = allFindings.map { it.ruleId }.toSet()
        val latestExam = observedLayer.normalizedExams.lastOrNull()
        val examRef = latestExam?.let { listOf("exam:${it.examId}") } ?: emptyList()

        // =========================================================================
        // P0 — Bloqueios absolutos (ONCOLOGY_BLOCKED / INVALID_INPUT)
        // =========================================================================
        if (status == EngineStatus.ONCOLOGY_BLOCKED || "RULE-GATE-001" in triggeredIds) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P0_BLOCKED,
                kind = TemporalGuidanceKind.BLOCKED,
                window = null,
                requiresUserConfirmation = true,
                requiresPhysicianDiscussion = true,
                allowsManualPhysicianDate = false,
                blockReason = TemporalBlockReason.ONCOLOGY_BLOCKED,
                sourceRuleId = "RULE-GATE-001",
                suppressedRuleIds = listOf("RULE-FREQ-001", "RULE-ABS-001", "RULE-PRE-001", "RULE-PRE-002"),
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-GATE-001").referenceIds,
                justificationKey = RuleMessageKey.GATE_ONCOLOGY_BLOCKED,
                conditionsSummary = listOf("ONCOLOGY_GATE_TRIGGERED"),
                sourceDataRefs = listOf("patientProfile.oncologyHistory"),
                evaluationSnapshotId = snapshotId,
            )
        }

        if (status == EngineStatus.INVALID_INPUT || "RULE-PRE-005" in triggeredIds) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P0_BLOCKED,
                kind = TemporalGuidanceKind.BLOCKED,
                window = null,
                requiresUserConfirmation = true,
                requiresPhysicianDiscussion = false,
                allowsManualPhysicianDate = false,
                blockReason = TemporalBlockReason.INVALID_PHYSICAL_INPUT,
                sourceRuleId = "RULE-PRE-005",
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-PRE-005").referenceIds,
                justificationKey = RuleMessageKey.PRE_INVALID_PHYSICAL_INPUT,
                conditionsSummary = listOf("INVALID_PHYSICAL_INPUT"),
                sourceDataRefs = examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        if (status == EngineStatus.INSUFFICIENT_DATA || latestExam == null) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P5_INFORMATIONAL,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = TemporalBlockReason.INSUFFICIENT_CLINICAL_DATA,
                sourceRuleId = "RULE-DATA-001",
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-DATA-001").referenceIds,
                justificationKey = RuleMessageKey.DATA_INSUFFICIENT_LONGITUDINAL_SERIES,
                conditionsSummary = listOf("NO_EXAMS_RECORDED"),
                sourceDataRefs = listOf("psaExams"),
                evaluationSnapshotId = snapshotId,
            )
        }

        // =========================================================================
        // P1 — Avaliação médica prioritária (NUNCA gera janela/data automática)
        // =========================================================================
        val p1RuleOrder = listOf(
            "RULE-RISK-003" to RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL,
            "RULE-ABS-003" to RuleMessageKey.ABS_MARKED_ELEVATION_PRIORITY_EVAL,
            "RULE-PRE-003B" to RuleMessageKey.PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR,
            "RULE-ABS-002" to RuleMessageKey.ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL,
        )
        for ((ruleId, key) in p1RuleOrder) {
            if (ruleId in triggeredIds) {
                return TemporalFollowUpGuidance(
                    priority = TemporalPriority.P1_PRIORITY_MEDICAL_EVALUATION,
                    kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                    window = null,
                    blockReason = TemporalBlockReason.PRIORITY_MEDICAL_EVALUATION_REQUIRED,
                    sourceRuleId = ruleId,
                    suppressedRuleIds = listOf("RULE-FREQ-001", "RULE-ABS-001").filter { it != ruleId },
                    guidelineProfile = spec.profile,
                    guidelineVersion = spec.version,
                    ruleCatalogVersion = catalogProvider.catalogVersion,
                    referenceIds = catalogProvider.getRule(ruleId).referenceIds,
                    justificationKey = key,
                    conditionsSummary = listOf("PRIORITY_EVALUATION:$ruleId"),
                    sourceDataRefs = examRef,
                    evaluationSnapshotId = snapshotId,
                )
            }
        }

        // PI-RADS 4-5 ou PI-RADS 3 com PSAD >= 0.15 (RULE-DENS-002 com severidade PRIORITY_EVALUATION)
        val priorityPiradsFinding = allFindings.firstOrNull {
            it.ruleId == "RULE-DENS-002" && it.severity == com.prostatetracker.core.model.FindingSeverity.PRIORITY_EVALUATION
        }
        if (priorityPiradsFinding != null) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P1_PRIORITY_MEDICAL_EVALUATION,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = TemporalBlockReason.PRIORITY_MEDICAL_EVALUATION_REQUIRED,
                sourceRuleId = "RULE-DENS-002",
                suppressedRuleIds = listOf("RULE-FREQ-001"),
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-DENS-002").referenceIds,
                justificationKey = RuleMessageKey.DENS_PIRADS_PSAD_MATRIX_CONTEXT,
                conditionsSummary = listOf("PRIORITY_IMAGING_PIRADS"),
                sourceDataRefs = examRef + listOfNotNull(observedLayer.latestImaging?.let { "imaging:${it.id}" }),
                evaluationSnapshotId = snapshotId,
            )
        }

        // =========================================================================
        // P3 — Condicionantes pré-analíticos e 5-ARI (prevalece sobre P2 e P4 — MT-01/MT-02)
        // =========================================================================
        if ("RULE-PRE-001" in triggeredIds) {
            return resolvePreAnalyticalGuidance(
                input = input,
                spec = spec,
                catalogProvider = catalogProvider,
                snapshotId = snapshotId,
                latestExam = latestExam,
                suppressed = buildList {
                    if ("RULE-PRE-002" in triggeredIds) add("RULE-PRE-002")
                    if ("RULE-ABS-001" in triggeredIds) add("RULE-ABS-001")
                    add("RULE-FREQ-001")
                },
            )
        }

        if ("RULE-PRE-002" in triggeredIds) {
            val activeFiveAri = observedLayer.activeFiveAriSummary
            val startDate = activeFiveAri?.startDate
            val isContinuous = activeFiveAri?.isContinuousUse == true
            val canSuggestWindow = startDate != null && isContinuous
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P3_CONDITIONED_FOLLOW_UP,
                kind = if (canSuggestWindow) {
                    TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION
                } else {
                    TemporalGuidanceKind.INFORMATIONAL_ONLY
                },
                window = if (canSuggestWindow) {
                    TemporalWindowSpec(
                        minAmount = 6,
                        maxAmount = 12,
                        unit = TemporalUnit.MONTHS,
                        anchorType = TemporalAnchorType.MEDICATION_START_DATE,
                        anchorDate = startDate,
                        earliestDate = startDate!!.plusMonths(6),
                        latestDate = startDate.plusMonths(12),
                    )
                } else {
                    null
                },
                blockReason = if (canSuggestWindow) null else TemporalBlockReason.MISSING_MEDICATION_START_DATE,
                sourceRuleId = "RULE-PRE-002",
                suppressedRuleIds = listOf("RULE-FREQ-001"),
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-PRE-002").referenceIds,
                justificationKey = RuleMessageKey.PRE_FIVE_ARI_STABILIZING,
                conditionsSummary = listOf("FIVE_ARI_STABILIZATION_LT_6M"),
                sourceDataRefs = examRef + listOfNotNull(activeFiveAri?.let { "medication:${it.medicationType.name}" }),
                evaluationSnapshotId = snapshotId,
            )
        }

        // D6 — Primeira elevação isolada acima do nadir sob 5-ARI (orientação própria, sem prazo fixo)
        val isolatedNadirRise = allFindings.firstOrNull {
            it.messageKey == RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR
        }
        if (isolatedNadirRise != null) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P3_CONDITIONED_FOLLOW_UP,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL,
                sourceRuleId = "RULE-PRE-003",
                suppressedRuleIds = listOf("RULE-FREQ-001"),
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-PRE-003").referenceIds,
                justificationKey = RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR,
                conditionsSummary = listOf("FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR"),
                sourceDataRefs = examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        // =========================================================================
        // P2 — Confirmação de resultado (RULE-ABS-001, somente sem interferência)
        // =========================================================================
        if ("RULE-ABS-001" in triggeredIds) {
            val missingFiveAri = input.patientProfile.uses5AriStatus == null && observedLayer.activeFiveAriSummary == null
            if (missingFiveAri) {
                return TemporalFollowUpGuidance(
                    priority = TemporalPriority.P2_CONFIRMATORY_REPEAT,
                    kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                    window = null,
                    blockReason = TemporalBlockReason.MISSING_FIVE_ARI_STATUS,
                    sourceRuleId = "RULE-ABS-001",
                    suppressedRuleIds = listOf("RULE-FREQ-001"),
                    guidelineProfile = spec.profile,
                    guidelineVersion = spec.version,
                    ruleCatalogVersion = catalogProvider.catalogVersion,
                    referenceIds = catalogProvider.getRule("RULE-ABS-001").referenceIds,
                    justificationKey = RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT,
                    conditionsSummary = listOf("FIRST_ELEVATION_MISSING_5ARI_STATUS"),
                    sourceDataRefs = examRef,
                    evaluationSnapshotId = snapshotId,
                )
            }

            // D2: Apenas ACS_2026 possui janela numérica primária verificada (2 semanas a 3 meses).
            // BR_CONJUNTAS_2026, EAU_2026, AUA_SUO_2026 ("alguns meses"), NCCN_2026 permanecem qualitativas.
            val window = if (spec.profile == GuidelineProfile.ACS_2026) {
                TemporalWindowSpec(
                    minAmount = 14,
                    maxAmount = 90,
                    unit = TemporalUnit.DAYS,
                    anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE,
                    anchorDate = latestExam.collectionDate,
                    earliestDate = latestExam.collectionDate.plusWeeks(2),
                    latestDate = latestExam.collectionDate.plusMonths(3),
                )
            } else {
                null
            }

            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P2_CONFIRMATORY_REPEAT,
                kind = if (window != null) {
                    TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION
                } else {
                    TemporalGuidanceKind.INFORMATIONAL_ONLY
                },
                window = window,
                blockReason = if (window != null) null else TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL,
                sourceRuleId = "RULE-ABS-001",
                suppressedRuleIds = listOf("RULE-FREQ-001"),
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-ABS-001").referenceIds,
                justificationKey = RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT,
                conditionsSummary = listOf("FIRST_ELEVATION:${spec.profile.name}"),
                sourceDataRefs = examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        // M-04: Elevação abrupta (RULE-EVO-001) abaixo do limiar absoluto não deve gerar rotina longa automática
        if ("RULE-EVO-001" in triggeredIds) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P2_CONFIRMATORY_REPEAT,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL,
                sourceRuleId = "RULE-EVO-001",
                suppressedRuleIds = listOf("RULE-FREQ-001"),
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-EVO-001").referenceIds,
                justificationKey = RuleMessageKey.EVO_ABRUPT_RISE_CHECK_CONFOUNDERS,
                conditionsSummary = listOf("ABRUPT_PSA_RISE_NEEDS_CONFIRMATION"),
                sourceDataRefs = examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        // =========================================================================
        // P4 — Acompanhamento preventivo periódico (RULE-FREQ-001)
        // =========================================================================
        val freqFinding = followUps.firstOrNull { it.ruleId == "RULE-FREQ-001" }
        if (freqFinding != null) {
            val missingFiveAri = input.patientProfile.uses5AriStatus == null && observedLayer.activeFiveAriSummary == null
            if (missingFiveAri) {
                return TemporalFollowUpGuidance(
                    priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
                    kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                    window = null,
                    blockReason = TemporalBlockReason.MISSING_FIVE_ARI_STATUS,
                    sourceRuleId = "RULE-FREQ-001",
                    guidelineProfile = spec.profile,
                    guidelineVersion = spec.version,
                    ruleCatalogVersion = catalogProvider.catalogVersion,
                    referenceIds = catalogProvider.getRule("RULE-FREQ-001").referenceIds,
                    justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                    conditionsSummary = listOf("MISSING_5ARI_STATUS"),
                    sourceDataRefs = examRef,
                    evaluationSnapshotId = snapshotId,
                )
            }

            if (observedLayer.patientAgeYears >= spec.individualizeAge) {
                return TemporalFollowUpGuidance(
                    priority = TemporalPriority.P5_INFORMATIONAL,
                    kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                    window = null,
                    blockReason = TemporalBlockReason.AGE_REQUIRES_LIFE_EXPECTANCY_EVALUATION,
                    sourceRuleId = "RULE-FREQ-003",
                    suppressedRuleIds = listOf("RULE-FREQ-001"),
                    guidelineProfile = spec.profile,
                    guidelineVersion = spec.version,
                    ruleCatalogVersion = catalogProvider.catalogVersion,
                    referenceIds = catalogProvider.getRule("RULE-FREQ-003").referenceIds,
                    justificationKey = RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT,
                    conditionsSummary = listOf("AGE_GE_${spec.individualizeAge}"),
                    sourceDataRefs = listOf("patientProfile.birthDate") + examRef,
                    evaluationSnapshotId = snapshotId,
                )
            }

            val minYears = freqFinding.messageParams["intervalMinYears"]?.toIntOrNull()
            val maxYears = freqFinding.messageParams["intervalMaxYears"]?.toIntOrNull()
            val basis = freqFinding.messageParams["basis"] ?: "QUALITATIVE"

            if (minYears != null || maxYears != null) {
                val window = TemporalWindowSpec(
                    minAmount = minYears,
                    maxAmount = maxYears,
                    unit = TemporalUnit.YEARS,
                    anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE,
                    anchorDate = latestExam.collectionDate,
                    earliestDate = minYears?.let { latestExam.collectionDate.plusYears(it.toLong()) },
                    latestDate = maxYears?.let { latestExam.collectionDate.plusYears(it.toLong()) },
                )
                return TemporalFollowUpGuidance(
                    priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
                    kind = TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION,
                    window = window,
                    blockReason = null,
                    sourceRuleId = "RULE-FREQ-001",
                    guidelineProfile = spec.profile,
                    guidelineVersion = spec.version,
                    ruleCatalogVersion = catalogProvider.catalogVersion,
                    referenceIds = catalogProvider.getRule("RULE-FREQ-001").referenceIds,
                    justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                    conditionsSummary = listOf("GUIDELINE_INTERVAL:$basis"),
                    sourceDataRefs = listOf("patientProfile.birthDate") + examRef,
                    evaluationSnapshotId = snapshotId,
                )
            }

            val blockReason = if (basis == "NO_ROUTINE_POPULATION_SCREENING") {
                TemporalBlockReason.NON_SCREENING_POLICY
            } else {
                TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL
            }
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = blockReason,
                sourceRuleId = "RULE-FREQ-001",
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-FREQ-001").referenceIds,
                justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                conditionsSummary = listOf("QUALITATIVE_ONLY:$basis"),
                sourceDataRefs = listOf("patientProfile.birthDate") + examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        // =========================================================================
        // P5 — Informativo (abaixo da idade de início, acima do limite, etc.)
        // =========================================================================
        if ("RULE-FREQ-002" in triggeredIds) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P5_INFORMATIONAL,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = TemporalBlockReason.AGE_BELOW_GUIDELINE_START,
                sourceRuleId = "RULE-FREQ-002",
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-FREQ-002").referenceIds,
                justificationKey = RuleMessageKey.FREQ_BELOW_SCREENING_START_AGE,
                conditionsSummary = listOf("AGE_BELOW_START"),
                sourceDataRefs = listOf("patientProfile.birthDate") + examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        if ("RULE-FREQ-003" in triggeredIds) {
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P5_INFORMATIONAL,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = null,
                blockReason = TemporalBlockReason.AGE_REQUIRES_LIFE_EXPECTANCY_EVALUATION,
                sourceRuleId = "RULE-FREQ-003",
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = catalogProvider.getRule("RULE-FREQ-003").referenceIds,
                justificationKey = RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT,
                conditionsSummary = listOf("AGE_LIFE_EXPECTANCY_CAVEAT"),
                sourceDataRefs = listOf("patientProfile.birthDate") + examRef,
                evaluationSnapshotId = snapshotId,
            )
        }

        return TemporalFollowUpGuidance(
            priority = TemporalPriority.P5_INFORMATIONAL,
            kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
            window = null,
            blockReason = TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL,
            sourceRuleId = allFindings.firstOrNull()?.ruleId ?: "RULE-ABS-004",
            guidelineProfile = spec.profile,
            guidelineVersion = spec.version,
            ruleCatalogVersion = catalogProvider.catalogVersion,
            referenceIds = spec.referenceIds,
            justificationKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
            conditionsSummary = listOf("INFORMATIONAL_DEFAULT"),
            sourceDataRefs = examRef,
            evaluationSnapshotId = snapshotId,
        )
    }

    private fun resolvePreAnalyticalGuidance(
        input: ClinicalEngineInput,
        spec: GuidelineProfileSpec,
        catalogProvider: RuleCatalogProvider,
        snapshotId: String,
        latestExam: com.prostatetracker.core.model.NormalizedPsaExam,
        suppressed: List<String>,
    ): TemporalFollowUpGuidance {
        val relevantEvents = findRelevantInterferenceEvents(input.interferenceEvents, latestExam)
        val types = latestExam.interferences
        val refIds = catalogProvider.getRule("RULE-PRE-001").referenceIds
        val dataRefs = listOf("exam:${latestExam.examId}") + relevantEvents.map { "interference:${it.id}" }

        // A-02: Avalia TODAS as categorias presentes no exame, exige resolução completa de TODOS
        // os eventos clínicos do mesmo tipo e escolhe a janela mais conservadora (maior earliestDate).
        val candidateWindows = mutableListOf<Pair<String, TemporalWindowSpec>>()

        // 1. Infecção / prostatite / retenção -> TODOS os eventos relevantes devem ter resolvedDate válida
        val clinicalTypes = types.filter { it.requiresClinicalResolutionDate }
        if (clinicalTypes.isNotEmpty()) {
            val resolvedAnchors = mutableListOf<java.time.LocalDate>()
            for (type in clinicalTypes) {
                val matching = relevantEvents.filter { it.type == type }
                if (matching.isEmpty()) {
                    return buildPreAnalyticalBlocked(
                        spec, catalogProvider, snapshotId, refIds, dataRefs, suppressed,
                        TemporalBlockReason.MISSING_INTERFERENCE_RESOLUTION_DATE,
                        "PREANALYTICAL_REQUIRES_RESOLVED_DATE",
                    )
                }
                for (ev in matching) {
                    val res = ev.resolvedDate
                    val valid = res != null &&
                        !res.isAfter(input.referenceDate) &&
                        (ev.eventDate == null || !res.isBefore(ev.eventDate))
                    if (!valid) {
                        return buildPreAnalyticalBlocked(
                            spec, catalogProvider, snapshotId, refIds, dataRefs, suppressed,
                            TemporalBlockReason.MISSING_INTERFERENCE_RESOLUTION_DATE,
                            "PREANALYTICAL_REQUIRES_RESOLVED_DATE",
                        )
                    }
                    resolvedAnchors.add(res!!)
                }
            }
            val anchor = resolvedAnchors.max()
            candidateWindows.add(
                "PREANALYTICAL_POST_RESOLUTION_4_TO_6W" to TemporalWindowSpec(
                    minAmount = 4,
                    maxAmount = 6,
                    unit = TemporalUnit.WEEKS,
                    anchorType = TemporalAnchorType.INTERFERENCE_RESOLUTION_DATE,
                    anchorDate = anchor,
                    earliestDate = anchor.plusWeeks(4),
                    latestDate = anchor.plusWeeks(6),
                ),
            )
        }

        // 2. Procedimentos urológicos (biópsia, cistoscopia, cirurgia) -> >= 6 semanas da data do procedimento
        if (types.any { it.isProceduralTrauma }) {
            val procEvents = relevantEvents.filter { it.type.isProceduralTrauma }
            if (procEvents.isEmpty() || procEvents.any { it.eventDate == null || it.eventDate!!.isAfter(input.referenceDate) }) {
                return buildPreAnalyticalBlocked(
                    spec, catalogProvider, snapshotId, refIds, dataRefs, suppressed,
                    TemporalBlockReason.MISSING_INTERFERENCE_EVENT_DATE,
                    "PREANALYTICAL_PROCEDURE_MISSING_EVENT_DATE",
                )
            }
            val procedureDate = procEvents.mapNotNull { it.eventDate }.max()
            candidateWindows.add(
                "PREANALYTICAL_POST_PROCEDURE_GE_6W" to TemporalWindowSpec(
                    minAmount = 6,
                    maxAmount = null,
                    unit = TemporalUnit.WEEKS,
                    anchorType = TemporalAnchorType.INTERFERENCE_EVENT_DATE,
                    anchorDate = procedureDate,
                    earliestDate = procedureDate.plusWeeks(6),
                    latestDate = null,
                ),
            )
        }

        // 3. Fatores mecânicos (ejaculação / ciclismo) -> >= 48 horas da data do evento
        val mechanical48hTypes = setOf(
            InterferenceType.EJACULATION_LT_48H,
            InterferenceType.VIGOROUS_CYCLING_LT_48H,
        )
        if (types.any { it in mechanical48hTypes }) {
            val mechEvents = relevantEvents.filter { it.type in mechanical48hTypes }
            if (mechEvents.isEmpty() || mechEvents.any { it.eventDate == null || it.eventDate!!.isAfter(input.referenceDate) }) {
                if (candidateWindows.isEmpty()) {
                    return buildPreAnalyticalBlocked(
                        spec, catalogProvider, snapshotId, refIds, dataRefs, suppressed,
                        TemporalBlockReason.MISSING_INTERFERENCE_EVENT_DATE,
                        "PREANALYTICAL_MECHANICAL_MISSING_EVENT_DATE",
                    )
                }
            } else {
                val eventDate = mechEvents.mapNotNull { it.eventDate }.max()
                candidateWindows.add(
                    "PREANALYTICAL_MECHANICAL_48H" to TemporalWindowSpec(
                        minAmount = 48,
                        maxAmount = null,
                        unit = TemporalUnit.HOURS,
                        anchorType = TemporalAnchorType.INTERFERENCE_EVENT_DATE,
                        anchorDate = eventDate,
                        earliestDate = eventDate.plusDays(2),
                        latestDate = null,
                    ),
                )
            }
        }

        if (candidateWindows.isNotEmpty()) {
            // Seleciona a janela mais conservadora (maior earliestDate; em empate, prioriza sem limite máximo ou maior espera)
            val (conditionTag, selectedWindow) = candidateWindows.maxWith(
                compareBy<Pair<String, TemporalWindowSpec>> { it.second.earliestDate }
                    .thenBy { if (it.second.latestDate == null) 1 else 0 },
            )
            return TemporalFollowUpGuidance(
                priority = TemporalPriority.P3_CONDITIONED_FOLLOW_UP,
                kind = TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION,
                window = selectedWindow,
                blockReason = null,
                sourceRuleId = "RULE-PRE-001",
                suppressedRuleIds = suppressed,
                guidelineProfile = spec.profile,
                guidelineVersion = spec.version,
                ruleCatalogVersion = catalogProvider.catalogVersion,
                referenceIds = refIds,
                justificationKey = RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED,
                conditionsSummary = listOf(conditionTag),
                sourceDataRefs = dataRefs,
                evaluationSnapshotId = snapshotId,
            )
        }

        // 4. Pós-DRE / massagem prostática isolada -> somente informativo
        return buildPreAnalyticalBlocked(
            spec, catalogProvider, snapshotId, refIds, dataRefs, suppressed,
            TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL,
            "PREANALYTICAL_POST_DRE_INFORMATIONAL",
        )
    }

    private fun buildPreAnalyticalBlocked(
        spec: GuidelineProfileSpec,
        catalogProvider: RuleCatalogProvider,
        snapshotId: String,
        refIds: List<String>,
        dataRefs: List<String>,
        suppressed: List<String>,
        reason: TemporalBlockReason,
        conditionTag: String,
    ): TemporalFollowUpGuidance = TemporalFollowUpGuidance(
        priority = TemporalPriority.P3_CONDITIONED_FOLLOW_UP,
        kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
        window = null,
        blockReason = reason,
        sourceRuleId = "RULE-PRE-001",
        suppressedRuleIds = suppressed,
        guidelineProfile = spec.profile,
        guidelineVersion = spec.version,
        ruleCatalogVersion = catalogProvider.catalogVersion,
        referenceIds = refIds,
        justificationKey = RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED,
        conditionsSummary = listOf(conditionTag),
        sourceDataRefs = dataRefs,
        evaluationSnapshotId = snapshotId,
    )

    private fun findRelevantInterferenceEvents(
        events: List<PreAnalyticalInterferenceEvent>,
        exam: com.prostatetracker.core.model.NormalizedPsaExam,
    ): List<PreAnalyticalInterferenceEvent> = events.filter { event ->
        if (event.examId != null) {
            event.examId == exam.examId
        } else if (event.eventDate != null) {
            val days = ChronoUnit.DAYS.between(event.eventDate, exam.collectionDate)
            val maxDays = if (event.type.isMajorClinicalOrTrauma) 42L else 2L
            days in 0L..maxDays
        } else {
            false
        }
    }
}
