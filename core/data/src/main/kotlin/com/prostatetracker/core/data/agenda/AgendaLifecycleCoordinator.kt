package com.prostatetracker.core.data.agenda

import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.database.DatabaseTransactionRunner
import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.agenda.AgendaPolicyEngine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordenador transacional do ciclo de vida da Agenda (`03-arquitetura-e-integracao.md` §2).
 *
 * - Serializa reconciliações concorrentes sob `Mutex`.
 * - Executa todas as atualizações de `agenda_event` + inserções append-only em `agenda_event_audit`
 *   dentro de uma única transação Room (`DatabaseTransactionRunner`).
 * - Delega 100% da decisão pura ao `AgendaPolicyEngine` em `:core:model`.
 */
@Singleton
class AgendaLifecycleCoordinator @Inject constructor(
    private val agendaDao: AgendaDao,
    private val preferencesRepository: PreferencesRepository,
    private val transactionRunner: DatabaseTransactionRunner,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val reconcileMutex = Mutex()

    suspend fun reconcileWithSnapshot(
        patientId: String,
        snapshot: ClinicalInterpretationSnapshot,
        deviceId: String = "",
        today: LocalDate = LocalDate.now(clock),
    ): AgendaReconciliationOutcome = reconcileMutex.withLock {
        val guidance = snapshot.temporalGuidance ?: return@withLock AgendaReconciliationOutcome()
        val effectiveDeviceId = deviceId.ifBlank { preferencesRepository.requireValidLocalDeviceId() }
        val prefs = preferencesRepository.currentPreferences()
        val nowMs = clock.millis()

        transactionRunner.runInTransaction {
            val existingEvents = agendaDao.getByPatient(patientId).map { it.toDomain() }
            val plan = AgendaPolicyEngine.reconcile(
                patientId = patientId,
                snapshotReferenceDate = snapshot.referenceDate,
                guidance = guidance,
                existingEvents = existingEvents,
                clinicalSuggestionsEnabled = prefs.agendaClinicalSuggestionsEnabled,
                today = today,
                nowEpochMs = nowMs,
                deviceId = effectiveDeviceId,
                newIdProvider = { UuidV7Generator.generate(nowMs) },
            )

            if (plan.updatedEvents.isNotEmpty()) {
                agendaDao.upsertEvents(plan.updatedEvents.map { it.toEntity() })
            }
            if (plan.createdEvents.isNotEmpty()) {
                agendaDao.upsertEvents(plan.createdEvents.map { it.toEntity() })
            }
            if (plan.auditEntries.isNotEmpty()) {
                agendaDao.appendAudits(plan.auditEntries.map { it.toEntity() })
            }

            AgendaReconciliationOutcome(
                updatedEventIds = plan.updatedEvents.mapTo(linkedSetOf()) { it.id },
                createdEventIds = plan.createdEvents.mapTo(linkedSetOf()) { it.id },
                cancelledEventIds = plan.cancelledEventIds,
            )
        }
    }
}
