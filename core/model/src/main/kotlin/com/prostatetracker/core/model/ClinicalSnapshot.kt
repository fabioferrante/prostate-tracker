package com.prostatetracker.core.model

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Exame de PSA normalizado para ng/mL na Camada 1 (Observado).
 */
data class NormalizedPsaExam(
    val examId: String,
    val collectionDate: LocalDate,
    val psaTotalOriginal: BigDecimal?,
    val originalUnit: PsaUnit,
    val psaTotalNgMl: BigDecimal,
    val psaTotalDisplayNgMl: BigDecimal,
    val psaFreeNgMl: BigDecimal?,
    val isUndetectable: Boolean,
    val detectionLimitNgMl: BigDecimal?,
    val laboratoryId: String?,
    val laboratoryName: String?,
    val assayMethod: String?,
    val calibrationStandard: CalibrationStandard,
    val interferences: Set<InterferenceType>,
    val isConfoundedPreAnalytical: Boolean,
)

/**
 * Resumo observado de uso ativo de 5-ARI na Camada 1.
 */
data class FiveAriObservedSummary(
    val medicationType: MedicationType,
    val dosage: FiveAriDosage?,
    val startDate: LocalDate?,
    val durationDays: Long?,
    val isContinuousUse: Boolean,
    val isStabilized: Boolean,
)

/**
 * Camada 1 — Dados Observados (estritamente brutos + normalizados).
 */
data class ObservedLayer(
    val patientAgeYears: Int,
    val riskTier: RiskTier,
    val normalizedExams: List<NormalizedPsaExam>,
    val latestImaging: ComplementaryExam?,
    val activeFiveAriSummary: FiveAriObservedSummary?,
    val reportedInterferences: Set<InterferenceType>,
)

/**
 * Valor calculado encapsulado com status explícito (jamais NaN/Infinity silencioso).
 */
data class CalculatedMetric(
    val status: MetricStatus,
    val value: BigDecimal? = null,
    val displayValue: BigDecimal? = null,
    val unit: String? = null,
    val formulaId: String,
    val flags: Set<String> = emptySet(),
)

/**
 * Camada 2 — Indicadores Matematicamente Calculados (BigDecimal HALF_UP).
 */
data class CalculatedIndicators(
    val deltaPsaAbs: CalculatedMetric,
    val deltaPsaPct: CalculatedMetric,
    val deltaDays: Long? = null,
    val freeToTotalRatioPct: CalculatedMetric,
    val psav: CalculatedMetric,
    val psavMeasurementCount: Int = 0,
    val psavSpanDays: Long? = null,
    val psad: CalculatedMetric,
    val psadVolumeCcExact: BigDecimal? = null,
    val psadVolumeCcDisplay: BigDecimal? = null,
    val psadVolumeModality: ImagingModality? = null,
    val isStaleVolume: Boolean = false,
    val fiveAriNadir: CalculatedMetric,
    val fiveAriNadirDate: LocalDate? = null,
    val deltaFromNadir: CalculatedMetric,
    val isConfirmedRiseAboveNadir: Boolean = false,
) {
    companion object {
        fun empty(status: MetricStatus = MetricStatus.INSUFFICIENT_DATA): CalculatedIndicators =
            CalculatedIndicators(
                deltaPsaAbs = CalculatedMetric(status = status, unit = "ng/mL", formulaId = "FORMULA-DELTA-001"),
                deltaPsaPct = CalculatedMetric(status = status, unit = "%", formulaId = "FORMULA-DELTA-001"),
                freeToTotalRatioPct = CalculatedMetric(status = status, unit = "%", formulaId = "FORMULA-FPSA-001"),
                psav = CalculatedMetric(status = status, unit = "ng/mL/year", formulaId = "FORMULA-PSAV-001"),
                psad = CalculatedMetric(status = status, unit = "ng/mL/cm3", formulaId = "FORMULA-PSAD-001"),
                fiveAriNadir = CalculatedMetric(status = status, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                deltaFromNadir = CalculatedMetric(status = status, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
            )
    }
}

/**
 * Contrato obrigatório de explicabilidade anexado a 100% dos achados das Camadas 3 e 4.
 */
data class ExplainabilityRecord(
    val analyzedDataRefs: List<String>,
    val ruleId: String,
    val ruleCatalogVersion: String,
    val guidelineNameAndVersion: String,
    val referenceIds: List<String>,
    val interferenceFactors: List<String>,
    val missingData: List<String>,
    val guidelineDivergenceSummaryKey: RuleMessageKey? = null,
    val followUpGuidanceKey: RuleMessageKey,
)

/**
 * Achado clínico determinístico (Camada 3 — INTERPRETATION ou Camada 4 — FOLLOW_UP).
 */
data class ClinicalFinding(
    val id: String,
    val ruleId: String,
    val layer: FindingLayer,
    val severity: FindingSeverity,
    val messageKey: RuleMessageKey,
    val messageParams: Map<String, String> = emptyMap(),
    val explainability: ExplainabilityRecord,
    val isNonDiagnosticDisclaimerRequired: Boolean = true,
)

/**
 * Nota estruturada de divergência real entre diretrizes clínicas.
 */
data class GuidelineDivergenceNote(
    val ruleId: String,
    val topic: String,
    val selectedProfile: GuidelineProfile,
    val contrastingProfiles: List<GuidelineProfile>,
    val messageKey: RuleMessageKey,
    val messageParams: Map<String, String> = emptyMap(),
    val referenceIds: List<String>,
)

/**
 * Aviso explícito de metadado clínico ou laboratorial ausente (RULE-DATA-002).
 */
data class MissingDataNotice(
    val field: MissingField,
    val messageKey: RuleMessageKey,
    val affectedAnalyses: List<String>,
)

/**
 * Snapshot imutável de saída do Motor Clínico (Estágio 6).
 */
data class ClinicalInterpretationSnapshot(
    val snapshotId: String,
    val generatedAtUtc: Instant,
    val referenceDate: LocalDate,
    val engineContractVersion: String,
    val ruleCatalogVersion: String,
    val rulesetSha256: String,
    val guidelineProfile: GuidelineProfile,
    val engineStatus: EngineStatus,
    val snapshotIntegrityHash: String,
    val layer1Observed: ObservedLayer,
    val layer2Calculated: CalculatedIndicators?,
    val layer3Interpretations: List<ClinicalFinding>,
    val layer4FollowUp: List<ClinicalFinding>,
    val guidelineDivergences: List<GuidelineDivergenceNote>,
    val missingDataNotices: List<MissingDataNotice>,
    val temporalGuidance: TemporalFollowUpGuidance? = null,
) {
    val allFindings: List<ClinicalFinding>
        get() = layer3Interpretations + layer4FollowUp

    val triggeredRuleIds: Set<String>
        get() = buildSet {
            layer3Interpretations.forEach { add(it.ruleId) }
            layer4FollowUp.forEach { add(it.ruleId) }
            guidelineDivergences.forEach { add(it.ruleId) }
        }
}

/**
 * Contrato de entrada imutável do Motor Clínico.
 */
data class ClinicalEngineInput(
    val patientProfile: PatientProfile,
    val psaExams: List<PsaExam> = emptyList(),
    val medications: List<MedicationRecord> = emptyList(),
    val conditions: List<ClinicalCondition> = emptyList(),
    val interferenceEvents: List<PreAnalyticalInterferenceEvent> = emptyList(),
    val complementaryExams: List<ComplementaryExam> = emptyList(),
    val referenceDate: LocalDate,
    val guidelineProfile: GuidelineProfile = patientProfile.guidelineProfile,
    val ruleCatalogVersion: String = "1.0.0-v1-2026.12",
)

/**
 * Interface pura do Motor Clínico Determinístico.
 */
interface ClinicalEngine {
    fun evaluate(input: ClinicalEngineInput): ClinicalInterpretationSnapshot
}
