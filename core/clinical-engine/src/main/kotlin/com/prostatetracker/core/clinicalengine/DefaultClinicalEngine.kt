package com.prostatetracker.core.clinicalengine

import com.prostatetracker.core.guidelines.GuidelineProfileSpec
import com.prostatetracker.core.guidelines.MpMriRecommendationStrength
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalculatedIndicators
import com.prostatetracker.core.model.CalculatedMetric
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalEngine
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ClinicalFinding
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.ExplainabilityRecord
import com.prostatetracker.core.model.FindingLayer
import com.prostatetracker.core.model.FindingSeverity
import com.prostatetracker.core.model.FiveAriObservedSummary
import com.prostatetracker.core.model.FreeToTotalBand
import com.prostatetracker.core.model.GermlineMutation
import com.prostatetracker.core.model.GuidelineDivergenceNote
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InputErrorReason
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.LabChangeType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.MissingDataNotice
import com.prostatetracker.core.model.MissingField
import com.prostatetracker.core.model.NormalizedPsaExam
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.PsadBand
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.RiskTier
import com.prostatetracker.core.model.RuleMessageKey
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Clock
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/**
 * Motor Clínico Determinístico de 6 Estágios — PROSTATE TRACKER (v1).
 *
 * - 100% determinístico (função pura dado `input` + `catalogProvider` + `clock`).
 * - Zero IA generativa, zero dependências Android, zero strings humanas de UI.
 * - Implementa todas as 29 regras + subcondição `RULE-PRE-003B`.
 * - Precedência absoluta de `RULE-GATE-001` (`ONCOLOGY_BLOCKED`).
 */
class DefaultClinicalEngine(
    private val catalogProvider: RuleCatalogProvider = RuleCatalogProvider(),
    private val clock: Clock = Clock.systemUTC(),
) : ClinicalEngine {

    private companion object {
        val TEN_NG_ML = BigDecimal("10.00")
        val THREE_NG_ML = BigDecimal("3.00")
        val TWO_POINT_FIVE_NG_ML = BigDecimal("2.50")
        val TWO_NG_ML = BigDecimal("2.00")
        val ONE_NG_ML = BigDecimal("1.00")
        val ZERO_POINT_SEVEN_FIVE = BigDecimal("0.75")
        val ZERO_POINT_FIVE = BigDecimal("0.50")
        val FIFTY_PERCENT = BigDecimal("50.0")
        val FIFTEEN_PERCENT = BigDecimal("15.0")
        val TWENTY_FIVE_PERCENT = BigDecimal("25.0")
        val PSAD_VERY_LOW_CUTOFF = BigDecimal("0.10")
        val PSAD_LOW_INT_CUTOFF = BigDecimal("0.15")
        val PSAD_HIGH_INT_CUTOFF = BigDecimal("0.20")
        const val MIN_CONFIRMATION_INTERVAL_DAYS = 14L
        const val MAX_VOLUME_AGE_DAYS = 365L
    }

    override fun evaluate(input: ClinicalEngineInput): ClinicalInterpretationSnapshot {
        val profile = input.patientProfile
        val spec = catalogProvider.getProfileSpec(input.guidelineProfile)
        val patientAge = Period.between(profile.birthDate, input.referenceDate).years.coerceAtLeast(0)

        // =========================================================================
        // ESTÁGIO 1 — Validação Física & Normalização de Unidades (RULE-PRE-005)
        // =========================================================================
        val stage1 = validateAndNormalizeStage1(input, spec, patientAge)
        if (stage1.invalidSnapshot != null) {
            return stage1.invalidSnapshot
        }

        val normalizedExams = stage1.normalizedExams
        val latestExam = normalizedExams.lastOrNull()
        val latestImaging = stage1.sortedImaging.lastOrNull()
        val activeFiveAri = resolveActiveFiveAri(input.medications, latestExam?.collectionDate ?: input.referenceDate)
        val allInterferences = normalizedExams.flatMap { it.interferences }.toSet()

        val observedLayer = ObservedLayer(
            patientAgeYears = patientAge,
            riskTier = profile.riskTier,
            normalizedExams = normalizedExams,
            latestImaging = latestImaging,
            activeFiveAriSummary = activeFiveAri,
            reportedInterferences = allInterferences,
        )

        // =========================================================================
        // ESTÁGIO 2 — Gate Oncológico Obrigatório (RULE-GATE-001, Precedência Absoluta)
        // =========================================================================
        val oncologyTriggers = profile.activeOncologyTriggers()
        if (oncologyTriggers.isNotEmpty()) {
            val gateFinding = buildFinding(
                index = 1,
                ruleId = "RULE-GATE-001",
                layer = FindingLayer.INTERPRETATION,
                severity = FindingSeverity.BLOCKED,
                messageKey = RuleMessageKey.GATE_ONCOLOGY_BLOCKED,
                messageParams = mapOf(
                    "triggers" to oncologyTriggers.joinToString(",") { it.name },
                ),
                analyzedDataRefs = listOf("patientProfile.oncologyHistory") +
                    normalizedExams.map { "exam:${it.examId}" },
                spec = spec,
                interferenceFactors = emptyList(),
                missingData = emptyList(),
                followUpGuidanceKey = RuleMessageKey.GATE_ONCOLOGY_BLOCKED,
            )

            return assembleSnapshot(
                input = input,
                status = EngineStatus.ONCOLOGY_BLOCKED,
                observedLayer = observedLayer,
                calculatedIndicators = null,
                interpretations = listOf(gateFinding),
                followUps = emptyList(),
                divergences = emptyList(),
                missingDataNotices = emptyList(),
            )
        }

        // Sem exames registrados -> INSUFFICIENT_DATA
        if (latestExam == null) {
            val missingNotice = MissingDataNotice(
                field = MissingField.LABORATORY_ID,
                messageKey = RuleMessageKey.DATA_INSUFFICIENT_LONGITUDINAL_SERIES,
                affectedAnalyses = listOf("PSA_EVALUATION", "DELTA", "PSAV"),
            )
            val dataFinding = buildFinding(
                index = 1,
                ruleId = "RULE-DATA-001",
                layer = FindingLayer.INTERPRETATION,
                severity = FindingSeverity.INSUFFICIENT_DATA,
                messageKey = RuleMessageKey.DATA_INSUFFICIENT_LONGITUDINAL_SERIES,
                messageParams = mapOf("examCount" to "0", "missingFor" to "PSA_EVALUATION,DELTA,PSAV"),
                analyzedDataRefs = listOf("psaExams:empty"),
                spec = spec,
                interferenceFactors = emptyList(),
                missingData = listOf("PSA_EXAMS"),
                followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
            )
            return assembleSnapshot(
                input = input,
                status = EngineStatus.INSUFFICIENT_DATA,
                observedLayer = observedLayer,
                calculatedIndicators = CalculatedIndicators.empty(MetricStatus.INSUFFICIENT_DATA),
                interpretations = listOf(dataFinding),
                followUps = emptyList(),
                divergences = emptyList(),
                missingDataNotices = listOf(missingNotice),
            )
        }

        // =========================================================================
        // ESTÁGIO 3 — Detecção de Interferências & Comparabilidade Laboratorial
        // =========================================================================
        val previousExam = if (normalizedExams.size >= 2) normalizedExams[normalizedExams.size - 2] else null
        val labChange = detectLabOrAssayChange(latestExam, previousExam)
        val hasLabChangeInSeries = detectAnyLabChangeInSeries(normalizedExams)
        val hasFiveAriTransitionInWindow = detectFiveAriTransitionInWindow(input.medications, normalizedExams)

        val activeInterferenceLabels = buildList {
            latestExam.interferences.forEach { add(it.name) }
            if (activeFiveAri != null) add("ACTIVE_5ARI:${activeFiveAri.medicationType.name}")
            if (labChange != null) add("LAB_CHANGE:${labChange.name}")
        }

        // =========================================================================
        // ESTÁGIO 4 — Cálculo Matemático (Camada 2 — CALCULATED)
        // =========================================================================
        val deltaResult = if (previousExam != null) {
            ClinicalMath.calculateDelta(
                current = latestExam,
                previous = previousExam,
                labChanged = labChange != null,
            )
        } else {
            ClinicalMath.DeltaCalculationResult(
                deltaAbs = CalculatedMetric(MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-DELTA-001"),
                deltaPct = CalculatedMetric(MetricStatus.INSUFFICIENT_DATA, unit = "%", formulaId = "FORMULA-DELTA-001"),
                deltaDays = null,
            )
        }

        val freeRatioMetric = ClinicalMath.calculateFreeToTotalRatioPercent(
            psaFreeNgMl = latestExam.psaFreeNgMl,
            psaTotalNgMl = latestExam.psaTotalNgMl,
            isTotalUndetectable = latestExam.isUndetectable,
        )

        val validPsavPoints = normalizedExams
            .filter { !it.isConfoundedPreAnalytical && !it.isUndetectable }
            .map { ClinicalMath.PsavPoint(it.collectionDate, it.psaTotalNgMl) }
        val psavResult = ClinicalMath.calculatePsavOls(
            points = validPsavPoints,
            hasFiveAriTransitionInWindow = hasFiveAriTransitionInWindow,
            hasLabChangeInSeries = hasLabChangeInSeries,
        )

        val imagingVolumeExact = latestImaging?.let { extractVolumeCcExact(it) }
        val isStaleVolume = latestImaging != null &&
            kotlin.math.abs(ChronoUnit.DAYS.between(latestImaging.examDate, latestExam.collectionDate)) > MAX_VOLUME_AGE_DAYS
        val psadFlags = buildSet {
            if (isStaleVolume) add("STALE_VOLUME_WARNING")
            if (latestImaging?.modality == ImagingModality.ABDOMINAL_US) add("LOW_PRECISION_VOLUME_MODALITY")
            if (latestImaging?.modality == ImagingModality.TRUS) add("TRUS_LOWER_PRECISION_THAN_MRI")
            if (activeFiveAri != null) add("FIVE_ARI_SUPPRESSION_CAVEAT")
        }
        val psadResult = ClinicalMath.calculatePsad(
            psaTotalNgMl = latestExam.psaTotalNgMl,
            volumeCcExact = imagingVolumeExact,
            extraFlags = psadFlags,
        )

        val fiveAriNadirResult = if (activeFiveAri != null && activeFiveAri.isStabilized) {
            ClinicalMath.evaluateFiveAriNadir(normalizedExams, activeFiveAri.startDate)
        } else {
            ClinicalMath.FiveAriNadirResult(
                nadirMetric = CalculatedMetric(MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                nadirDate = null,
                deltaFromNadirMetric = CalculatedMetric(MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                isConfirmedRiseAboveNadir = false,
                stableExamCount = 0,
            )
        }

        val calculatedIndicators = CalculatedIndicators(
            deltaPsaAbs = deltaResult.deltaAbs,
            deltaPsaPct = deltaResult.deltaPct,
            deltaDays = deltaResult.deltaDays,
            freeToTotalRatioPct = freeRatioMetric,
            psav = psavResult.metric,
            psavMeasurementCount = psavResult.measurementCount,
            psavSpanDays = psavResult.spanDays,
            psad = psadResult.metric,
            psadVolumeCcExact = psadResult.volumeCcExact,
            psadVolumeCcDisplay = psadResult.volumeCcDisplay,
            psadVolumeModality = latestImaging?.modality,
            isStaleVolume = isStaleVolume,
            fiveAriNadir = fiveAriNadirResult.nadirMetric,
            fiveAriNadirDate = fiveAriNadirResult.nadirDate,
            deltaFromNadir = fiveAriNadirResult.deltaFromNadirMetric,
            isConfirmedRiseAboveNadir = fiveAriNadirResult.isConfirmedRiseAboveNadir,
        )

        // =========================================================================
        // ESTÁGIO 5 — Avaliação de Regras Versionadas por Diretriz (Camadas 3 e 4)
        // =========================================================================
        val interpretations = mutableListOf<ClinicalFinding>()
        val followUps = mutableListOf<ClinicalFinding>()
        val divergences = mutableListOf<GuidelineDivergenceNote>()
        val missingNotices = mutableListOf<MissingDataNotice>()
        val triggeredRules = mutableSetOf<String>()
        var findingCounter = 0

        fun nextIdx(): Int = ++findingCounter

        // Pré-cálculo de metadados faltantes para inclusão no ExplainabilityRecord
        val missingFields = computeMissingFields(
            profile = profile,
            latestExam = latestExam,
            activeFiveAri = activeFiveAri,
            imagingVolumeExact = imagingVolumeExact,
            labChanged = labChange != null,
        )
        val missingFieldNames = missingFields.map { it.name }

        // --- Grupo PRE (Camadas 3 e 4) ---
        // RULE-PRE-001: Interferência pré-analítica
        if (latestExam.isConfoundedPreAnalytical) {
            val waitWindow = if (latestExam.interferences.any { it.isMajorClinicalOrTrauma }) {
                "4_TO_6_WEEKS"
            } else {
                "48_HOURS"
            }
            triggeredRules.add("RULE-PRE-001")
            val params = mapOf(
                "flags" to latestExam.interferences.joinToString(",") { it.name },
                "recommendedWaitWindow" to waitWindow,
                "marker" to "CONFOUNDED_PREANALYTICAL",
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-PRE-001",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${latestExam.examId}", "interferences:${params["flags"]}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-PRE-001",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED,
                ),
            )
        }

        // RULE-PRE-002 / RULE-PRE-003 / RULE-PRE-003B: 5-ARIs (ZERO multiplicação cega ×2)
        if (activeFiveAri != null) {
            if (!activeFiveAri.isStabilized) {
                triggeredRules.add("RULE-PRE-002")
                val params = mapOf(
                    "drugName" to (activeFiveAri.dosage?.name ?: activeFiveAri.medicationType.name),
                    "durationDays" to (activeFiveAri.durationDays?.toString() ?: "UNKNOWN"),
                    "allowBlind2xMultiplication" to "false",
                )
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-PRE-002",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.ATTENTION,
                        messageKey = RuleMessageKey.PRE_FIVE_ARI_STABILIZING,
                        messageParams = params,
                        analyzedDataRefs = listOf("medication:${activeFiveAri.medicationType.name}", "exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_STABILIZING,
                    ),
                )
                followUps.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-PRE-002",
                        layer = FindingLayer.FOLLOW_UP,
                        severity = FindingSeverity.INFO,
                        messageKey = RuleMessageKey.PRE_FIVE_ARI_STABILIZING,
                        messageParams = params,
                        analyzedDataRefs = listOf("medication:${activeFiveAri.medicationType.name}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_STABILIZING,
                    ),
                )
            } else {
                triggeredRules.add("RULE-PRE-003")
                val nadirParams = buildMap {
                    put("drugName", activeFiveAri.dosage?.name ?: activeFiveAri.medicationType.name)
                    put("observedPsa", latestExam.psaTotalDisplayNgMl.toPlainString())
                    put("nadirValue", fiveAriNadirResult.nadirMetric.displayValue?.toPlainString() ?: "UNKNOWN")
                    put("nadirDate", fiveAriNadirResult.nadirDate?.toString() ?: "UNKNOWN")
                    put("expectedMeanSuppressionPct", "50")
                    put("showBlind2xAsOfficial", "false")
                }
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-PRE-003",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.INFO,
                        messageKey = RuleMessageKey.PRE_FIVE_ARI_NADIR_MONITORING,
                        messageParams = nadirParams,
                        analyzedDataRefs = listOf("medication:${activeFiveAri.medicationType.name}", "exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_NADIR_MONITORING,
                    ),
                )
                if (fiveAriNadirResult.isConfirmedRiseAboveNadir) {
                    triggeredRules.add("RULE-PRE-003B")
                    val riseParams = mapOf(
                        "nadirValue" to (fiveAriNadirResult.nadirMetric.displayValue?.toPlainString() ?: ""),
                        "currentPsa" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                        "deltaFromNadir" to (fiveAriNadirResult.deltaFromNadirMetric.displayValue?.toPlainString() ?: ""),
                    )
                    interpretations.add(
                        buildFinding(
                            index = nextIdx(),
                            ruleId = "RULE-PRE-003B",
                            layer = FindingLayer.INTERPRETATION,
                            severity = FindingSeverity.PRIORITY_EVALUATION,
                            messageKey = RuleMessageKey.PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR,
                            messageParams = riseParams,
                            analyzedDataRefs = listOf("medication:${activeFiveAri.medicationType.name}", "exam:${latestExam.examId}"),
                            spec = spec,
                            interferenceFactors = activeInterferenceLabels,
                            missingData = missingFieldNames,
                            followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR,
                        ),
                    )
                    followUps.add(
                        buildFinding(
                            index = nextIdx(),
                            ruleId = "RULE-PRE-003B",
                            layer = FindingLayer.FOLLOW_UP,
                            severity = FindingSeverity.PRIORITY_EVALUATION,
                            messageKey = RuleMessageKey.PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR,
                            messageParams = riseParams,
                            analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                            spec = spec,
                            interferenceFactors = activeInterferenceLabels,
                            missingData = missingFieldNames,
                            followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR,
                        ),
                    )
                } else if (fiveAriNadirResult.isIsolatedRiseAboveNadir) {
                    // D6: Primeira elevação isolada acima do nadir sob 5-ARI — orientação informativa própria
                    val isolatedParams = mapOf(
                        "nadirValue" to (fiveAriNadirResult.nadirMetric.displayValue?.toPlainString() ?: ""),
                        "currentPsa" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                        "deltaFromNadir" to (fiveAriNadirResult.deltaFromNadirMetric.displayValue?.toPlainString() ?: ""),
                        "isConfirmedRise" to "false",
                    )
                    interpretations.add(
                        buildFinding(
                            index = nextIdx(),
                            ruleId = "RULE-PRE-003",
                            layer = FindingLayer.INTERPRETATION,
                            severity = FindingSeverity.ATTENTION,
                            messageKey = RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR,
                            messageParams = isolatedParams,
                            analyzedDataRefs = listOf("medication:${activeFiveAri.medicationType.name}", "exam:${latestExam.examId}"),
                            spec = spec,
                            interferenceFactors = activeInterferenceLabels,
                            missingData = missingFieldNames,
                            followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR,
                        ),
                    )
                    followUps.add(
                        buildFinding(
                            index = nextIdx(),
                            ruleId = "RULE-PRE-003",
                            layer = FindingLayer.FOLLOW_UP,
                            severity = FindingSeverity.ATTENTION,
                            messageKey = RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR,
                            messageParams = isolatedParams,
                            analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                            spec = spec,
                            interferenceFactors = activeInterferenceLabels,
                            missingData = missingFieldNames,
                            followUpGuidanceKey = RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR,
                        ),
                    )
                }
            }
        }

        // RULE-PRE-004: Quebra de comparabilidade laboratorial / calibração
        if (labChange != null && previousExam != null) {
            triggeredRules.add("RULE-PRE-004")
            val params = mapOf(
                "changeType" to labChange.name,
                "previousLab" to (previousExam.laboratoryId ?: "UNKNOWN"),
                "currentLab" to (latestExam.laboratoryId ?: "UNKNOWN"),
                "previousCalibration" to previousExam.calibrationStandard.name,
                "currentCalibration" to latestExam.calibrationStandard.name,
                "expectedBiasRangePct" to "15-25",
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-PRE-004",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.PRE_LAB_OR_ASSAY_CHANGED,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${previousExam.examId}", "exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )
        }

        // --- 1. Grupo RISK (RULE-RISK-001 a 003) ---
        if (profile.hasHighRiskAncestryOrFamily) {
            triggeredRules.add("RULE-RISK-001")
            val factors = buildList {
                if (profile.isBlackOrAfricanAncestry == true) add("BLACK_OR_AFRICAN_ANCESTRY")
                if (profile.hasFamilyHistoryProstateCancer == true) add("FAMILY_HISTORY_PROSTATE_CANCER")
            }
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-RISK-001",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.RISK_HIGH_RISK_ANCESTRY_OR_FAMILY,
                    messageParams = mapOf(
                        "factors" to factors.joinToString(","),
                        "startAge" to spec.highRiskStartAge.toString(),
                        "guidelineProfile" to spec.profile.name,
                    ),
                    analyzedDataRefs = listOf("patientProfile.riskFactors"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    guidelineDivergenceSummaryKey = RuleMessageKey.ABS_GUIDELINE_DIVERGENCE_POLICY,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )
        }

        if (profile.hasVeryHighGeneticRisk) {
            triggeredRules.add("RULE-RISK-002")
            val mutations = buildList {
                profile.germlineMutations.forEach { add(it.name) }
                if (profile.hasBrcaOrHereditaryMutation && profile.germlineMutations.isEmpty()) add("HEREDITARY_MUTATION")
                if (profile.hasHighPolygenicRiskScore) add("HIGH_PRS")
            }
            val params = mapOf(
                "mutations" to mutations.joinToString(","),
                "startAge" to spec.veryHighGeneticStartAge.toString(),
                "guidelineProfile" to spec.profile.name,
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-RISK-002",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.RISK_VERY_HIGH_GENETIC_RISK,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.germlineMutations"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.RISK_VERY_HIGH_GENETIC_RISK,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-RISK-002",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.RISK_VERY_HIGH_GENETIC_RISK,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.germlineMutations"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.RISK_VERY_HIGH_GENETIC_RISK,
                ),
            )
        }

        val isSymptomaticOrSuspiciousDre = profile.hasAnyClinicalSymptomOrSuspiciousDre
        if (isSymptomaticOrSuspiciousDre) {
            triggeredRules.add("RULE-RISK-003")
            val symptoms = buildList {
                if (profile.hasLuts) add("LUTS")
                if (profile.hasVisibleHematuria) add("VISIBLE_HEMATURIA")
                if (profile.hasSuspiciousDre) add("SUSPICIOUS_DRE")
            }
            val params = mapOf(
                "symptoms" to symptoms.joinToString(","),
                "overrideAsymptomaticInterval" to "true",
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-RISK-003",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.PRIORITY_EVALUATION,
                    messageKey = RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.symptoms", "exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-RISK-003",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.PRIORITY_EVALUATION,
                    messageKey = RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.symptoms"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL,
                ),
            )
        }

        // --- 2. Grupo ABS (RULE-ABS-001 a 005) ---
        val threshold = spec.thresholdFor(patientAge, isSymptomaticOrSuspiciousDre)
        val isLatestAboveThreshold = spec.isAboveElevationThreshold(
            psaTotalNgMl = latestExam.psaTotalNgMl,
            patientAgeYears = patientAge,
            isSymptomatic = isSymptomaticOrSuspiciousDre,
        )

        val unconfoundedExams = normalizedExams.filter { !it.isConfoundedPreAnalytical }
        val prevUnconfoundedExam = if (!latestExam.isConfoundedPreAnalytical && unconfoundedExams.size >= 2) {
            unconfoundedExams[unconfoundedExams.size - 2]
        } else {
            null
        }

        if (latestExam.psaTotalNgMl > TEN_NG_ML) {
            // RULE-ABS-003: Elevação expressiva (> 10,0 ng/mL)
            triggeredRules.add("RULE-ABS-003")
            val params = mapOf(
                "psaValue" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                "hasAcuteConfounder" to latestExam.isConfoundedPreAnalytical.toString(),
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-ABS-003",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.PRIORITY_EVALUATION,
                    messageKey = RuleMessageKey.ABS_MARKED_ELEVATION_PRIORITY_EVAL,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.ABS_MARKED_ELEVATION_PRIORITY_EVAL,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-ABS-003",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.PRIORITY_EVALUATION,
                    messageKey = RuleMessageKey.ABS_MARKED_ELEVATION_PRIORITY_EVAL,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.ABS_MARKED_ELEVATION_PRIORITY_EVAL,
                ),
            )
        } else if (isLatestAboveThreshold) {
            val isConfirmedPersistent = !latestExam.isConfoundedPreAnalytical &&
                prevUnconfoundedExam != null &&
                spec.isAboveElevationThreshold(
                    psaTotalNgMl = prevUnconfoundedExam.psaTotalNgMl,
                    patientAgeYears = patientAge,
                    isSymptomatic = isSymptomaticOrSuspiciousDre,
                ) &&
                ChronoUnit.DAYS.between(prevUnconfoundedExam.collectionDate, latestExam.collectionDate) >= MIN_CONFIRMATION_INTERVAL_DAYS

            if (isConfirmedPersistent && prevUnconfoundedExam != null) {
                // RULE-ABS-002: Elevação persistente confirmada
                triggeredRules.add("RULE-ABS-002")
                val params = mapOf(
                    "currentPsa" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                    "previousPsa" to prevUnconfoundedExam.psaTotalDisplayNgMl.toPlainString(),
                    "threshold" to threshold.toPlainString(),
                    "guidelineProfile" to spec.profile.name,
                )
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-ABS-002",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.PRIORITY_EVALUATION,
                        messageKey = RuleMessageKey.ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL,
                        messageParams = params,
                        analyzedDataRefs = listOf("exam:${prevUnconfoundedExam.examId}", "exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL,
                    ),
                )
                followUps.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-ABS-002",
                        layer = FindingLayer.FOLLOW_UP,
                        severity = FindingSeverity.PRIORITY_EVALUATION,
                        messageKey = RuleMessageKey.ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL,
                        messageParams = params,
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL,
                    ),
                )
            } else {
                // RULE-ABS-001: Primeira elevação isolada -> confirmação (jamais indicar biópsia)
                triggeredRules.add("RULE-ABS-001")
                val params = buildMap {
                    put("psaValue", latestExam.psaTotalDisplayNgMl.toPlainString())
                    put("threshold", threshold.toPlainString())
                    put("guidelineProfile", spec.profile.name)
                    put("repeatWindow", spec.confirmRepeatWindowCode)
                    if (latestExam.isConfoundedPreAnalytical) {
                        put("confounderMarker", "CONFOUNDED_PREANALYTICAL")
                        put("suppressedByPreAnalytical", "true")
                    }
                }
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-ABS-001",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.ATTENTION,
                        messageKey = RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT,
                        messageParams = params,
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT,
                    ),
                )
                followUps.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-ABS-001",
                        layer = FindingLayer.FOLLOW_UP,
                        severity = FindingSeverity.ATTENTION,
                        messageKey = RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT,
                        messageParams = params,
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT,
                    ),
                )
            }
        } else {
            // RULE-ABS-004: Abaixo do limiar (suprimida se RULE-PRE-003B ou RULE-RISK-003)
            if (!triggeredRules.contains("RULE-PRE-003B") && !triggeredRules.contains("RULE-RISK-003")) {
                triggeredRules.add("RULE-ABS-004")
                val params = mapOf(
                    "psaValue" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                    "threshold" to threshold.toPlainString(),
                    "guidelineProfile" to spec.profile.name,
                    "doesNotExcludeCancerDisclaimer" to "true",
                )
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-ABS-004",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.INFO,
                        messageKey = RuleMessageKey.ABS_BELOW_THRESHOLD_CONTEXTUAL,
                        messageParams = params,
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                    ),
                )
            }
        }

        // RULE-ABS-005: Divergência de política/limiares entre diretrizes
        if (!isSymptomaticOrSuspiciousDre || spec.profile == GuidelineProfile.UK_NSC_NICE_2026) {
            triggeredRules.add("RULE-ABS-005")
            val divergenceNote = GuidelineDivergenceNote(
                ruleId = "RULE-ABS-005",
                topic = "SCREENING_POLICY_AND_THRESHOLDS",
                selectedProfile = spec.profile,
                contrastingProfiles = spec.contrastingProfiles,
                messageKey = RuleMessageKey.ABS_GUIDELINE_DIVERGENCE_POLICY,
                messageParams = mapOf(
                    "selectedProfile" to spec.profile.name,
                    "contrastingProfiles" to spec.contrastingProfiles.joinToString(",") { it.name },
                ),
                referenceIds = catalogProvider.getRule("RULE-ABS-005").referenceIds,
            )
            divergences.add(divergenceNote)
        }

        // --- 3. Grupo EVO (RULE-EVO-001 a 004) ---
        // RULE-EVO-001: Elevação abrupta acima do RCV (>= +50% e >= +0,5 ng/mL, sem troca de lab)
        val deltaPctVal = deltaResult.deltaPct.value
        val deltaAbsVal = deltaResult.deltaAbs.value
        if (deltaPctVal != null && deltaAbsVal != null &&
            deltaPctVal >= FIFTY_PERCENT &&
            deltaAbsVal >= ZERO_POINT_FIVE &&
            !triggeredRules.contains("RULE-PRE-004")
        ) {
            triggeredRules.add("RULE-EVO-001")
            val params = mapOf(
                "deltaAbs" to (deltaResult.deltaAbs.displayValue?.toPlainString() ?: ""),
                "deltaPct" to deltaPctVal.toPlainString(),
                "intervalDays" to (deltaResult.deltaDays?.toString() ?: ""),
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-EVO-001",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.EVO_ABRUPT_RISE_CHECK_CONFOUNDERS,
                    messageParams = params,
                    analyzedDataRefs = listOfNotNull(previousExam?.let { "exam:${it.examId}" }, "exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.EVO_ABRUPT_RISE_CHECK_CONFOUNDERS,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-EVO-001",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.EVO_ABRUPT_RISE_CHECK_CONFOUNDERS,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.EVO_ABRUPT_RISE_CHECK_CONFOUNDERS,
                ),
            )
        }

        // RULE-EVO-002 & RULE-EVO-003: PSAV contextual e veto de biópsia por PSAV isolada
        val psavVal = psavResult.metric.value
        if (psavResult.metric.status == MetricStatus.APPLICABLE && psavVal != null) {
            triggeredRules.add("RULE-EVO-002")
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-EVO-002",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.EVO_PSAV_CONTEXTUAL_TREND,
                    messageParams = mapOf(
                        "psavValue" to psavVal.toPlainString(),
                        "measurementCount" to psavResult.measurementCount.toString(),
                        "spanDays" to (psavResult.spanDays?.toString() ?: ""),
                        "labConsistency" to if (hasLabChangeInSeries) "LAB_CHANGED" else "CONSISTENT",
                    ),
                    analyzedDataRefs = normalizedExams.map { "exam:${it.examId}" },
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )

            if (psavVal > ZERO_POINT_SEVEN_FIVE && !isLatestAboveThreshold) {
                triggeredRules.add("RULE-EVO-003")
                val vetoParams = mapOf(
                    "psavValue" to psavVal.toPlainString(),
                    "currentPsa" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                    "allowBiopsyRecommendationFromPsavAlone" to "false",
                )
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-EVO-003",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.INFO,
                        messageKey = RuleMessageKey.EVO_PSAV_ALONE_NOT_BIOPSY_TRIGGER,
                        messageParams = vetoParams,
                        analyzedDataRefs = normalizedExams.map { "exam:${it.examId}" },
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.EVO_PSAV_ALONE_NOT_BIOPSY_TRIGGER,
                    ),
                )
                followUps.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-EVO-003",
                        layer = FindingLayer.FOLLOW_UP,
                        severity = FindingSeverity.INFO,
                        messageKey = RuleMessageKey.EVO_PSAV_ALONE_NOT_BIOPSY_TRIGGER,
                        messageParams = vetoParams,
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.EVO_PSAV_ALONE_NOT_BIOPSY_TRIGGER,
                    ),
                )
            }
        }

        // RULE-EVO-004: Redução do PSA não exclui câncer (após exame anterior >= limiar)
        if (deltaAbsVal != null &&
            deltaAbsVal < BigDecimal.ZERO &&
            previousExam != null &&
            spec.isAboveElevationThreshold(previousExam.psaTotalNgMl, patientAge, isSymptomaticOrSuspiciousDre)
        ) {
            triggeredRules.add("RULE-EVO-004")
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-EVO-004",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.ATTENTION,
                    messageKey = RuleMessageKey.EVO_PSA_DROP_DOES_NOT_EXCLUDE_CANCER,
                    messageParams = mapOf(
                        "previousPsa" to previousExam.psaTotalDisplayNgMl.toPlainString(),
                        "currentPsa" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                        "deltaPct" to (deltaResult.deltaPct.displayValue?.toPlainString() ?: ""),
                    ),
                    analyzedDataRefs = listOf("exam:${previousExam.examId}", "exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )
        }

        // --- 4. Grupo FREE (RULE-FREE-001 e 002) ---
        val freeRatioVal = freeRatioMetric.value
        if (freeRatioMetric.status == MetricStatus.APPLICABLE && freeRatioVal != null) {
            if (latestExam.psaTotalNgMl >= TWO_POINT_FIVE_NG_ML && latestExam.psaTotalNgMl <= TEN_NG_ML) {
                triggeredRules.add("RULE-FREE-001")
                val band = when {
                    freeRatioVal < FIFTEEN_PERCENT -> FreeToTotalBand.LOW_LT_15
                    freeRatioVal <= TWENTY_FIVE_PERCENT -> FreeToTotalBand.INTERMEDIATE_15_25
                    else -> FreeToTotalBand.HIGH_GT_25
                }
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-FREE-001",
                        layer = FindingLayer.INTERPRETATION,
                        severity = if (band == FreeToTotalBand.LOW_LT_15) FindingSeverity.ATTENTION else FindingSeverity.INFO,
                        messageKey = RuleMessageKey.FREE_RATIO_IN_GREY_ZONE,
                        messageParams = mapOf(
                            "ratioPct" to freeRatioVal.toPlainString(),
                            "band" to band.name,
                            "psaTotal" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                            "inVitroInstabilityWarning" to "true",
                        ),
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                    ),
                )
            } else {
                triggeredRules.add("RULE-FREE-002")
                interpretations.add(
                    buildFinding(
                        index = nextIdx(),
                        ruleId = "RULE-FREE-002",
                        layer = FindingLayer.INTERPRETATION,
                        severity = FindingSeverity.INFO,
                        messageKey = RuleMessageKey.FREE_RATIO_OUTSIDE_GREY_ZONE,
                        messageParams = mapOf(
                            "ratioPct" to freeRatioVal.toPlainString(),
                            "psaTotal" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                            "zoneFlag" to "OUTSIDE_CLINICAL_UTILITY_ZONE",
                        ),
                        analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                        spec = spec,
                        interferenceFactors = activeInterferenceLabels,
                        missingData = missingFieldNames,
                        followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                    ),
                )
            }
        }

        // --- 5. Grupo DENS (RULE-DENS-001 a 003) ---
        val psadVal = psadResult.metric.value
        if (psadResult.metric.status == MetricStatus.APPLICABLE && psadVal != null && latestImaging != null) {
            triggeredRules.add("RULE-DENS-001")
            val band = when {
                psadVal < PSAD_VERY_LOW_CUTOFF -> PsadBand.VERY_LOW
                psadVal < PSAD_LOW_INT_CUTOFF -> PsadBand.LOW_INT
                psadVal <= PSAD_HIGH_INT_CUTOFF -> PsadBand.HIGH_INT
                else -> PsadBand.HIGH
            }
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-DENS-001",
                    layer = FindingLayer.INTERPRETATION,
                    severity = if (band == PsadBand.HIGH || band == PsadBand.HIGH_INT) FindingSeverity.ATTENTION else FindingSeverity.INFO,
                    messageKey = RuleMessageKey.DENS_PSAD_STRATIFICATION,
                    messageParams = mapOf(
                        "psadValue" to psadVal.toPlainString(),
                        "psadDisplay" to (psadResult.metric.displayValue?.toPlainString() ?: ""),
                        "band" to band.name,
                        "volumeModality" to latestImaging.modality.name,
                        "isStaleVolume" to isStaleVolume.toString(),
                        "uses5ARI" to (activeFiveAri != null).toString(),
                    ),
                    analyzedDataRefs = listOf("exam:${latestExam.examId}", "imaging:${latestImaging.id}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )
        }

        // RULE-DENS-002: Matriz PI-RADS v2.1 × PSAD
        val latestPirads = latestImaging?.piradsScore
        if (latestImaging != null &&
            latestImaging.modality == ImagingModality.MRI &&
            latestPirads != null &&
            latestPirads in 1..5 &&
            !isStaleVolume
        ) {
            triggeredRules.add("RULE-DENS-002")
            val pirads = latestPirads
            val matrixCell = resolvePiradsPsadCell(pirads, psadVal)
            val params = mapOf(
                "piradsScore" to pirads.toString(),
                "psadValue" to (psadVal?.toPlainString() ?: "UNKNOWN"),
                "matrixCell" to matrixCell,
            )
            val severity = if (pirads >= 4 || (pirads == 3 && psadVal != null && psadVal >= PSAD_LOW_INT_CUTOFF)) {
                FindingSeverity.PRIORITY_EVALUATION
            } else {
                FindingSeverity.ATTENTION
            }
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-DENS-002",
                    layer = FindingLayer.INTERPRETATION,
                    severity = severity,
                    messageKey = RuleMessageKey.DENS_PIRADS_PSAD_MATRIX_CONTEXT,
                    messageParams = params,
                    analyzedDataRefs = listOf("exam:${latestExam.examId}", "imaging:${latestImaging.id}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.DENS_PIRADS_PSAD_MATRIX_CONTEXT,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-DENS-002",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = severity,
                    messageKey = RuleMessageKey.DENS_PIRADS_PSAD_MATRIX_CONTEXT,
                    messageParams = params,
                    analyzedDataRefs = listOf("imaging:${latestImaging.id}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.DENS_PIRADS_PSAD_MATRIX_CONTEXT,
                ),
            )
        }

        // RULE-DENS-003: Divergência sobre força da recomendação de RMmp pré-biópsia
        if (triggeredRules.contains("RULE-ABS-002") && latestImaging?.modality != ImagingModality.MRI) {
            triggeredRules.add("RULE-DENS-003")
            divergences.add(
                GuidelineDivergenceNote(
                    ruleId = "RULE-DENS-003",
                    topic = "PRE_BIOPSY_MPMRI_STRENGTH",
                    selectedProfile = spec.profile,
                    contrastingProfiles = listOf(GuidelineProfile.AUA_SUO_2026, GuidelineProfile.EAU_2026, GuidelineProfile.BR_CONJUNTAS_2026),
                    messageKey = RuleMessageKey.DENS_MPMRI_GUIDELINE_DIVERGENCE,
                    messageParams = mapOf(
                        "selectedProfile" to spec.profile.name,
                        "selectedStrength" to spec.mpMriRecommendationStrength.name,
                    ),
                    referenceIds = catalogProvider.getRule("RULE-DENS-003").referenceIds,
                ),
            )
        }

        // --- 6. Grupo FREQ (RULE-FREQ-001 a 004) ---
        val startAge = spec.startAgeFor(profile.riskTier)

        // RULE-FREQ-002: Abaixo da idade de início
        if (patientAge < startAge && !triggeredRules.contains("RULE-RISK-003")) {
            triggeredRules.add("RULE-FREQ-002")
            val params = mapOf(
                "patientAge" to patientAge.toString(),
                "recommendedStartAge" to startAge.toString(),
                "guidelineProfile" to spec.profile.name,
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-FREQ-002",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.FREQ_BELOW_SCREENING_START_AGE,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.birthDate"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FREQ_BELOW_SCREENING_START_AGE,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-FREQ-002",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.FREQ_BELOW_SCREENING_START_AGE,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.birthDate"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FREQ_BELOW_SCREENING_START_AGE,
                ),
            )
        }

        // RULE-FREQ-003: Idade avançada (>= 70a ou > 60a com PSA < 1,0) + caveat de expectativa de vida
        if ((patientAge >= spec.individualizeAge || (patientAge > 60 && latestExam.psaTotalNgMl < ONE_NG_ML)) &&
            !triggeredRules.contains("RULE-RISK-003")
        ) {
            triggeredRules.add("RULE-FREQ-003")
            val params = mapOf(
                "patientAge" to patientAge.toString(),
                "psaValue" to latestExam.psaTotalDisplayNgMl.toPlainString(),
                "guidelineProfile" to spec.profile.name,
                "lifeExpectancyThresholdYears" to spec.lifeExpectancyThresholdYears.toString(),
                "appCannotEstimateLifeExpectancy" to "true",
            )
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-FREQ-003",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.birthDate", "exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT,
                ),
            )
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-FREQ-003",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT,
                    messageParams = params,
                    analyzedDataRefs = listOf("patientProfile.birthDate"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT,
                ),
            )
        }

        // RULE-FREQ-001: Periodicidade configurável por diretriz e PSA basal (sem anualidade universal)
        // MT-01: suprimida também quando RULE-PRE-001, RULE-PRE-002 ou 1ª alta isolada pós-nadir estiverem ativas.
        if (!triggeredRules.contains("RULE-ABS-001") &&
            !triggeredRules.contains("RULE-ABS-002") &&
            !triggeredRules.contains("RULE-ABS-003") &&
            !triggeredRules.contains("RULE-RISK-003") &&
            !triggeredRules.contains("RULE-PRE-001") &&
            !triggeredRules.contains("RULE-PRE-002") &&
            !triggeredRules.contains("RULE-PRE-003B") &&
            !fiveAriNadirResult.isIsolatedRiseAboveNadir &&
            patientAge in startAge..spec.typicalStopAge
        ) {
            val interval = computeGuidelineInterval(spec, profile, patientAge, latestExam.psaTotalNgMl)
            triggeredRules.add("RULE-FREQ-001")
            followUps.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-FREQ-001",
                    layer = FindingLayer.FOLLOW_UP,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                    messageParams = interval,
                    analyzedDataRefs = listOf("patientProfile.birthDate", "exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                ),
            )
        }

        // RULE-FREQ-004: Divergência sobre Toque Retal (DRE)
        if (!triggeredRules.contains("RULE-RISK-003") &&
            spec.profile in setOf(
                GuidelineProfile.BR_CONJUNTAS_2026,
                GuidelineProfile.AUA_SUO_2026,
                GuidelineProfile.NCCN_2026,
                GuidelineProfile.EAU_2026,
                GuidelineProfile.ACS_2026,
            )
        ) {
            triggeredRules.add("RULE-FREQ-004")
            divergences.add(
                GuidelineDivergenceNote(
                    ruleId = "RULE-FREQ-004",
                    topic = "DRE_ROLE_IN_ASYMPTOMATIC_SCREENING",
                    selectedProfile = spec.profile,
                    contrastingProfiles = listOf(GuidelineProfile.BR_CONJUNTAS_2026, GuidelineProfile.AUA_SUO_2026),
                    messageKey = RuleMessageKey.FREQ_DRE_GUIDELINE_DIVERGENCE,
                    messageParams = mapOf(
                        "selectedProfile" to spec.profile.name,
                        "drePosition" to spec.drePosition.name,
                    ),
                    referenceIds = catalogProvider.getRule("RULE-FREQ-004").referenceIds,
                ),
            )
        }

        // --- 7. Grupo DATA (RULE-DATA-001 e 002) ---
        if (normalizedExams.size < 2 || psavResult.metric.status == MetricStatus.INSUFFICIENT_DATA) {
            triggeredRules.add("RULE-DATA-001")
            val missingFor = buildList {
                if (normalizedExams.size < 2) add("DELTA_PSA")
                if (psavResult.metric.status == MetricStatus.INSUFFICIENT_DATA) add("PSAV")
            }
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-DATA-001",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.INSUFFICIENT_DATA,
                    messageKey = RuleMessageKey.DATA_INSUFFICIENT_LONGITUDINAL_SERIES,
                    messageParams = mapOf(
                        "examCount" to normalizedExams.size.toString(),
                        "spanDays" to (psavResult.spanDays?.toString() ?: "0"),
                        "missingFor" to missingFor.joinToString(","),
                    ),
                    analyzedDataRefs = normalizedExams.map { "exam:${it.examId}" },
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )
        }

        if (missingFields.isNotEmpty()) {
            triggeredRules.add("RULE-DATA-002")
            missingFields.forEach { field ->
                missingNotices.add(
                    MissingDataNotice(
                        field = field,
                        messageKey = RuleMessageKey.DATA_MISSING_CONTEXTUAL_FIELDS,
                        affectedAnalyses = affectedAnalysesFor(field),
                    ),
                )
            }
            interpretations.add(
                buildFinding(
                    index = nextIdx(),
                    ruleId = "RULE-DATA-002",
                    layer = FindingLayer.INTERPRETATION,
                    severity = FindingSeverity.INFO,
                    messageKey = RuleMessageKey.DATA_MISSING_CONTEXTUAL_FIELDS,
                    messageParams = mapOf(
                        "missingFields" to missingFieldNames.joinToString(","),
                    ),
                    analyzedDataRefs = listOf("exam:${latestExam.examId}"),
                    spec = spec,
                    interferenceFactors = activeInterferenceLabels,
                    missingData = missingFieldNames,
                    followUpGuidanceKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                ),
            )
        }

        // =========================================================================
        // ESTÁGIO 6 — Montagem do ClinicalInterpretationSnapshot + Hash SHA-256
        // =========================================================================
        return assembleSnapshot(
            input = input,
            status = EngineStatus.EVALUATED,
            observedLayer = observedLayer,
            calculatedIndicators = calculatedIndicators,
            interpretations = interpretations,
            followUps = followUps,
            divergences = divergences,
            missingDataNotices = missingNotices,
        )
    }

    // -------------------------------------------------------------------------
    // Helpers de Estágio 1 (Validação Física e Normalização)
    // -------------------------------------------------------------------------

    private data class Stage1Result(
        val normalizedExams: List<NormalizedPsaExam> = emptyList(),
        val sortedImaging: List<ComplementaryExam> = emptyList(),
        val invalidSnapshot: ClinicalInterpretationSnapshot? = null,
    )

    private fun validateAndNormalizeStage1(
        input: ClinicalEngineInput,
        spec: GuidelineProfileSpec,
        patientAge: Int,
    ): Stage1Result {
        // A-03: Validação física de datas em eventos de interferência pré-analítica (D7)
        for (ev in input.interferenceEvents) {
            if (ev.eventDate != null && ev.eventDate!!.isAfter(input.referenceDate)) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "interferenceEvent.eventDate",
                        reason = InputErrorReason.FUTURE_EXAM_DATE,
                        ref = "interference:${ev.id}",
                    ),
                )
            }
            val resValidation = com.prostatetracker.core.model.validation.DomainInputValidator
                .validateInterferenceResolutionDate(
                    eventDate = ev.eventDate,
                    resolvedDate = ev.resolvedDate,
                    today = input.referenceDate,
                )
            if (resValidation is com.prostatetracker.core.model.validation.ValidationResult.Invalid) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "interferenceEvent.resolvedDate",
                        reason = InputErrorReason.FUTURE_EXAM_DATE,
                        ref = "interference:${ev.id}",
                    ),
                )
            }
        }

        val sortedExams = input.psaExams.sortedWith(compareBy<PsaExam> { it.collectionDate }.thenBy { it.id })
        val sortedImaging = input.complementaryExams.sortedWith(compareBy<ComplementaryExam> { it.examDate }.thenBy { it.id })
        val eventsByExamId = input.interferenceEvents.filter { it.examId != null }.groupBy { it.examId!! }

        val normalizedList = mutableListOf<NormalizedPsaExam>()
        for (exam in sortedExams) {
            if (exam.collectionDate.isAfter(input.referenceDate)) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "psaExam.collectionDate",
                        reason = InputErrorReason.FUTURE_EXAM_DATE,
                        ref = "exam:${exam.id}",
                    ),
                )
            }

            // MT-03: Quando isUndetectable = true e psaTotalOriginal == null, `detectionLimitNgMl`
            // já está expresso em ng/mL e NÃO deve sofrer conversão adicional de unidade.
            val totalNgMl = if (exam.psaTotalOriginal != null) {
                ClinicalMath.normalizeToNgMl(exam.psaTotalOriginal!!, exam.originalUnit)
            } else if (exam.isUndetectable) {
                exam.detectionLimitNgMl ?: BigDecimal.ZERO
            } else {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "psaExam.psaTotalOriginal",
                        reason = InputErrorReason.MISSING_PSA_TOTAL,
                        ref = "exam:${exam.id}",
                    ),
                )
            }
            if (totalNgMl < BigDecimal.ZERO) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "psaExam.psaTotalOriginal",
                        reason = InputErrorReason.NEGATIVE_PSA_TOTAL,
                        ref = "exam:${exam.id}",
                    ),
                )
            }

            val freeNgMl = exam.psaFreeOriginal?.let { freeRaw ->
                val freeUnit = exam.psaFreeUnit ?: exam.originalUnit
                ClinicalMath.normalizeToNgMl(freeRaw, freeUnit)
            }
            if (freeNgMl != null) {
                if (freeNgMl < BigDecimal.ZERO) {
                    return Stage1Result(
                        invalidSnapshot = buildInvalidInputSnapshot(
                            input = input,
                            spec = spec,
                            patientAge = patientAge,
                            field = "psaExam.psaFreeOriginal",
                            reason = InputErrorReason.NEGATIVE_PSA_FREE,
                            ref = "exam:${exam.id}",
                        ),
                    )
                }
                if (freeNgMl > totalNgMl) {
                    return Stage1Result(
                        invalidSnapshot = buildInvalidInputSnapshot(
                            input = input,
                            spec = spec,
                            patientAge = patientAge,
                            field = "psaExam.psaFreeOriginal",
                            reason = InputErrorReason.PSA_FREE_EXCEEDS_TOTAL,
                            ref = "exam:${exam.id}",
                        ),
                    )
                }
            }

            val combinedInterferences = buildSet {
                addAll(exam.interferences)
                eventsByExamId[exam.id]?.forEach { add(it.type) }
                input.interferenceEvents
                    .filter { it.examId == null && it.eventDate != null }
                    .forEach { ev ->
                        val days = ChronoUnit.DAYS.between(ev.eventDate, exam.collectionDate)
                        val maxDays = if (ev.type.isMajorClinicalOrTrauma) 42L else 2L
                        if (days in 0L..maxDays) add(ev.type)
                    }
            }

            normalizedList.add(
                NormalizedPsaExam(
                    examId = exam.id,
                    collectionDate = exam.collectionDate,
                    psaTotalOriginal = exam.psaTotalOriginal,
                    originalUnit = exam.originalUnit,
                    psaTotalNgMl = totalNgMl,
                    psaTotalDisplayNgMl = ClinicalMath.roundPsaDisplay(totalNgMl),
                    psaFreeNgMl = freeNgMl,
                    isUndetectable = exam.isUndetectable,
                    detectionLimitNgMl = exam.detectionLimitNgMl,
                    laboratoryId = exam.laboratoryId,
                    laboratoryName = exam.laboratoryName,
                    assayMethod = exam.assayMethod,
                    calibrationStandard = exam.calibrationStandard,
                    interferences = combinedInterferences,
                    isConfoundedPreAnalytical = combinedInterferences.isNotEmpty(),
                ),
            )
        }

        for (img in sortedImaging) {
            if (img.examDate.isAfter(input.referenceDate)) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "complementaryExam.examDate",
                        reason = InputErrorReason.FUTURE_EXAM_DATE,
                        ref = "imaging:${img.id}",
                    ),
                )
            }
            val reportedVol = img.prostateVolumeCc
            if (reportedVol != null && reportedVol <= BigDecimal.ZERO) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "complementaryExam.prostateVolumeCc",
                        reason = InputErrorReason.NON_POSITIVE_VOLUME,
                        ref = "imaging:${img.id}",
                    ),
                )
            }
            val dims = listOfNotNull(img.lengthCm, img.widthCm, img.heightCm)
            if (dims.any { it <= BigDecimal.ZERO }) {
                return Stage1Result(
                    invalidSnapshot = buildInvalidInputSnapshot(
                        input = input,
                        spec = spec,
                        patientAge = patientAge,
                        field = "complementaryExam.dimensionsCm",
                        reason = InputErrorReason.INVALID_DIMENSIONS,
                        ref = "imaging:${img.id}",
                    ),
                )
            }
        }

        return Stage1Result(normalizedExams = normalizedList, sortedImaging = sortedImaging)
    }

    private fun buildInvalidInputSnapshot(
        input: ClinicalEngineInput,
        spec: GuidelineProfileSpec,
        patientAge: Int,
        field: String,
        reason: InputErrorReason,
        ref: String,
    ): ClinicalInterpretationSnapshot {
        val observed = ObservedLayer(
            patientAgeYears = patientAge,
            riskTier = input.patientProfile.riskTier,
            normalizedExams = emptyList(),
            latestImaging = null,
            activeFiveAriSummary = null,
            reportedInterferences = emptySet(),
        )
        val finding = buildFinding(
            index = 1,
            ruleId = "RULE-PRE-005",
            layer = FindingLayer.INTERPRETATION,
            severity = FindingSeverity.INVALID_INPUT,
            messageKey = RuleMessageKey.PRE_INVALID_PHYSICAL_INPUT,
            messageParams = mapOf("field" to field, "reason" to reason.name),
            analyzedDataRefs = listOf(ref),
            spec = spec,
            interferenceFactors = emptyList(),
            missingData = emptyList(),
            followUpGuidanceKey = RuleMessageKey.PRE_INVALID_PHYSICAL_INPUT,
        )
        return assembleSnapshot(
            input = input,
            status = EngineStatus.INVALID_INPUT,
            observedLayer = observed,
            calculatedIndicators = CalculatedIndicators.empty(MetricStatus.INVALID_INPUT),
            interpretations = listOf(finding),
            followUps = emptyList(),
            divergences = emptyList(),
            missingDataNotices = emptyList(),
        )
    }

    // -------------------------------------------------------------------------
    // Helpers de Domínio Clínico
    // -------------------------------------------------------------------------

    private fun resolveActiveFiveAri(
        medications: List<MedicationRecord>,
        asOfDate: LocalDate,
    ): FiveAriObservedSummary? {
        val fiveAri = medications
            .filter { med ->
                val endDate = med.endDate
                med.isFiveAri && med.isActive && (endDate == null || !endDate.isBefore(asOfDate))
            }
            .sortedByDescending { it.startDate ?: LocalDate.MIN }
            .firstOrNull() ?: return null

        val durationDays = fiveAri.startDate?.let { ChronoUnit.DAYS.between(it, asOfDate) }
        val isStabilized = fiveAri.isContinuousUse &&
            durationDays != null &&
            durationDays >= ClinicalMath.MIN_FIVE_ARI_STABILIZATION_DAYS

        return FiveAriObservedSummary(
            medicationType = fiveAri.type,
            dosage = fiveAri.dosage,
            startDate = fiveAri.startDate,
            durationDays = durationDays,
            isContinuousUse = fiveAri.isContinuousUse,
            isStabilized = isStabilized,
        )
    }

    private fun detectLabOrAssayChange(
        latest: NormalizedPsaExam,
        previous: NormalizedPsaExam?,
    ): LabChangeType? {
        if (previous == null) return null
        if (latest.calibrationStandard != previous.calibrationStandard) {
            return LabChangeType.CALIBRATION
        }
        if (latest.assayMethod != null && previous.assayMethod != null &&
            !latest.assayMethod.equals(previous.assayMethod, ignoreCase = true)
        ) {
            return LabChangeType.METHOD
        }
        if (latest.laboratoryId != null && previous.laboratoryId != null &&
            !latest.laboratoryId.equals(previous.laboratoryId, ignoreCase = true)
        ) {
            return LabChangeType.LAB
        }
        return null
    }

    private fun detectAnyLabChangeInSeries(exams: List<NormalizedPsaExam>): Boolean {
        for (i in 1 until exams.size) {
            if (detectLabOrAssayChange(exams[i], exams[i - 1]) != null) return true
        }
        return false
    }

    private fun detectFiveAriTransitionInWindow(
        medications: List<MedicationRecord>,
        exams: List<NormalizedPsaExam>,
    ): Boolean {
        if (exams.size < 2) return false
        val firstDate = exams.first().collectionDate
        val lastDate = exams.last().collectionDate
        return medications.filter { it.isFiveAri }.any { med ->
            val startDate = med.startDate
            val endDate = med.endDate
            val startedInside = startDate != null &&
                startDate.isAfter(firstDate) &&
                !startDate.isAfter(lastDate)
            val stoppedInside = endDate != null &&
                endDate.isAfter(firstDate) &&
                !endDate.isAfter(lastDate)
            startedInside || stoppedInside
        }
    }

    private fun extractVolumeCcExact(imaging: ComplementaryExam): BigDecimal? {
        if (imaging.prostateVolumeCc != null) return imaging.prostateVolumeCc
        if (imaging.hasEllipsoidDimensions) {
            return ClinicalMath.calculateEllipsoidVolumeCc(
                lengthCm = imaging.lengthCm!!,
                widthCm = imaging.widthCm!!,
                heightCm = imaging.heightCm!!,
            )
        }
        return null
    }

    private fun resolvePiradsPsadCell(pirads: Int, psad: BigDecimal?): String = when (pirads) {
        1, 2 -> when {
            psad == null -> "PIRADS_1_2_PSAD_UNKNOWN"
            psad > PSAD_HIGH_INT_CUTOFF -> "PIRADS_1_2_PSAD_HIGH_REASSESS"
            else -> "PIRADS_1_2_LOW_RISK_FOLLOWUP"
        }
        3 -> when {
            psad == null -> "PIRADS_3_PSAD_UNKNOWN"
            psad < PSAD_VERY_LOW_CUTOFF -> "PIRADS_3_PSAD_VERY_LOW_OBSERVE"
            psad < PSAD_LOW_INT_CUTOFF -> "PIRADS_3_PSAD_LOW_INT_INDIVIDUALIZE"
            psad <= PSAD_HIGH_INT_CUTOFF -> "PIRADS_3_PSAD_HIGH_INT_STRONGLY_CONSIDER"
            else -> "PIRADS_3_PSAD_HIGH_INVESTIGATE"
        }
        else -> "PIRADS_4_5_PRIORITY_UROLOGY_INVESTIGATION"
    }

    private fun computeGuidelineInterval(
        spec: GuidelineProfileSpec,
        profile: com.prostatetracker.core.model.PatientProfile,
        age: Int,
        psaNgMl: BigDecimal,
    ): Map<String, String> {
        return when (spec.profile) {
            GuidelineProfile.EAU_2026 -> {
                // D3: Somente marcos literais da EAU 2026 (2 anos ou até 8 anos), sem piso artificial nem interpolação.
                val shortInterval = (age <= 45 && psaNgMl > ONE_NG_ML) || (age >= 60 && psaNgMl > TWO_NG_ML)
                val longInterval = (age <= 45 && psaNgMl < ONE_NG_ML) || (age >= 60 && psaNgMl < TWO_NG_ML)
                when {
                    shortInterval -> mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMinYears" to "2",
                        "intervalMaxYears" to "2",
                        "basis" to "EAU_RISK_ADAPTED_2Y",
                    )
                    longInterval -> mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMaxYears" to "8",
                        "basis" to "EAU_LOW_BASELINE_UP_TO_8Y",
                    )
                    else -> mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "basis" to "EAU_INDIVIDUALIZED_SHARED_DECISION",
                    )
                }
            }
            GuidelineProfile.NCCN_2026 -> {
                if (psaNgMl < ONE_NG_ML) {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMinYears" to "2",
                        "intervalMaxYears" to "4",
                        "basis" to "NCCN_PSA_LT_1",
                    )
                } else {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMinYears" to "1",
                        "intervalMaxYears" to "2",
                        "basis" to "NCCN_PSA_1_TO_3",
                    )
                }
            }
            GuidelineProfile.AUA_SUO_2026 -> mapOf(
                "guidelineProfile" to spec.profile.name,
                "intervalMinYears" to "2",
                "intervalMaxYears" to "4",
                "basis" to "AUA_SUO_2_TO_4Y",
            )
            GuidelineProfile.ACS_2026 -> {
                val isHighRiskAnnual = profile.isBlackOrAfricanAncestry == true ||
                    profile.hasFirstDegreeRelativeDiagnosedUnder65 == true ||
                    profile.hasMultipleFirstDegreeRelatives == true ||
                    profile.hasVeryHighGeneticRisk
                if (isHighRiskAnnual) {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMinYears" to "1",
                        "intervalMaxYears" to "1",
                        "basis" to "ACS_HIGH_RISK_1Y",
                    )
                } else {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMinYears" to "2",
                        "intervalMaxYears" to "2",
                        "basis" to "ACS_STANDARD_2Y",
                    )
                }
            }
            GuidelineProfile.BR_CONJUNTAS_2026 -> {
                // D1: Sem intervalos numéricos artificiais; recomendação qualitativa individualizada.
                if (age > 60 && psaNgMl < ONE_NG_ML) {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "basis" to "BR_2026_AGE_GT_60_PSA_LT_1_EXTENDED_QUALITATIVE",
                    )
                } else {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "basis" to "BR_2026_INDIVIDUALIZED_QUALITATIVE",
                    )
                }
            }
            GuidelineProfile.UK_NSC_NICE_2026 -> {
                // D5: Fonte primária (service.gov.uk, mai/2026): BRCA2 + histórico familiar + 45-61 anos -> 2 anos.
                // Não ampliar por inferência quando histórico familiar não estiver explicitamente confirmado.
                if (profile.germlineMutations.contains(GermlineMutation.BRCA2) &&
                    age in 45..61 &&
                    profile.hasFamilyHistoryProstateCancer == true
                ) {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "intervalMinYears" to "2",
                        "intervalMaxYears" to "2",
                        "basis" to "UK_NSC_BRCA2_FAMILY_HISTORY_2Y",
                    )
                } else {
                    mapOf(
                        "guidelineProfile" to spec.profile.name,
                        "basis" to "NO_ROUTINE_POPULATION_SCREENING",
                    )
                }
            }
            GuidelineProfile.MS_INCA_BR -> mapOf(
                "guidelineProfile" to spec.profile.name,
                "basis" to "NO_ROUTINE_POPULATION_SCREENING",
            )
            GuidelineProfile.USPSTF_2018 -> mapOf(
                // D4: USPSTF 2018 não define algoritmo numérico prescritivo de periodicidade.
                "guidelineProfile" to spec.profile.name,
                "basis" to "USPSTF_GRADE_C_SHARED_DECISION_QUALITATIVE",
            )
        }
    }

    private fun computeMissingFields(
        profile: com.prostatetracker.core.model.PatientProfile,
        latestExam: NormalizedPsaExam,
        activeFiveAri: FiveAriObservedSummary?,
        imagingVolumeExact: BigDecimal?,
        labChanged: Boolean,
    ): List<MissingField> = buildList {
        if (latestExam.laboratoryId.isNullOrBlank()) {
            add(MissingField.LABORATORY_ID)
        }
        if (labChanged && latestExam.calibrationStandard == CalibrationStandard.UNKNOWN) {
            add(MissingField.CALIBRATION_STANDARD)
        }
        if (profile.uses5AriStatus == null && activeFiveAri == null) {
            add(MissingField.FIVE_ARI_STATUS)
        }
        if (latestExam.psaTotalNgMl > THREE_NG_ML && imagingVolumeExact == null) {
            add(MissingField.PROSTATE_VOLUME_FOR_PSAD)
        }
    }

    private fun affectedAnalysesFor(field: MissingField): List<String> = when (field) {
        MissingField.LABORATORY_ID -> listOf("INTER_ASSAY_COMPARABILITY", "PSAV_CONSISTENCY")
        MissingField.CALIBRATION_STANDARD -> listOf("WHO_VS_HYBRITECH_BIAS_CHECK")
        MissingField.FIVE_ARI_STATUS -> listOf("FIVE_ARI_SUPPRESSION_AND_NADIR")
        MissingField.PROSTATE_VOLUME_FOR_PSAD -> listOf("PSAD_CALCULATION")
        MissingField.FAMILY_HISTORY_OR_ANCESTRY -> listOf("RISK_STRATIFICATION")
    }

    // -------------------------------------------------------------------------
    // Montagem de Achados, Explicabilidade e Snapshot SHA-256
    // -------------------------------------------------------------------------

    private fun buildFinding(
        index: Int,
        ruleId: String,
        layer: FindingLayer,
        severity: FindingSeverity,
        messageKey: RuleMessageKey,
        messageParams: Map<String, String>,
        analyzedDataRefs: List<String>,
        spec: GuidelineProfileSpec,
        interferenceFactors: List<String>,
        missingData: List<String>,
        guidelineDivergenceSummaryKey: RuleMessageKey? = null,
        followUpGuidanceKey: RuleMessageKey,
    ): ClinicalFinding {
        val ruleMeta = catalogProvider.getRule(ruleId)
        val explainability = ExplainabilityRecord(
            analyzedDataRefs = analyzedDataRefs,
            ruleId = ruleId,
            ruleCatalogVersion = catalogProvider.catalogVersion,
            guidelineNameAndVersion = "${spec.officialName} — ${spec.version}",
            referenceIds = ruleMeta.referenceIds,
            interferenceFactors = interferenceFactors,
            missingData = missingData,
            guidelineDivergenceSummaryKey = guidelineDivergenceSummaryKey,
            followUpGuidanceKey = followUpGuidanceKey,
        )
        return ClinicalFinding(
            id = "finding-$ruleId-${layer.name}-$index",
            ruleId = ruleId,
            layer = layer,
            severity = severity,
            messageKey = messageKey,
            messageParams = messageParams,
            explainability = explainability,
            isNonDiagnosticDisclaimerRequired = true,
        )
    }

    private fun assembleSnapshot(
        input: ClinicalEngineInput,
        status: EngineStatus,
        observedLayer: ObservedLayer,
        calculatedIndicators: CalculatedIndicators?,
        interpretations: List<ClinicalFinding>,
        followUps: List<ClinicalFinding>,
        divergences: List<GuidelineDivergenceNote>,
        missingDataNotices: List<MissingDataNotice>,
    ): ClinicalInterpretationSnapshot {
        val spec = catalogProvider.getProfileSpec(input.guidelineProfile)
        // A-01: Resolve temporalGuidance antes do hash para que mudanças em resolvedDate/uses5AriStatus/window
        // alterem deterministicamente snapshotIntegrityHash e snapshotId.
        val provisionalGuidance = TemporalGuidanceResolver.resolve(
            input = input,
            spec = spec,
            catalogProvider = catalogProvider,
            status = status,
            snapshotId = "pending",
            observedLayer = observedLayer,
            interpretations = interpretations,
            followUps = followUps,
        )
        val integrityHash = computeSnapshotIntegrityHash(
            input = input,
            status = status,
            observedLayer = observedLayer,
            calculatedIndicators = calculatedIndicators,
            interpretations = interpretations,
            followUps = followUps,
            divergences = divergences,
            missingDataNotices = missingDataNotices,
            temporalGuidance = provisionalGuidance,
        )
        val snapshotId = "snap-${integrityHash.take(16)}"
        val temporalGuidance = provisionalGuidance.copy(evaluationSnapshotId = snapshotId)
        return ClinicalInterpretationSnapshot(
            snapshotId = snapshotId,
            generatedAtUtc = clock.instant(),
            referenceDate = input.referenceDate,
            engineContractVersion = catalogProvider.contractVersion,
            ruleCatalogVersion = catalogProvider.catalogVersion,
            rulesetSha256 = catalogProvider.rulesetSha256,
            guidelineProfile = input.guidelineProfile,
            engineStatus = status,
            snapshotIntegrityHash = integrityHash,
            layer1Observed = observedLayer,
            layer2Calculated = calculatedIndicators,
            layer3Interpretations = interpretations,
            layer4FollowUp = followUps,
            guidelineDivergences = divergences,
            missingDataNotices = missingDataNotices,
            temporalGuidance = temporalGuidance,
        )
    }

    private fun computeSnapshotIntegrityHash(
        input: ClinicalEngineInput,
        status: EngineStatus,
        observedLayer: ObservedLayer,
        calculatedIndicators: CalculatedIndicators?,
        interpretations: List<ClinicalFinding>,
        followUps: List<ClinicalFinding>,
        divergences: List<GuidelineDivergenceNote>,
        missingDataNotices: List<MissingDataNotice>,
        temporalGuidance: com.prostatetracker.core.model.TemporalFollowUpGuidance,
    ): String {
        val canonical = buildString {
            append("contract=").append(catalogProvider.contractVersion).append('\n')
            append("catalog=").append(catalogProvider.catalogVersion).append('\n')
            append("ruleset=").append(catalogProvider.rulesetSha256).append('\n')
            append("refDate=").append(input.referenceDate).append('\n')
            append("guideline=").append(input.guidelineProfile.name).append('\n')
            append("uses5AriStatus=").append(input.patientProfile.uses5AriStatus).append('\n')
            append("status=").append(status.name).append('\n')
            append("age=").append(observedLayer.patientAgeYears).append('\n')
            observedLayer.normalizedExams.forEach { e ->
                append("exam|").append(e.examId).append('|')
                    .append(e.collectionDate).append('|')
                    .append(e.psaTotalNgMl.stripTrailingZeros().toPlainString()).append('|')
                    .append(e.psaFreeNgMl?.stripTrailingZeros()?.toPlainString().orEmpty()).append('|')
                    .append(e.isUndetectable).append('|')
                    .append(e.isConfoundedPreAnalytical).append('\n')
            }
            input.interferenceEvents.sortedBy { it.id }.forEach { ev ->
                append("intEvent|").append(ev.id).append('|')
                    .append(ev.type.name).append('|')
                    .append(ev.eventDate).append('|')
                    .append(ev.resolvedDate).append('\n')
            }
            append("temporal|").append(temporalGuidance.priority.name).append('|')
                .append(temporalGuidance.kind.name).append('|')
                .append(temporalGuidance.sourceRuleId).append('|')
                .append(temporalGuidance.blockReason?.name.orEmpty()).append('|')
                .append(temporalGuidance.suppressedRuleIds.joinToString(",")).append('|')
                .append(temporalGuidance.window?.minAmount).append('|')
                .append(temporalGuidance.window?.maxAmount).append('|')
                .append(temporalGuidance.window?.unit?.name.orEmpty()).append('|')
                .append(temporalGuidance.window?.anchorDate).append('|')
                .append(temporalGuidance.window?.earliestDate).append('|')
                .append(temporalGuidance.window?.latestDate).append('\n')
            if (calculatedIndicators != null) {
                append("calc|")
                    .append(calculatedIndicators.deltaPsaAbs.status).append(':')
                    .append(calculatedIndicators.deltaPsaAbs.displayValue?.toPlainString().orEmpty()).append('|')
                    .append(calculatedIndicators.deltaPsaPct.status).append(':')
                    .append(calculatedIndicators.deltaPsaPct.displayValue?.toPlainString().orEmpty()).append('|')
                    .append(calculatedIndicators.freeToTotalRatioPct.status).append(':')
                    .append(calculatedIndicators.freeToTotalRatioPct.displayValue?.toPlainString().orEmpty()).append('|')
                    .append(calculatedIndicators.psav.status).append(':')
                    .append(calculatedIndicators.psav.displayValue?.toPlainString().orEmpty()).append('|')
                    .append(calculatedIndicators.psad.status).append(':')
                    .append(calculatedIndicators.psad.value?.toPlainString().orEmpty()).append('|')
                    .append(calculatedIndicators.fiveAriNadir.status).append(':')
                    .append(calculatedIndicators.fiveAriNadir.displayValue?.toPlainString().orEmpty()).append('\n')
            }
            (interpretations + followUps).forEach { f ->
                append("finding|").append(f.ruleId).append('|')
                    .append(f.layer.name).append('|')
                    .append(f.severity.name).append('|')
                    .append(f.messageKey.key).append('|')
                    .append(f.messageParams.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" })
                    .append('\n')
            }
            divergences.forEach { d ->
                append("div|").append(d.ruleId).append('|').append(d.topic).append('\n')
            }
            missingDataNotices.forEach { m ->
                append("miss|").append(m.field.name).append('\n')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
