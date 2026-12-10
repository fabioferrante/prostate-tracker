package com.prostatetracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * Entidade 13/15 — Evento persistido da Agenda (`agenda_event`, migração v2 -> v3).
 * `toString()` é redactado para impedir exposição acidental de PHI/notas em logs.
 */
@Entity(
    tableName = "agenda_event",
    foreignKeys = [
        ForeignKey(
            entity = PatientProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            value = ["patient_id", "status", "scheduled_date", "deleted_at"],
            name = "idx_agenda_event_patient_status_date",
        ),
        Index(
            value = ["patient_id", "suggestion_fingerprint_sha256"],
            name = "idx_agenda_event_patient_fingerprint",
        ),
    ],
)
data class AgendaEventEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "patient_id")
    val patientId: String,
    @ColumnInfo(name = "origin")
    val origin: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "clinical_priority")
    val clinicalPriority: String? = null,
    @ColumnInfo(name = "clinical_window_min_date")
    val clinicalWindowMinDate: LocalDate? = null,
    @ColumnInfo(name = "clinical_window_max_date")
    val clinicalWindowMaxDate: LocalDate? = null,
    @ColumnInfo(name = "clinical_window_min_amount")
    val clinicalWindowMinAmount: Int? = null,
    @ColumnInfo(name = "clinical_window_max_amount")
    val clinicalWindowMaxAmount: Int? = null,
    @ColumnInfo(name = "clinical_window_unit")
    val clinicalWindowUnit: String? = null,
    @ColumnInfo(name = "clinical_anchor_type")
    val clinicalAnchorType: String? = null,
    @ColumnInfo(name = "clinical_anchor_date")
    val clinicalAnchorDate: LocalDate? = null,
    @ColumnInfo(name = "scheduled_date")
    val scheduledDate: LocalDate? = null,
    @ColumnInfo(name = "snoozed_until_ms")
    val snoozedUntilEpochMs: Long? = null,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtEpochMs: Long? = null,
    @ColumnInfo(name = "completion_outcome")
    val completionOutcome: String? = null,
    @ColumnInfo(name = "source_rule_id")
    val sourceRuleId: String? = null,
    @ColumnInfo(name = "guideline_profile")
    val guidelineProfile: String? = null,
    @ColumnInfo(name = "guideline_version")
    val guidelineVersion: String? = null,
    @ColumnInfo(name = "rule_catalog_version")
    val ruleCatalogVersion: String? = null,
    @ColumnInfo(name = "evaluation_snapshot_id")
    val evaluationSnapshotId: String? = null,
    @ColumnInfo(name = "evaluation_date")
    val evaluationDate: LocalDate? = null,
    @ColumnInfo(name = "justification_key")
    val justificationKey: String? = null,
    @ColumnInfo(name = "conditions_summary_json")
    val conditionsSummaryJson: String = "[]",
    @ColumnInfo(name = "reference_ids_json")
    val referenceIdsJson: String = "[]",
    @ColumnInfo(name = "suggestion_fingerprint_sha256")
    val suggestionFingerprintSha256: String? = null,
    @ColumnInfo(name = "guideline_review_acknowledged_at_epoch_ms")
    val guidelineReviewAcknowledgedAtEpochMs: Long? = null,
    @ColumnInfo(name = "title")
    val title: String? = null,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    @ColumnInfo(name = "linked_exam_id")
    val linkedExamId: String? = null,
    @ColumnInfo(name = "superseded_by_snapshot_id")
    val supersededBySnapshotId: String? = null,
    @ColumnInfo(name = "superseded_by_event_id")
    val supersededByEventId: String? = null,
    @ColumnInfo(name = "status_change_reason")
    val statusChangeReason: String? = null,
    @ColumnInfo(name = "notification_enabled")
    val notificationEnabled: Boolean = true,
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
    @ColumnInfo(name = "version_vector_json", defaultValue = "'{}'")
    val versionVectorJson: String = "{}",
) {
    override fun toString(): String =
        "AgendaEventEntity(id=***, origin=$origin, status=$status, rev=$revision)"
}

/**
 * Entidade 14/15 — Log append-only de transições da Agenda (`agenda_event_audit`).
 */
@Entity(
    tableName = "agenda_event_audit",
    foreignKeys = [
        ForeignKey(
            entity = AgendaEventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            value = ["event_id", "occurred_at_ms"],
            name = "idx_agenda_event_audit_event_time",
        ),
    ],
)
data class AgendaEventAuditEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "event_id")
    val eventId: String,
    @ColumnInfo(name = "from_status")
    val fromStatus: String? = null,
    @ColumnInfo(name = "to_status")
    val toStatus: String,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "actor")
    val actor: String,
    @ColumnInfo(name = "related_snapshot_id")
    val relatedSnapshotId: String? = null,
    @ColumnInfo(name = "related_exam_id")
    val relatedExamId: String? = null,
    @ColumnInfo(name = "previous_scheduled_date")
    val previousScheduledDate: LocalDate? = null,
    @ColumnInfo(name = "new_scheduled_date")
    val newScheduledDate: LocalDate? = null,
    @ColumnInfo(name = "occurred_at_ms")
    val occurredAtMs: Long,
) {
    override fun toString(): String =
        "AgendaEventAuditEntity(id=***, from=$fromStatus, to=$toStatus, reason=$reason)"
}

/**
 * Entidade 15/15 — Controle estritamente local (NÃO sincronizado) de despacho de notificações
 * para impedir disparos duplicados após reboot/sync (`agenda_local_dispatch`).
 */
@Entity(tableName = "agenda_local_dispatch")
data class AgendaLocalDispatchEntity(
    @PrimaryKey
    @ColumnInfo(name = "event_id")
    val eventId: String,
    @ColumnInfo(name = "last_notified_trigger_key")
    val lastNotifiedTriggerKey: String? = null,
    @ColumnInfo(name = "last_notified_at_ms")
    val lastNotifiedAtMs: Long? = null,
) {
    override fun toString(): String =
        "AgendaLocalDispatchEntity(eventId=***, hasTriggerKey=${lastNotifiedTriggerKey != null})"
}
