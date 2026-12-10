package com.prostatetracker.core.data.agenda

import com.prostatetracker.core.database.DatabaseTransactionRunner
import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventAuditEntry
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaPolicyEngine
import com.prostatetracker.core.model.agenda.AgendaStateMachine
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.model.agenda.VersionVector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface AgendaRepository {
    fun observeEvents(patientId: String): Flow<List<AgendaEvent>>
    suspend fun getEvents(patientId: String): List<AgendaEvent>
    suspend fun getEventById(eventId: String): AgendaEvent?
    fun observeAudit(eventId: String): Flow<List<AgendaEventAuditEntry>>
    suspend fun getAudit(eventId: String): List<AgendaEventAuditEntry>

    suspend fun createManualReminder(
        patientId: String,
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String? = null,
        notificationEnabled: Boolean = true,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun createPhysicianDefinedDate(
        patientId: String,
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String? = null,
        notificationEnabled: Boolean = true,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun acceptSuggestion(
        eventId: String,
        scheduledDate: LocalDate,
        notes: String? = null,
        notificationEnabled: Boolean = true,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun declineSuggestion(
        eventId: String,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun snoozeEvent(
        eventId: String,
        snoozedUntilEpochMs: Long,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun returnSnoozedToScheduled(
        eventId: String,
        actor: AgendaTransitionActor = AgendaTransitionActor.SYSTEM_CLOCK,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun rescheduleEvent(
        eventId: String,
        newScheduledDate: LocalDate,
        notes: String? = null,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun completeManual(
        eventId: String,
        outcome: AgendaCompletionOutcome = AgendaCompletionOutcome.COMPLETED_MANUAL,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun confirmExamLinkAndComplete(
        eventId: String,
        exam: PsaExam,
        examDeletedAtEpochMs: Long? = null,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun cancelEvent(
        eventId: String,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun acknowledgeGuidelineReview(
        eventId: String,
        deviceId: String = "",
    ): AgendaEvent

    suspend fun findEligiblePsaEventsForExamConfirmation(
        patientId: String,
        exam: PsaExam,
        examDeletedAtEpochMs: Long? = null,
    ): List<AgendaEvent>

    suspend fun deleteAllAgendaData()
}

@Singleton
class DefaultAgendaRepository @Inject constructor(
    private val agendaDao: AgendaDao,
    private val transactionRunner: DatabaseTransactionRunner,
    private val clock: Clock = Clock.systemUTC(),
) : AgendaRepository {

    override fun observeEvents(patientId: String): Flow<List<AgendaEvent>> =
        agendaDao.observeByPatient(patientId).map { list -> list.map { it.toDomain() } }

    override suspend fun getEvents(patientId: String): List<AgendaEvent> =
        agendaDao.getByPatient(patientId).map { it.toDomain() }

    override suspend fun getEventById(eventId: String): AgendaEvent? =
        agendaDao.getById(eventId)?.toDomain()

    override fun observeAudit(eventId: String): Flow<List<AgendaEventAuditEntry>> =
        agendaDao.observeAuditByEvent(eventId).map { list -> list.map { it.toDomain() } }

    override suspend fun getAudit(eventId: String): List<AgendaEventAuditEntry> =
        agendaDao.getAuditByEvent(eventId).map { it.toDomain() }

    override suspend fun createManualReminder(
        patientId: String,
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String?,
        notificationEnabled: Boolean,
        deviceId: String,
    ): AgendaEvent = createUserEvent(
        patientId = patientId,
        origin = AgendaEventOrigin.MANUAL_REMINDER,
        category = category,
        scheduledDate = scheduledDate,
        title = title,
        notes = notes,
        notificationEnabled = notificationEnabled,
        deviceId = deviceId,
    )

    override suspend fun createPhysicianDefinedDate(
        patientId: String,
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String?,
        notificationEnabled: Boolean,
        deviceId: String,
    ): AgendaEvent = createUserEvent(
        patientId = patientId,
        origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
        category = category,
        scheduledDate = scheduledDate,
        title = title,
        notes = notes,
        notificationEnabled = notificationEnabled,
        deviceId = deviceId,
    )

    private suspend fun createUserEvent(
        patientId: String,
        origin: AgendaEventOrigin,
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String?,
        notificationEnabled: Boolean,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        AgendaStateMachine.requireTransition(null, AgendaEventStatus.SCHEDULED)
        val nowMs = clock.millis()
        val eventId = UuidV7Generator.generate(nowMs)
        val event = AgendaEvent(
            id = eventId,
            patientId = patientId,
            origin = origin,
            category = category,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = scheduledDate,
            title = title?.trim()?.takeIf { it.isNotEmpty() },
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
            statusChangeReason = AgendaStatusReason.CREATED_BY_USER,
            notificationEnabled = notificationEnabled,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            revision = 1L,
            originDeviceId = deviceId,
            versionVector = VersionVector.EMPTY.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = eventId,
            fromStatus = null,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.CREATED_BY_USER,
            actor = AgendaTransitionActor.USER,
            newScheduledDate = scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(event.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        event
    }

    override suspend fun acceptSuggestion(
        eventId: String,
        scheduledDate: LocalDate,
        notes: String?,
        notificationEnabled: Boolean,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        require(current.status == AgendaEventStatus.PENDING_REVIEW) {
            "Only PENDING_REVIEW suggestions can be accepted, current=${current.status}"
        }
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.SCHEDULED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = scheduledDate,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() } ?: current.notes,
            notificationEnabled = notificationEnabled,
            statusChangeReason = AgendaStatusReason.USER_ACCEPTED_SUGGESTION,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.USER_ACCEPTED_SUGGESTION,
            actor = AgendaTransitionActor.USER,
            previousScheduledDate = current.scheduledDate,
            newScheduledDate = scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun declineSuggestion(
        eventId: String,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        require(current.status == AgendaEventStatus.PENDING_REVIEW) {
            "Only PENDING_REVIEW suggestions can be declined, current=${current.status}"
        }
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.DECLINED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.DECLINED,
            scheduledDate = null,
            snoozedUntilEpochMs = null,
            statusChangeReason = AgendaStatusReason.USER_DECLINED_SUGGESTION,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.DECLINED,
            reason = AgendaStatusReason.USER_DECLINED_SUGGESTION,
            actor = AgendaTransitionActor.USER,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun snoozeEvent(
        eventId: String,
        snoozedUntilEpochMs: Long,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.SNOOZED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.SNOOZED,
            snoozedUntilEpochMs = snoozedUntilEpochMs,
            statusChangeReason = AgendaStatusReason.USER_SNOOZED,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.SNOOZED,
            reason = AgendaStatusReason.USER_SNOOZED,
            actor = AgendaTransitionActor.USER,
            previousScheduledDate = current.scheduledDate,
            newScheduledDate = current.scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun returnSnoozedToScheduled(
        eventId: String,
        actor: AgendaTransitionActor,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        require(current.status == AgendaEventStatus.SNOOZED) {
            "Only SNOOZED events can return to SCHEDULED, current=${current.status}"
        }
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.SCHEDULED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.SCHEDULED,
            snoozedUntilEpochMs = null,
            statusChangeReason = AgendaStatusReason.SNOOZE_ELAPSED_RETURN_SCHEDULED,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.SNOOZE_ELAPSED_RETURN_SCHEDULED,
            actor = actor,
            previousScheduledDate = current.scheduledDate,
            newScheduledDate = current.scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun rescheduleEvent(
        eventId: String,
        newScheduledDate: LocalDate,
        notes: String?,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        require(current.status == AgendaEventStatus.SCHEDULED || current.status == AgendaEventStatus.SNOOZED) {
            "Only SCHEDULED or SNOOZED events can be rescheduled, current=${current.status}"
        }
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.SCHEDULED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = newScheduledDate,
            snoozedUntilEpochMs = null,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() } ?: current.notes,
            statusChangeReason = AgendaStatusReason.USER_RESCHEDULED,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.USER_RESCHEDULED,
            actor = AgendaTransitionActor.USER,
            previousScheduledDate = current.scheduledDate,
            newScheduledDate = newScheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun completeManual(
        eventId: String,
        outcome: AgendaCompletionOutcome,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        require(outcome != AgendaCompletionOutcome.COMPLETED_EXAM_LINKED) {
            "Use confirmExamLinkAndComplete() for COMPLETED_EXAM_LINKED"
        }
        val current = requireExistingActiveEvent(eventId)
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.COMPLETED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.COMPLETED,
            snoozedUntilEpochMs = null,
            completedAtEpochMs = nowMs,
            completionOutcome = outcome,
            statusChangeReason = AgendaStatusReason.USER_COMPLETED_MANUAL,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.COMPLETED,
            reason = AgendaStatusReason.USER_COMPLETED_MANUAL,
            actor = AgendaTransitionActor.USER,
            previousScheduledDate = current.scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun confirmExamLinkAndComplete(
        eventId: String,
        exam: PsaExam,
        examDeletedAtEpochMs: Long?,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        val allPatientEvents = agendaDao.getByPatient(current.patientId).map { it.toDomain() }
        AgendaPolicyEngine.validateExamLinkAssociation(
            event = current,
            exam = exam,
            allEvents = allPatientEvents,
            examDeletedAtEpochMs = examDeletedAtEpochMs,
        ).getOrThrow()

        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.COMPLETED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.COMPLETED,
            snoozedUntilEpochMs = null,
            completedAtEpochMs = nowMs,
            completionOutcome = AgendaCompletionOutcome.COMPLETED_EXAM_LINKED,
            linkedExamId = exam.id,
            statusChangeReason = AgendaStatusReason.USER_CONFIRMED_EXAM_LINK,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.COMPLETED,
            reason = AgendaStatusReason.USER_CONFIRMED_EXAM_LINK,
            actor = AgendaTransitionActor.USER,
            relatedExamId = exam.id,
            previousScheduledDate = current.scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun cancelEvent(
        eventId: String,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        AgendaStateMachine.requireTransition(current.status, AgendaEventStatus.CANCELLED)
        val nowMs = clock.millis()
        val updated = current.copy(
            status = AgendaEventStatus.CANCELLED,
            snoozedUntilEpochMs = null,
            statusChangeReason = AgendaStatusReason.USER_CANCELLED,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = AgendaEventStatus.CANCELLED,
            reason = AgendaStatusReason.USER_CANCELLED,
            actor = AgendaTransitionActor.USER,
            previousScheduledDate = current.scheduledDate,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun acknowledgeGuidelineReview(
        eventId: String,
        deviceId: String,
    ): AgendaEvent = transactionRunner.runInTransaction {
        requireValidDeviceId(deviceId)
        val current = requireExistingActiveEvent(eventId)
        require(current.status == AgendaEventStatus.SCHEDULED || current.status == AgendaEventStatus.SNOOZED) {
            "Only SCHEDULED or SNOOZED events can acknowledge guideline review, current=${current.status}"
        }
        val nowMs = clock.millis()
        val updated = current.copy(
            guidelineReviewAcknowledgedAtEpochMs = nowMs,
            statusChangeReason = AgendaStatusReason.USER_ACKNOWLEDGED_GUIDELINE_REVIEW,
            updatedAtEpochMs = nowMs,
            revision = current.revision + 1L,
            originDeviceId = deviceId,
            versionVector = current.versionVector.increment(deviceId),
        )
        val audit = AgendaEventAuditEntry(
            id = UuidV7Generator.generate(nowMs),
            eventId = current.id,
            fromStatus = current.status,
            toStatus = current.status,
            reason = AgendaStatusReason.USER_ACKNOWLEDGED_GUIDELINE_REVIEW,
            actor = AgendaTransitionActor.USER,
            occurredAtEpochMs = nowMs,
        )
        agendaDao.upsertEvent(updated.toEntity())
        agendaDao.appendAudit(audit.toEntity())
        updated
    }

    override suspend fun findEligiblePsaEventsForExamConfirmation(
        patientId: String,
        exam: PsaExam,
        examDeletedAtEpochMs: Long?,
    ): List<AgendaEvent> {
        val existing = agendaDao.getByPatient(patientId).map { it.toDomain() }
        return AgendaPolicyEngine.findEligibleScheduledPsaEventsForExamConfirmation(
            exam = exam,
            existingEvents = existing,
            examDeletedAtEpochMs = examDeletedAtEpochMs,
        )
    }

    override suspend fun deleteAllAgendaData() {
        agendaDao.deleteAllAgendaData()
    }

    private fun requireValidDeviceId(deviceId: String) {
        require(deviceId.isNotBlank()) {
            "Valid localInstallationDeviceId is required for causal agenda mutation"
        }
    }

    private suspend fun requireExistingActiveEvent(eventId: String): AgendaEvent {
        val entity = agendaDao.getById(eventId)
            ?: throw NoSuchElementException("AgendaEvent not found: $eventId")
        val domain = entity.toDomain()
        require(domain.deletedAtEpochMs == null) { "AgendaEvent is soft-deleted: $eventId" }
        return domain
    }
}
