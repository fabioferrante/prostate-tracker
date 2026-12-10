package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import java.time.LocalDate

/**
 * Entidade 8/12 — Snapshot imutável (append-only) do catálogo de diretrizes (`rule_catalog_snapshot`).
 */
@Entity(tableName = "rule_catalog_snapshot")
data class RuleCatalogSnapshotEntity(
    @PrimaryKey
    @ColumnInfo(name = "catalog_version_id")
    val catalogVersionId: String,
    @ColumnInfo(name = "engine_version")
    val engineVersion: String,
    @ColumnInfo(name = "effective_date")
    val effectiveDate: LocalDate,
    @ColumnInfo(name = "guideline_sources_json")
    val guidelineSourcesJson: String,
    @ColumnInfo(name = "ruleset_sha256")
    val rulesetSha256: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
) {
    override fun toString(): String = "RuleCatalogSnapshotEntity(catalogVersionId=$catalogVersionId)"
}

/**
 * Entidade 9/12 — Snapshot imutável (append-only) de interpretação clínica (`clinical_interpretation_snapshot`).
 * Nunca sofre UPDATE nas colunas clínicas; uma nova avaliação insere uma nova linha e marca
 * `is_latest_for_trigger = true`.
 */
@Entity(
    tableName = "clinical_interpretation_snapshot",
    foreignKeys = [
        ForeignKey(
            entity = PatientProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = PsaExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["trigger_exam_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = RuleCatalogSnapshotEntity::class,
            parentColumns = ["catalog_version_id"],
            childColumns = ["rule_catalog_version_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["patient_id", "is_latest_for_trigger", "evaluated_at"], name = "idx_interp_patient_latest"),
        Index(value = ["trigger_exam_id", "is_latest_for_trigger"], name = "idx_interp_trigger"),
        Index(value = ["rule_catalog_version_id"], name = "idx_interp_catalog"),
    ],
)
data class ClinicalInterpretationSnapshotEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "patient_id")
    val patientId: String,
    @ColumnInfo(name = "trigger_exam_id")
    val triggerExamId: String? = null,
    @ColumnInfo(name = "rule_catalog_version_id")
    val ruleCatalogVersionId: String,
    @ColumnInfo(name = "guideline_profile")
    val guidelineProfile: GuidelineProfile,
    @ColumnInfo(name = "engine_version")
    val engineVersion: String,
    @ColumnInfo(name = "evaluated_at")
    val evaluatedAt: Long,
    @ColumnInfo(name = "reference_date")
    val referenceDate: LocalDate,
    @ColumnInfo(name = "engine_status")
    val engineStatus: EngineStatus,
    @ColumnInfo(name = "observed_inputs_json")
    val observedInputsJson: String,
    @ColumnInfo(name = "calculated_indicators_json")
    val calculatedIndicatorsJson: String,
    @ColumnInfo(name = "findings_json")
    val findingsJson: String,
    @ColumnInfo(name = "recommendations_json")
    val recommendationsJson: String,
    @ColumnInfo(name = "missing_data_codes_json")
    val missingDataCodesJson: String,
    @ColumnInfo(name = "detected_interferences_json")
    val detectedInterferencesJson: String,
    @ColumnInfo(name = "guideline_divergences_json")
    val guidelineDivergencesJson: String = "[]",
    @ColumnInfo(name = "snapshot_hash_sha256")
    val snapshotHashSha256: String,
    @ColumnInfo(name = "input_digest_sha256")
    val inputDigestSha256: String,
    @ColumnInfo(name = "is_latest_for_trigger")
    val isLatestForTrigger: Boolean = true,
) {
    override fun toString(): String =
        "ClinicalInterpretationSnapshotEntity(id=***, status=$engineStatus, guideline=$guidelineProfile)"
}
