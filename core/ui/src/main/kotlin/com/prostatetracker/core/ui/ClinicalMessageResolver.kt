package com.prostatetracker.core.ui

import android.content.Context
import androidx.annotation.StringRes
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.FindingSeverity
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.MissingField
import com.prostatetracker.core.model.OncologyTrigger
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RuleMessageKey
import java.math.BigDecimal
import java.util.Locale

/**
 * Resolvedor exaustivo de chaves tipadas do domínio (`:core:model`) para recursos
 * localizados (`@StringRes`) em PT-BR e EN, sem acoplar strings humanas ao motor clínico.
 */
object ClinicalMessageResolver {

    @StringRes
    fun stringResFor(key: RuleMessageKey): Int = when (key) {
        RuleMessageKey.GATE_ONCOLOGY_BLOCKED -> R.string.clinical_gate_oncology_blocked

        RuleMessageKey.PRE_TRANSIENT_INTERFERENCE_DETECTED -> R.string.clinical_pre_transient_interference_detected
        RuleMessageKey.PRE_FIVE_ARI_STABILIZING -> R.string.clinical_pre_five_ari_stabilizing
        RuleMessageKey.PRE_FIVE_ARI_NADIR_MONITORING -> R.string.clinical_pre_five_ari_nadir_monitoring
        RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR -> R.string.clinical_pre_five_ari_isolated_rise_above_nadir
        RuleMessageKey.PRE_FIVE_ARI_CONFIRMED_RISE_ABOVE_NADIR -> R.string.clinical_pre_five_ari_confirmed_rise_above_nadir
        RuleMessageKey.PRE_LAB_OR_ASSAY_CHANGED -> R.string.clinical_pre_lab_or_assay_changed
        RuleMessageKey.PRE_INVALID_PHYSICAL_INPUT -> R.string.clinical_pre_invalid_physical_input

        RuleMessageKey.ABS_FIRST_ELEVATION_CONFIRM_REPEAT -> R.string.clinical_abs_first_elevation_confirm_repeat
        RuleMessageKey.ABS_PERSISTENT_ELEVATION_UROLOGY_EVAL -> R.string.clinical_abs_persistent_elevation_urology_eval
        RuleMessageKey.ABS_MARKED_ELEVATION_PRIORITY_EVAL -> R.string.clinical_abs_marked_elevation_priority_eval
        RuleMessageKey.ABS_BELOW_THRESHOLD_CONTEXTUAL -> R.string.clinical_abs_below_threshold_contextual
        RuleMessageKey.ABS_GUIDELINE_DIVERGENCE_POLICY -> R.string.clinical_abs_guideline_divergence_policy

        RuleMessageKey.EVO_ABRUPT_RISE_CHECK_CONFOUNDERS -> R.string.clinical_evo_abrupt_rise_check_confounders
        RuleMessageKey.EVO_PSAV_CONTEXTUAL_TREND -> R.string.clinical_evo_psav_contextual_trend
        RuleMessageKey.EVO_PSAV_ALONE_NOT_BIOPSY_TRIGGER -> R.string.clinical_evo_psav_alone_not_biopsy_trigger
        RuleMessageKey.EVO_PSA_DROP_DOES_NOT_EXCLUDE_CANCER -> R.string.clinical_evo_psa_drop_does_not_exclude_cancer

        RuleMessageKey.FREE_RATIO_IN_GREY_ZONE -> R.string.clinical_free_ratio_in_grey_zone
        RuleMessageKey.FREE_RATIO_OUTSIDE_GREY_ZONE -> R.string.clinical_free_ratio_outside_grey_zone

        RuleMessageKey.DENS_PSAD_STRATIFICATION -> R.string.clinical_dens_psad_stratification
        RuleMessageKey.DENS_PIRADS_PSAD_MATRIX_CONTEXT -> R.string.clinical_dens_pirads_psad_matrix_context
        RuleMessageKey.DENS_MPMRI_GUIDELINE_DIVERGENCE -> R.string.clinical_dens_mpmri_guideline_divergence

        RuleMessageKey.RISK_HIGH_RISK_ANCESTRY_OR_FAMILY -> R.string.clinical_risk_high_risk_ancestry_or_family
        RuleMessageKey.RISK_VERY_HIGH_GENETIC_RISK -> R.string.clinical_risk_very_high_genetic_risk
        RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL -> R.string.clinical_risk_symptomatic_or_suspicious_dre_eval

        RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL -> R.string.clinical_freq_guideline_followup_interval
        RuleMessageKey.FREQ_BELOW_SCREENING_START_AGE -> R.string.clinical_freq_below_screening_start_age
        RuleMessageKey.FREQ_OLDER_AGE_LIFE_EXPECTANCY_CAVEAT -> R.string.clinical_freq_older_age_life_expectancy_caveat
        RuleMessageKey.FREQ_DRE_GUIDELINE_DIVERGENCE -> R.string.clinical_freq_dre_guideline_divergence

        RuleMessageKey.DATA_INSUFFICIENT_LONGITUDINAL_SERIES -> R.string.clinical_data_insufficient_longitudinal_series
        RuleMessageKey.DATA_MISSING_CONTEXTUAL_FIELDS -> R.string.clinical_data_missing_contextual_fields

        RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION -> R.string.clinical_followup_non_diagnostic_medical_discussion
    }

    @StringRes
    fun stringResFor(profile: GuidelineProfile): Int = when (profile) {
        GuidelineProfile.BR_CONJUNTAS_2026 -> R.string.guideline_br_conjuntas_2026
        GuidelineProfile.EAU_2026 -> R.string.guideline_eau_2026
        GuidelineProfile.AUA_SUO_2026 -> R.string.guideline_aua_suo_2026
        GuidelineProfile.NCCN_2026 -> R.string.guideline_nccn_2026
        GuidelineProfile.ACS_2026 -> R.string.guideline_acs_2026
        GuidelineProfile.MS_INCA_BR -> R.string.guideline_ms_inca_br
        GuidelineProfile.USPSTF_2018 -> R.string.guideline_uspstf_2018
        GuidelineProfile.UK_NSC_NICE_2026 -> R.string.guideline_uk_nsc_nice_2026
    }

    @StringRes
    fun stringResFor(severity: FindingSeverity): Int = when (severity) {
        FindingSeverity.INFO -> R.string.severity_info
        FindingSeverity.ATTENTION -> R.string.severity_attention
        FindingSeverity.PRIORITY_EVALUATION -> R.string.severity_priority_evaluation
        FindingSeverity.BLOCKED -> R.string.severity_blocked
        FindingSeverity.INSUFFICIENT_DATA -> R.string.severity_insufficient_data
        FindingSeverity.INVALID_INPUT -> R.string.severity_invalid_input
    }

    @StringRes
    fun stringResFor(unit: PsaUnit): Int = when (unit) {
        PsaUnit.NG_ML -> R.string.unit_ng_ml
        PsaUnit.UG_L -> R.string.unit_ug_l
        PsaUnit.NG_DL -> R.string.unit_ng_dl
        PsaUnit.PG_ML -> R.string.unit_pg_ml
    }

    @StringRes
    fun stringResFor(standard: CalibrationStandard): Int = when (standard) {
        CalibrationStandard.WHO_96_670 -> R.string.calibration_who_96_670
        CalibrationStandard.HYBRITECH -> R.string.calibration_hybritech
        CalibrationStandard.UNKNOWN -> R.string.calibration_unknown
    }

    @StringRes
    fun stringResFor(interference: InterferenceType): Int = when (interference) {
        InterferenceType.ACUTE_OR_RECENT_PROSTATITIS_LT_6W -> R.string.interference_prostatitis
        InterferenceType.UTI_ACTIVE_OR_LT_6W -> R.string.interference_uti
        InterferenceType.URINARY_RETENTION_OR_CATHETER_LT_6W -> R.string.interference_retention_catheter
        InterferenceType.PROSTATE_BIOPSY_OR_CYSTOSCOPY_OR_SURGERY_LT_6W -> R.string.interference_urologic_procedure
        InterferenceType.EJACULATION_LT_48H -> R.string.interference_ejaculation
        InterferenceType.VIGOROUS_CYCLING_LT_48H -> R.string.interference_cycling
        InterferenceType.PROSTATIC_MASSAGE_OR_POST_DRE_COLLECTION -> R.string.interference_post_dre
    }

    @StringRes
    fun stringResFor(medication: MedicationType): Int = when (medication) {
        MedicationType.FINASTERIDE -> R.string.medication_finasteride
        MedicationType.DUTASTERIDE -> R.string.medication_dutasteride
        MedicationType.OTHER -> R.string.medication_other
    }

    @StringRes
    fun stringResFor(dosage: FiveAriDosage): Int = when (dosage) {
        FiveAriDosage.FINASTERIDE_1MG -> R.string.dosage_finasteride_1mg
        FiveAriDosage.FINASTERIDE_5MG -> R.string.dosage_finasteride_5mg
        FiveAriDosage.DUTASTERIDE_0_5MG -> R.string.dosage_dutasteride_0_5mg
        FiveAriDosage.OTHER_5ARI -> R.string.dosage_other_5ari
    }

    @StringRes
    fun stringResFor(modality: ImagingModality): Int = when (modality) {
        ImagingModality.MRI -> R.string.imaging_mri
        ImagingModality.TRUS -> R.string.imaging_trus
        ImagingModality.ABDOMINAL_US -> R.string.imaging_abdominal_us
        ImagingModality.OTHER -> R.string.imaging_other
    }

    @StringRes
    fun stringResFor(missingField: MissingField): Int = when (missingField) {
        MissingField.LABORATORY_ID -> R.string.missing_laboratory_id
        MissingField.CALIBRATION_STANDARD -> R.string.missing_calibration_standard
        MissingField.FIVE_ARI_STATUS -> R.string.missing_five_ari_status
        MissingField.PROSTATE_VOLUME_FOR_PSAD -> R.string.missing_prostate_volume_for_psad
        MissingField.FAMILY_HISTORY_OR_ANCESTRY -> R.string.missing_family_history_or_ancestry
    }

    @StringRes
    fun stringResFor(trigger: OncologyTrigger): Int = when (trigger) {
        OncologyTrigger.PRIOR_PROSTATE_CANCER_DIAGNOSIS -> R.string.oncology_trigger_prior_diagnosis
        OncologyTrigger.ACTIVE_SURVEILLANCE -> R.string.oncology_trigger_active_surveillance
        OncologyTrigger.PRIOR_RADICAL_PROSTATECTOMY -> R.string.oncology_trigger_radical_prostatectomy
        OncologyTrigger.PRIOR_PROSTATE_RADIOTHERAPY -> R.string.oncology_trigger_radiotherapy
        OncologyTrigger.ANDROGEN_DEPRIVATION_THERAPY -> R.string.oncology_trigger_adt
    }

    /**
     * Resolve a mensagem localizada para uma `RuleMessageKey`, interpolando argumentos
     * formatados de acordo com o `Locale` ativo (PT-BR com `,` e EN com `.`).
     */
    fun resolveMessage(
        context: Context,
        key: RuleMessageKey,
        params: Map<String, String> = emptyMap(),
        locale: Locale = context.resources.configuration.locales[0] ?: Locale.getDefault(),
    ): String {
        val baseTemplate = context.getString(stringResFor(key))
        return interpolateLocalizedParams(baseTemplate, params, locale)
    }

    /**
     * Interpola placeholders `{param}` em um template de texto, formatando valores numéricos
     * decimais para o separador decimal do `Locale` ativo.
     */
    fun interpolateLocalizedParams(
        template: String,
        params: Map<String, String>,
        locale: Locale,
    ): String {
        if (params.isEmpty()) return template
        var result = template
        params.forEach { (key, rawValue) ->
            val formattedValue = formatParamValue(rawValue, locale)
            result = result.replace("{$key}", formattedValue)
        }
        return result
    }

    internal fun formatParamValue(rawValue: String, locale: Locale): String {
        val trimmed = rawValue.trim()
        val parsed = LocaleFormatters.parseLocalizedDecimal(trimmed) ?: return rawValue
        val fractionDigits = parsed.scale().coerceAtLeast(0)
        return if (fractionDigits == 0 && !trimmed.contains('.') && !trimmed.contains(',')) {
            parsed.toPlainString()
        } else {
            LocaleFormatters.formatPsaValue(
                value = parsed,
                locale = locale,
                fractionDigits = fractionDigits.coerceIn(1, 4),
            )
        }
    }

    /**
     * Retorna o nome canônico de recurso XML correspondente a uma `RuleMessageKey`
     * (útil para auditoria estática de paridade entre `values/` e `values-pt-rBR/`).
     */
    internal fun resourceNameFor(key: RuleMessageKey): String = key.key.replace('.', '_')
}
