package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.PsaUnit
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Entidade 3/12 — Exame laboratorial de PSA observado (`psa_exam`).
 * - `psa_total_original` é nullable quando `is_undetectable = 1`.
 * - Todos os valores decimais são persistidos como `TEXT` via `BigDecimal` TypeConverter.
 */
@Entity(
    tableName = "psa_exam",
    foreignKeys = [
        ForeignKey(
            entity = PatientProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = LaboratoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["laboratory_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["patient_id", "collection_date", "deleted_at"], name = "idx_psa_exam_patient_date"),
        Index(value = ["laboratory_id"], name = "idx_psa_exam_lab"),
    ],
)
data class PsaExamEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "patient_id")
    val patientId: String,
    @ColumnInfo(name = "laboratory_id")
    val laboratoryId: String? = null,
    @ColumnInfo(name = "collection_date")
    val collectionDate: LocalDate,
    @ColumnInfo(name = "original_unit")
    val originalUnit: PsaUnit = PsaUnit.NG_ML,
    @ColumnInfo(name = "is_undetectable")
    val isUndetectable: Boolean = false,
    @ColumnInfo(name = "detection_limit_ng_ml")
    val detectionLimitNgMl: BigDecimal? = null,
    @ColumnInfo(name = "psa_total_original")
    val psaTotalOriginal: BigDecimal? = null,
    @ColumnInfo(name = "psa_total_ng_ml")
    val psaTotalNgMl: BigDecimal? = null,
    @ColumnInfo(name = "psa_free_original")
    val psaFreeOriginal: BigDecimal? = null,
    @ColumnInfo(name = "psa_free_ng_ml")
    val psaFreeNgMl: BigDecimal? = null,
    @ColumnInfo(name = "psa_free_unit")
    val psaFreeUnit: PsaUnit? = null,
    @ColumnInfo(name = "assay_method_snapshot")
    val assayMethodSnapshot: String = "UNKNOWN",
    @ColumnInfo(name = "calibration_standard")
    val calibrationStandard: CalibrationStandard = CalibrationStandard.UNKNOWN,
    @ColumnInfo(name = "lab_ref_range_min_ng_ml")
    val labRefRangeMinNgMl: BigDecimal? = null,
    @ColumnInfo(name = "lab_ref_range_max_ng_ml")
    val labRefRangeMaxNgMl: BigDecimal? = null,
    @ColumnInfo(name = "lab_protocol_code")
    val labProtocolCode: String? = null,
    @ColumnInfo(name = "clinical_event_tag")
    val clinicalEventTag: String? = null,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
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
    override fun toString(): String = "PsaExamEntity(id=***)"
}
