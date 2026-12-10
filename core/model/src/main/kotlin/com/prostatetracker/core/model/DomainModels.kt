package com.prostatetracker.core.model

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Perfil clínico do paciente (imutável).
 * Contém todas as 5 flags oncológicas obrigatórias do Gate Oncológico (RULE-GATE-001).
 * `toString()` é redactado para impedir vazamento acidental de PHI/PII em logs.
 */
data class PatientProfile(
    val id: String = "patient-default",
    val birthDate: LocalDate,
    val guidelineProfile: GuidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
    // 5 flags oncológicas obrigatórias (RULE-GATE-001)
    val hasPriorProstateCancerDiagnosis: Boolean = false,
    val onActiveSurveillance: Boolean = false,
    val hasPriorRadicalProstatectomy: Boolean = false,
    val hasPriorProstateRadiotherapy: Boolean = false,
    val onAndrogenDeprivationTherapy: Boolean = false,
    // Fatores de risco
    val hasFamilyHistoryProstateCancer: Boolean? = false,
    val hasFirstDegreeRelativeDiagnosedUnder65: Boolean? = false,
    val hasMultipleFirstDegreeRelatives: Boolean? = false,
    val isBlackOrAfricanAncestry: Boolean? = false,
    val hasBrcaOrHereditaryMutation: Boolean = false,
    val germlineMutations: Set<GermlineMutation> = emptySet(),
    val hasHighPolygenicRiskScore: Boolean = false,
    // Sintomas e exame físico
    val hasLuts: Boolean = false,
    val hasVisibleHematuria: Boolean = false,
    val hasSuspiciousDre: Boolean = false,
    // Status explícito de uso de 5-ARI (null = não informado -> RULE-DATA-002)
    val uses5AriStatus: Boolean? = false,
) {
    /**
     * Retorna os gatilhos oncológicos ativos (se não-vazio, RULE-GATE-001 bloqueia imediatamente).
     */
    fun activeOncologyTriggers(): List<OncologyTrigger> = buildList {
        if (hasPriorProstateCancerDiagnosis) add(OncologyTrigger.PRIOR_PROSTATE_CANCER_DIAGNOSIS)
        if (onActiveSurveillance) add(OncologyTrigger.ACTIVE_SURVEILLANCE)
        if (hasPriorRadicalProstatectomy) add(OncologyTrigger.PRIOR_RADICAL_PROSTATECTOMY)
        if (hasPriorProstateRadiotherapy) add(OncologyTrigger.PRIOR_PROSTATE_RADIOTHERAPY)
        if (onAndrogenDeprivationTherapy) add(OncologyTrigger.ANDROGEN_DEPRIVATION_THERAPY)
    }

    val hasAnyOncologyTrigger: Boolean
        get() = hasPriorProstateCancerDiagnosis ||
            onActiveSurveillance ||
            hasPriorRadicalProstatectomy ||
            hasPriorProstateRadiotherapy ||
            onAndrogenDeprivationTherapy

    val hasAnyClinicalSymptomOrSuspiciousDre: Boolean
        get() = hasLuts || hasVisibleHematuria || hasSuspiciousDre

    val hasVeryHighGeneticRisk: Boolean
        get() = hasBrcaOrHereditaryMutation || germlineMutations.isNotEmpty() || hasHighPolygenicRiskScore

    val hasHighRiskAncestryOrFamily: Boolean
        get() = isBlackOrAfricanAncestry == true || hasFamilyHistoryProstateCancer == true

    val riskTier: RiskTier
        get() = when {
            hasVeryHighGeneticRisk -> RiskTier.VERY_HIGH_GENETIC
            hasHighRiskAncestryOrFamily -> RiskTier.HIGH
            else -> RiskTier.STANDARD
        }

    override fun toString(): String = "PatientProfile(id=***, guideline=$guidelineProfile)"
}

/**
 * Registro bruto de exame laboratorial de PSA (Camada 1 — Observado).
 * `toString()` redactado para impedir exposição de valores clínicos em logs.
 */
data class PsaExam(
    val id: String,
    val psaTotalOriginal: BigDecimal?,
    val psaFreeOriginal: BigDecimal? = null,
    val originalUnit: PsaUnit = PsaUnit.NG_ML,
    val psaFreeUnit: PsaUnit? = null,
    val isUndetectable: Boolean = false,
    val detectionLimitNgMl: BigDecimal? = null,
    val collectionDate: LocalDate,
    val laboratoryId: String? = null,
    val laboratoryName: String? = null,
    val assayMethod: String? = null,
    val calibrationStandard: CalibrationStandard = CalibrationStandard.UNKNOWN,
    val interferences: Set<InterferenceType> = emptySet(),
) {
    override fun toString(): String = "PsaExam(id=***)"
}

/**
 * Registro de medicação relevante (ex.: finasterida, dutasterida).
 */
data class MedicationRecord(
    val id: String,
    val type: MedicationType,
    val dosage: FiveAriDosage? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val isContinuousUse: Boolean = true,
    val isActive: Boolean = true,
) {
    val isFiveAri: Boolean
        get() = type == MedicationType.FINASTERIDE || type == MedicationType.DUTASTERIDE

    override fun toString(): String = "MedicationRecord(id=***, type=$type)"
}

/**
 * Condição clínica associada declarada pelo usuário (ex.: HPB, prostatite).
 */
data class ClinicalCondition(
    val id: String,
    val code: String,
    val onsetDate: LocalDate? = null,
    val isActive: Boolean = true,
) {
    override fun toString(): String = "ClinicalCondition(id=***)"
}

/**
 * Evento de interferência pré-analítica associado a um exame ou data.
 *
 * `resolvedDate` (D7): data opcional de resolução clínica (ex.: término de tratamento de ITU/prostatite).
 * Quando ausente em infecções/inflamações, bloqueia cálculo automático de janela pós-resolução.
 */
data class PreAnalyticalInterferenceEvent(
    val id: String,
    val examId: String? = null,
    val type: InterferenceType,
    val eventDate: LocalDate? = null,
    val resolvedDate: LocalDate? = null,
    val hoursBeforeCollection: Int? = null,
) {
    override fun toString(): String = "PreAnalyticalInterferenceEvent(id=***, type=$type)"
}

/**
 * Exame complementar de imagem prostática (RM multiparamétrica ou Ultrassom).
 */
data class ComplementaryExam(
    val id: String,
    val prostateVolumeCc: BigDecimal? = null,
    val lengthCm: BigDecimal? = null,
    val widthCm: BigDecimal? = null,
    val heightCm: BigDecimal? = null,
    val modality: ImagingModality,
    val examDate: LocalDate,
    val piradsScore: Int? = null,
) {
    val hasEllipsoidDimensions: Boolean
        get() = lengthCm != null && widthCm != null && heightCm != null

    override fun toString(): String = "ComplementaryExam(id=***, modality=$modality)"
}
