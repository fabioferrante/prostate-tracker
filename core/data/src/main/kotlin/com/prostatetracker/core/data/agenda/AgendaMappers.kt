package com.prostatetracker.core.data.agenda

import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventAuditEntry
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.model.agenda.VersionVector
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val agendaMapperJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun AgendaEventEntity.toDomain(): AgendaEvent = AgendaEvent(
    id = id,
    patientId = patientId,
    origin = AgendaEventOrigin.valueOf(origin),
    category = AgendaEventCategory.valueOf(category),
    status = AgendaEventStatus.valueOf(status),
    clinicalPriority = clinicalPriority?.let { runCatching { TemporalPriority.valueOf(it) }.getOrNull() },
    clinicalWindowMinDate = clinicalWindowMinDate,
    clinicalWindowMaxDate = clinicalWindowMaxDate,
    clinicalWindowMinAmount = clinicalWindowMinAmount,
    clinicalWindowMaxAmount = clinicalWindowMaxAmount,
    clinicalWindowUnit = clinicalWindowUnit?.let { runCatching { TemporalUnit.valueOf(it) }.getOrNull() },
    clinicalAnchorType = clinicalAnchorType?.let { runCatching { TemporalAnchorType.valueOf(it) }.getOrNull() },
    clinicalAnchorDate = clinicalAnchorDate,
    scheduledDate = scheduledDate,
    snoozedUntilEpochMs = snoozedUntilEpochMs,
    completedAtEpochMs = completedAtEpochMs,
    completionOutcome = completionOutcome?.let { runCatching { AgendaCompletionOutcome.valueOf(it) }.getOrNull() },
    sourceRuleId = sourceRuleId,
    guidelineProfile = guidelineProfile?.let { runCatching { GuidelineProfile.valueOf(it) }.getOrNull() },
    guidelineVersion = guidelineVersion,
    ruleCatalogVersion = ruleCatalogVersion,
    evaluationSnapshotId = evaluationSnapshotId,
    evaluationDate = evaluationDate,
    justificationKey = justificationKey?.let { runCatching { RuleMessageKey.valueOf(it) }.getOrNull() },
    conditionsSummary = decodeStringList(conditionsSummaryJson),
    referenceIds = decodeStringList(referenceIdsJson),
    suggestionFingerprintSha256 = suggestionFingerprintSha256,
    guidelineReviewAcknowledgedAtEpochMs = guidelineReviewAcknowledgedAtEpochMs,
    title = title,
    notes = notes,
    linkedExamId = linkedExamId,
    supersededBySnapshotId = supersededBySnapshotId,
    supersededByEventId = supersededByEventId,
    statusChangeReason = statusChangeReason?.let { runCatching { AgendaStatusReason.valueOf(it) }.getOrNull() },
    notificationEnabled = notificationEnabled,
    createdAtEpochMs = createdAt,
    updatedAtEpochMs = updatedAt,
    deletedAtEpochMs = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
    versionVector = VersionVector.fromJson(versionVectorJson),
)

fun AgendaEvent.toEntity(): AgendaEventEntity = AgendaEventEntity(
    id = id,
    patientId = patientId,
    origin = origin.name,
    category = category.name,
    status = status.name,
    clinicalPriority = clinicalPriority?.name,
    clinicalWindowMinDate = clinicalWindowMinDate,
    clinicalWindowMaxDate = clinicalWindowMaxDate,
    clinicalWindowMinAmount = clinicalWindowMinAmount,
    clinicalWindowMaxAmount = clinicalWindowMaxAmount,
    clinicalWindowUnit = clinicalWindowUnit?.name,
    clinicalAnchorType = clinicalAnchorType?.name,
    clinicalAnchorDate = clinicalAnchorDate,
    scheduledDate = scheduledDate,
    snoozedUntilEpochMs = snoozedUntilEpochMs,
    completedAtEpochMs = completedAtEpochMs,
    completionOutcome = completionOutcome?.name,
    sourceRuleId = sourceRuleId,
    guidelineProfile = guidelineProfile?.name,
    guidelineVersion = guidelineVersion,
    ruleCatalogVersion = ruleCatalogVersion,
    evaluationSnapshotId = evaluationSnapshotId,
    evaluationDate = evaluationDate,
    justificationKey = justificationKey?.name,
    conditionsSummaryJson = agendaMapperJson.encodeToString(conditionsSummary),
    referenceIdsJson = agendaMapperJson.encodeToString(referenceIds),
    suggestionFingerprintSha256 = suggestionFingerprintSha256,
    guidelineReviewAcknowledgedAtEpochMs = guidelineReviewAcknowledgedAtEpochMs,
    title = title,
    notes = notes,
    linkedExamId = linkedExamId,
    supersededBySnapshotId = supersededBySnapshotId,
    supersededByEventId = supersededByEventId,
    statusChangeReason = statusChangeReason?.name,
    notificationEnabled = notificationEnabled,
    createdAt = createdAtEpochMs,
    updatedAt = updatedAtEpochMs,
    deletedAt = deletedAtEpochMs,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
    versionVectorJson = versionVector.toCanonicalJson(),
)

fun AgendaEventAuditEntity.toDomain(): AgendaEventAuditEntry = AgendaEventAuditEntry(
    id = id,
    eventId = eventId,
    fromStatus = fromStatus?.let { AgendaEventStatus.valueOf(it) },
    toStatus = AgendaEventStatus.valueOf(toStatus),
    reason = AgendaStatusReason.valueOf(reason),
    actor = AgendaTransitionActor.valueOf(actor),
    relatedSnapshotId = relatedSnapshotId,
    relatedExamId = relatedExamId,
    previousScheduledDate = previousScheduledDate,
    newScheduledDate = newScheduledDate,
    occurredAtEpochMs = occurredAtMs,
)

fun AgendaEventAuditEntry.toEntity(): AgendaEventAuditEntity = AgendaEventAuditEntity(
    id = id,
    eventId = eventId,
    fromStatus = fromStatus?.name,
    toStatus = toStatus.name,
    reason = reason.name,
    actor = actor.name,
    relatedSnapshotId = relatedSnapshotId,
    relatedExamId = relatedExamId,
    previousScheduledDate = previousScheduledDate,
    newScheduledDate = newScheduledDate,
    occurredAtMs = occurredAtEpochMs,
)

private fun decodeStringList(jsonText: String): List<String> =
    runCatching { agendaMapperJson.decodeFromString<List<String>>(jsonText) }.getOrDefault(emptyList())
