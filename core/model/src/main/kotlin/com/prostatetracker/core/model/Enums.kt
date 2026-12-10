package com.prostatetracker.core.model

import kotlinx.serialization.Serializable

/**
 * Perfis oficiais de diretrizes clínicas suportados na v1.
 */
@Serializable
enum class GuidelineProfile {
    BR_CONJUNTAS_2026,
    EAU_2026,
    AUA_SUO_2026,
    NCCN_2026,
    ACS_2026,
    MS_INCA_BR,
    USPSTF_2018,
    UK_NSC_NICE_2026,
}

/**
 * Unidades de concentração de PSA aceitas na entrada.
 * Unidade canônica interna: NG_ML (ng/mL).
 */
@Serializable
enum class PsaUnit {
    NG_ML,
    UG_L,
    NG_DL,
    PG_ML,
}

/**
 * Padrão de calibração analítica do ensaio de PSA (REF-33).
 */
@Serializable
enum class CalibrationStandard {
    WHO_96_670,
    HYBRITECH,
    UNKNOWN,
}

/**
 * Status global de execução do Motor Clínico.
 */
@Serializable
enum class EngineStatus {
    EVALUATED,
    ONCOLOGY_BLOCKED,
    INVALID_INPUT,
    INSUFFICIENT_DATA,
}

/**
 * As 4 camadas rigorosamente separadas de saída do Motor Clínico.
 */
@Serializable
enum class FindingLayer {
    OBSERVED,
    CALCULATED,
    INTERPRETATION,
    FOLLOW_UP,
}

/**
 * Severidade clínica neutra (política anti-semáforo oncológico).
 */
@Serializable
enum class FindingSeverity {
    INFO,
    ATTENTION,
    PRIORITY_EVALUATION,
    BLOCKED,
    INSUFFICIENT_DATA,
    INVALID_INPUT,
}

/**
 * Fatores de interferência pré-analítica documentados (REF-32, REF-12).
 */
@Serializable
enum class InterferenceType(
    val isMajorClinicalOrTrauma: Boolean,
    val requiresClinicalResolutionDate: Boolean = false,
    val isProceduralTrauma: Boolean = false,
) {
    ACUTE_OR_RECENT_PROSTATITIS_LT_6W(
        isMajorClinicalOrTrauma = true,
        requiresClinicalResolutionDate = true,
    ),
    UTI_ACTIVE_OR_LT_6W(
        isMajorClinicalOrTrauma = true,
        requiresClinicalResolutionDate = true,
    ),
    URINARY_RETENTION_OR_CATHETER_LT_6W(
        isMajorClinicalOrTrauma = true,
        requiresClinicalResolutionDate = true,
    ),
    PROSTATE_BIOPSY_OR_CYSTOSCOPY_OR_SURGERY_LT_6W(
        isMajorClinicalOrTrauma = true,
        isProceduralTrauma = true,
    ),
    EJACULATION_LT_48H(isMajorClinicalOrTrauma = false),
    VIGOROUS_CYCLING_LT_48H(isMajorClinicalOrTrauma = false),
    PROSTATIC_MASSAGE_OR_POST_DRE_COLLECTION(isMajorClinicalOrTrauma = false),
}

/**
 * Tipo de medicação com relevância prostática.
 */
@Serializable
enum class MedicationType {
    FINASTERIDE,
    DUTASTERIDE,
    OTHER,
}

/**
 * Apresentação específica de inibidores da 5-alfa-redutase (5-ARIs).
 */
@Serializable
enum class FiveAriDosage {
    FINASTERIDE_1MG,
    FINASTERIDE_5MG,
    DUTASTERIDE_0_5MG,
    OTHER_5ARI,
}

/**
 * Modalidade de exame de imagem prostática para estimativa de volume / PI-RADS.
 */
@Serializable
enum class ImagingModality {
    MRI,
    TRUS,
    ABDOMINAL_US,
    OTHER,
}

/**
 * Variantes genéticas germinativas de altíssimo risco (RULE-RISK-002).
 */
@Serializable
enum class GermlineMutation {
    BRCA1,
    BRCA2,
    LYNCH_SYNDROME,
    HOXB13,
}

/**
 * Gatilhos do Gate Oncológico Obrigatório (RULE-GATE-001).
 */
@Serializable
enum class OncologyTrigger {
    PRIOR_PROSTATE_CANCER_DIAGNOSIS,
    ACTIVE_SURVEILLANCE,
    PRIOR_RADICAL_PROSTATECTOMY,
    PRIOR_PROSTATE_RADIOTHERAPY,
    ANDROGEN_DEPRIVATION_THERAPY,
}

/**
 * Status de aplicabilidade de um indicador matemático calculado (Camada 2).
 */
@Serializable
enum class MetricStatus {
    APPLICABLE,
    INSUFFICIENT_DATA,
    NOT_APPLICABLE_ZERO_BASELINE,
    NOT_APPLICABLE_ZERO_TOTAL,
    NOT_APPLICABLE_CONFOUNDED,
    NOT_APPLICABLE_5ARI_TRANSITION,
    INVALID_INPUT,
}

/**
 * Motivos estruturados de rejeição física na entrada (RULE-PRE-005).
 */
@Serializable
enum class InputErrorReason {
    MISSING_PSA_TOTAL,
    NEGATIVE_PSA_TOTAL,
    NEGATIVE_PSA_FREE,
    PSA_FREE_EXCEEDS_TOTAL,
    NON_POSITIVE_VOLUME,
    INVALID_DIMENSIONS,
    FUTURE_EXAM_DATE,
}

/**
 * Tipo de quebra de comparabilidade analítica (RULE-PRE-004).
 */
@Serializable
enum class LabChangeType {
    CALIBRATION,
    METHOD,
    LAB,
}

/**
 * Faixas contextuais da relação PSA Livre / Total (%fPSA) na zona cinzenta.
 */
@Serializable
enum class FreeToTotalBand {
    LOW_LT_15,
    INTERMEDIATE_15_25,
    HIGH_GT_25,
}

/**
 * Faixas contextuais da Densidade do PSA (PSAD — EAU/CBR).
 */
@Serializable
enum class PsadBand {
    VERY_LOW,
    LOW_INT,
    HIGH_INT,
    HIGH,
}

/**
 * Estrato de risco preventivo do paciente.
 */
@Serializable
enum class RiskTier {
    STANDARD,
    HIGH,
    VERY_HIGH_GENETIC,
}

/**
 * Campos complementares ausentes sinalizados explicitamente (RULE-DATA-002).
 */
@Serializable
enum class MissingField {
    LABORATORY_ID,
    CALIBRATION_STANDARD,
    FIVE_ARI_STATUS,
    PROSTATE_VOLUME_FOR_PSAD,
    FAMILY_HISTORY_OR_ANCESTRY,
}

/**
 * Chaves tipadas de mensagem para i18n (PT-BR / EN).
 * ZERO strings humanas de UI acopladas ao motor clínico.
 */
@Serializable
enum class RuleMessageKey(val key: String) {
    // GATE
    GATE_ONCOLOGY_BLOCKED("clinical.gate.oncology_blocked"),

    // PRE
    PRE_TRANSIENT_INTERFERENCE_DETECTED("clinical.pre.transient_interference_detected"),
    PRE_FIVE_ARI_STABILIZING("clinical.pre.five_ari_stabilizing"),
    PRE_FIVE_ARI_NADIR_MONITORING("clinical.pre.five_ari_nadir_monitoring"),
    PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR("clinical.pre.five_ari_isolated_rise_above_nadir"),
    PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR("clinical.pre.five_ari_confirmed_rise_above_nadir"),
    PRE_LAB_OR_ASSAY_CHANGED("clinical.pre.lab_or_assay_changed"),
    PRE_INVALID_PHYSICAL_INPUT("clinical.pre.invalid_physical_input"),

    // ABS
    ABS_FIRST_ELEVATION_CONFIRM_REPEAT("clinical.abs.first_elevation_confirm_repeat"),
    ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL("clinical.abs.persistent_elevation_urology_eval"),
    ABS_MARKED_ELEVATION_PRIORITY_EVAL("clinical.abs.marked_elevation_priority_eval"),
    ABS_BELOW_THRESHOLD_CONTEXTUAL("clinical.abs.below_threshold_contextual"),
    ABS_GUIDELINE_DIVERGENCE_POLICY("clinical.abs.guideline_divergence_policy"),

    // EVO
    EVO_ABRUPT_RISE_CHECK_CONFOUNDERS("clinical.evo.abrupt_rise_check_confounders"),
    EVO_PSAV_CONTEXTUAL_TREND("clinical.evo.psav_contextual_trend"),
    EVO_PSAV_ALONE_NOT_BIOPSY_TRIGGER("clinical.evo.psav_alone_not_biopsy_trigger"),
    EVO_PSA_DROP_DOES_NOT_EXCLUDE_CANCER("clinical.evo.psa_drop_does_not_exclude_cancer"),

    // FREE
    FREE_RATIO_IN_GREY_ZONE("clinical.free.ratio_in_grey_zone"),
    FREE_RATIO_OUTSIDE_GREY_ZONE("clinical.free.ratio_outside_grey_zone"),

    // DENS
    DENS_PSAD_STRATIFICATION("clinical.dens.psad_stratification"),
    DENS_PIRADS_PSAD_MATRIX_CONTEXT("clinical.dens.pirads_psad_matrix_context"),
    DENS_MPMRI_GUIDELINE_DIVERGENCE("clinical.dens.mpmri_guideline_divergence"),

    // RISK
    RISK_HIGH_RISK_ANCESTRY_OR_FAMILY("clinical.risk.high_risk_ancestry_or_family"),
    RISK_VERY_HIGH_GENETIC_RISK("clinical.risk.very_high_genetic_risk"),
    RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL("clinical.risk.symptomatic_or_suspicious_dre_eval"),

    // FREQ
    FREQ_GUIDELINE_FOLLOWUP_INTERVAL("clinical.freq.guideline_followup_interval"),
    FREQ_BELOW_SCREENING_START_AGE("clinical.freq.below_screening_start_age"),
    FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT("clinical.freq.older_age_life_expectancy_caveat"),
    FREQ_DRE_GUIDELINE_DIVERGENCE("clinical.freq.dre_guideline_divergence"),

    // DATA
    DATA_INSUFFICIENT_LONGITUDINAL_SERIES("clinical.data.insufficient_longitudinal_series"),
    DATA_MISSING_CONTEXTUAL_FIELDS("clinical.data.missing_contextual_fields"),

    // FOLLOW-UP GENÉRICO NÃO-DIAGNÓSTICO
    FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION("clinical.followup.non_diagnostic_medical_discussion"),
}
