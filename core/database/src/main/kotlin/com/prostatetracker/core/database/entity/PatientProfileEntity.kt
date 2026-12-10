package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.prostatetracker.core.model.GuidelineProfile
import java.time.LocalDate

/**
 * Entidade 1/12 — Perfil clínico do paciente (`patient_profile`).
 * Inclui `guideline_profile`, fatores de risco, sintomas e TODAS as 5 flags oncológicas obrigatórias (`RULE-GATE-001`).
 */
@Entity(tableName = "patient_profile")
data class PatientProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "display_name")
    val displayName: String? = null,
    @ColumnInfo(name = "birth_date")
    val birthDate: LocalDate,
    @ColumnInfo(name = "guideline_profile")
    val guidelineProfile: GuidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
    @ColumnInfo(name = "family_history_first_degree")
    val familyHistoryFirstDegree: String = "NONE",
    @ColumnInfo(name = "family_history_min_age_at_dx")
    val familyHistoryMinAgeAtDx: Int? = null,
    @ColumnInfo(name = "hereditary_mutations_json")
    val hereditaryMutationsJson: String = "[]",
    @ColumnInfo(name = "high_polygenic_risk_score")
    val highPolygenicRiskScore: Boolean? = null,
    @ColumnInfo(name = "ancestry_risk_factor")
    val ancestryRiskFactor: String = "NOT_DECLARED",
    @ColumnInfo(name = "has_luts")
    val hasLuts: Boolean? = null,
    @ColumnInfo(name = "has_visible_hematuria")
    val hasVisibleHematuria: Boolean? = null,
    @ColumnInfo(name = "has_suspicious_dre")
    val hasSuspiciousDre: Boolean? = null,
    @ColumnInfo(name = "has_prior_negative_biopsy")
    val hasPriorNegativeBiopsy: Boolean = false,
    @ColumnInfo(name = "uses_5_ari_status")
    val uses5AriStatus: Boolean? = null,
    // 5 flags oncológicas críticas (RULE-GATE-001 — Fail-Safe true vence false no sync)
    @ColumnInfo(name = "has_prior_prostate_cancer_diagnosis")
    val hasPriorProstateCancerDiagnosis: Boolean = false,
    @ColumnInfo(name = "on_active_surveillance")
    val onActiveSurveillance: Boolean = false,
    @ColumnInfo(name = "has_prior_radical_prostatectomy")
    val hasPriorRadicalProstatectomy: Boolean = false,
    @ColumnInfo(name = "has_prior_prostate_radiotherapy")
    val hasPriorProstateRadiotherapy: Boolean = false,
    @ColumnInfo(name = "on_androgen_deprivation_therapy")
    val onAndrogenDeprivationTherapy: Boolean = false,
    @ColumnInfo(name = "prior_cancer_diagnosis_date")
    val priorCancerDiagnosisDate: LocalDate? = null,
    @ColumnInfo(name = "lgpd_consent_version")
    val lgpdConsentVersion: String = "1.0.0",
    @ColumnInfo(name = "lgpd_consent_accepted_at")
    val lgpdConsentAcceptedAt: Long = 0L,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
    @ColumnInfo(name = "revision")
    val revision: Long = 1L,
    @ColumnInfo(name = "hlc_timestamp")
    val hlcTimestamp: String = "",
    @ColumnInfo(name = "origin_device_id")
    val originDeviceId: String = "",
) {
    override fun toString(): String = "PatientProfileEntity(id=***)"
}
