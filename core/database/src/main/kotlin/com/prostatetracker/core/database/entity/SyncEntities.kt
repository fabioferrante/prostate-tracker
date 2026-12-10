package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidade 10/12 — Metadados locais do motor de sincronização (`sync_metadata`).
 */
@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "key")
    val key: String = "primary",
    @ColumnInfo(name = "account_hash")
    val accountHash: String? = null,
    @ColumnInfo(name = "device_id")
    val deviceId: String,
    @ColumnInfo(name = "last_hlc")
    val lastHlc: String? = null,
    @ColumnInfo(name = "last_manifest_etag")
    val lastManifestEtag: String? = null,
    @ColumnInfo(name = "last_sync_at")
    val lastSyncAt: Long? = null,
    @ColumnInfo(name = "last_error_code")
    val lastErrorCode: String? = null,
    @ColumnInfo(name = "sync_status")
    val syncStatus: String = "DISABLED",
) {
    override fun toString(): String = "SyncMetadataEntity(key=$key, status=$syncStatus)"
}

/**
 * Entidade 11/12 — Fila local de mutações pendentes de upload (`sync_outbox`).
 */
@Entity(tableName = "sync_outbox")
data class SyncOutboxEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "entity_type")
    val entityType: String,
    @ColumnInfo(name = "entity_id")
    val entityId: String,
    @ColumnInfo(name = "operation")
    val operation: String,
    @ColumnInfo(name = "hlc_timestamp")
    val hlcTimestamp: String,
    @ColumnInfo(name = "payload_sha256")
    val payloadSha256: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "attempts")
    val attempts: Int = 0,
) {
    override fun toString(): String = "SyncOutboxEntity(id=***, entityType=$entityType, op=$operation)"
}

/**
 * Entidade 12/12 — Registro auditável de conflitos multi-dispositivo (`sync_conflict_log`).
 */
@Entity(tableName = "sync_conflict_log")
data class SyncConflictLogEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "entity_type")
    val entityType: String,
    @ColumnInfo(name = "entity_id")
    val entityId: String,
    @ColumnInfo(name = "local_payload_json")
    val localPayloadJson: String,
    @ColumnInfo(name = "remote_payload_json")
    val remotePayloadJson: String,
    @ColumnInfo(name = "conflict_reason")
    val conflictReason: String,
    @ColumnInfo(name = "resolution_status")
    val resolutionStatus: String = "PENDING_USER_REVIEW",
    @ColumnInfo(name = "detected_at")
    val detectedAt: Long,
    @ColumnInfo(name = "resolved_at")
    val resolvedAt: Long? = null,
) {
    override fun toString(): String =
        "SyncConflictLogEntity(id=***, entityType=$entityType, status=$resolutionStatus)"
}
