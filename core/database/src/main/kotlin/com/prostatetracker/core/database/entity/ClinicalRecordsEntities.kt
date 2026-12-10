package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prostatetracker.core.model.InterferenceType
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Entidade 4/12 — Histórico longitudinal de medicações (`medication_record`).
 */
@Entity(
    tableName = "medication_record",
    foreignKeys = [
        ForeignKey(
            entity = PatientProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["patient_id", "start_date", "end_date", "deleted_at"], name = "idx_med_patient_dates"),
    ],
)
data class MedicationRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "patient_id")
    val patientId: String,
    @ColumnInfo(name = "medication_class")
    val medicationClass: String,
    @ColumnInfo(name = "medication_name")
    val medicationName: String,
    @ColumnInfo(name = "dosage_code")
    val dosageCode: String? = null,
    @ColumnInfo(name = "dose_mg")
    val doseMg: BigDecimal? = null,
    @ColumnInfo(name = "start_date")
    val startDate: LocalDate,
    @ColumnInfo(name = "end_date")
    val endDate: LocalDate? = null,
    @ColumnInfo(name = "status")
    val status: String = "ACTIVE",
    @ColumnInfo(name = "is_continuous_use")
    val isContinuousUse: Boolean = true,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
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
    override fun toString(): String = "MedicationRecordEntity(id=***)"
}

/**
 * Entidade 5/12 — Condições clínicas urológicas benignas (`clinical_condition`).
 */
@Entity(
    tableName = "clinical_condition",
    foreignKeys = [
        ForeignKey(
            entity = PatientProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["patient_id", "onset_date", "deleted_at"], name = "idx_condition_patient"),
    ],
)
data class ClinicalConditionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "patient_id")
    val patientId: String,
    @ColumnInfo(name = "condition_type")
    val conditionType: String,
    @ColumnInfo(name = "onset_date")
    val onsetDate: LocalDate,
    @ColumnInfo(name = "resolution_date")
    val resolutionDate: LocalDate? = null,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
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
    override fun toString(): String = "ClinicalConditionEntity(id=***)"
}

/**
 * Entidade 6/12 — Eventos de interferência pré-analítica (`pre_analytical_interference_event`).
 */
@Entity(
    tableName = "pre_analytical_interference_event",
    foreignKeys = [
        ForeignKey(
            entity = PsaExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["exam_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["exam_id", "deleted_at"], name = "idx_interference_exam"),
    ],
)
data class PreAnalyticalInterferenceEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "exam_id")
    val examId: String,
    @ColumnInfo(name = "interference_type")
    val interferenceType: InterferenceType,
    @ColumnInfo(name = "event_date")
    val eventDate: LocalDate? = null,
    @ColumnInfo(name = "resolved_date")
    val resolvedDate: LocalDate? = null,
    @ColumnInfo(name = "hours_before_collection")
    val hoursBeforeCollection: Int? = null,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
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
    override fun toString(): String = "PreAnalyticalInterferenceEntity(id=***)"
}

/**
 * Entidade 7/12 — Exames complementares urológicos (`complementary_exam`).
 * Inclui dimensões elipsoides (`length_cm`, `width_cm`, `height_cm`), `prostate_volume_cc` e `pirads_score`.
 */
@Entity(
    tableName = "complementary_exam",
    foreignKeys = [
        ForeignKey(
            entity = PatientProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["patient_id", "exam_date", "deleted_at"], name = "idx_comp_exam_patient_date"),
    ],
)
data class ComplementaryExamEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "patient_id")
    val patientId: String,
    @ColumnInfo(name = "exam_type")
    val examType: String,
    @ColumnInfo(name = "exam_date")
    val examDate: LocalDate,
    @ColumnInfo(name = "prostate_volume_cc")
    val prostateVolumeCc: BigDecimal? = null,
    @ColumnInfo(name = "length_cm")
    val lengthCm: BigDecimal? = null,
    @ColumnInfo(name = "width_cm")
    val widthCm: BigDecimal? = null,
    @ColumnInfo(name = "height_cm")
    val heightCm: BigDecimal? = null,
    @ColumnInfo(name = "volume_method")
    val volumeMethod: String? = null,
    @ColumnInfo(name = "pirads_score")
    val piradsScore: Int? = null,
    @ColumnInfo(name = "biopsy_result_category")
    val biopsyResultCategory: String? = null,
    @ColumnInfo(name = "summary_notes")
    val summaryNotes: String? = null,
    @ColumnInfo(name = "attachment_ref_id")
    val attachmentRefId: String? = null,
    @ColumnInfo(name = "attachment_sha256")
    val attachmentSha256: String? = null,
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
    override fun toString(): String = "ComplementaryExamEntity(id=***)"
}
