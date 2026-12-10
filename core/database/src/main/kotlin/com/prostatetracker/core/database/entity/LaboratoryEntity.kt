package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prostatetracker.core.model.CalibrationStandard

/**
 * Entidade 2/12 — Catálogo local de laboratórios (`laboratory`).
 */
@Entity(
    tableName = "laboratory",
    indices = [
        Index(value = ["normalized_name"], name = "idx_lab_normalized_name"),
    ],
)
data class LaboratoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    @ColumnInfo(name = "default_assay_method")
    val defaultAssayMethod: String = "UNKNOWN",
    @ColumnInfo(name = "calibration_standard")
    val calibrationStandard: CalibrationStandard = CalibrationStandard.UNKNOWN,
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
    override fun toString(): String = "LaboratoryEntity(id=***)"
}
