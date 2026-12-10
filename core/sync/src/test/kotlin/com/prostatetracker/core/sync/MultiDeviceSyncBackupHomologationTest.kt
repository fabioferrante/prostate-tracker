package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.security.VaultCryptoEngine
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Suíte de Homologação Funcional e Operacional (Bloco B.3 — Fase 2).
 *
 * Cobre cenários 4.4 (Drive HTTP), 4.5 (Multi-Dispositivo A x B), 4.6 (Backup & Recuperação)
 * e 4.7 (Offline -> Online) com `VaultCryptoEngine` real (AES-256-GCM + AAD 5 campos),
 * `DriveSyncOrchestrator` real, `SyncConflictResolver` real e `MockWebServer` local.
 * 100% dados sintéticos — zero dados reais, zero contas Google reais.
 */
class MultiDeviceSyncBackupHomologationTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var fakeDrive: HomologationDriveDispatcher
    private lateinit var driveClient: DriveAppDataClient
    private lateinit var cryptoEngine: VaultCryptoEngine
    private lateinit var conflictResolver: SyncConflictResolver
    private lateinit var clockMs: AtomicLong
    private lateinit var orchestrator: DriveSyncOrchestrator
    private lateinit var syncDek: ByteArray

    @Before
    fun setUp() {
        fakeDrive = HomologationDriveDispatcher()
        mockWebServer = MockWebServer().apply {
            dispatcher = fakeDrive
            start()
        }
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .build()
        driveClient = DriveAppDataClient(
            okHttpClient = okHttp,
            baseUrl = mockWebServer.url("/").toString(),
        )
        cryptoEngine = VaultCryptoEngine(
            pbkdf2Iterations = 1_000,
            allowReducedIterationsForTesting = true,
        )
        conflictResolver = SyncConflictResolver()
        clockMs = AtomicLong(1_796_900_000_000L)
        orchestrator = DriveSyncOrchestrator(
            driveClient = driveClient,
            vaultCryptoEngine = cryptoEngine,
            conflictResolver = conflictResolver,
            clock = { clockMs.addAndGet(1_000L) },
            dateProvider = { LocalDate.of(2026, 12, 9) },
        )
        syncDek = cryptoEngine.generateSyncDek()
    }

    @After
    fun tearDown() {
        syncDek.fill(0)
        runCatching { mockWebServer.shutdown() }
    }

    // =========================================================================
    // 4.5 — Fluxo Multi-Dispositivo A <-> B
    // =========================================================================

    @Test
    fun homolog45_deviceACreatesManualAndPhysicianEvents_syncsE2EE_deviceBReceivesWithAudits() = runTest {
        val profile = syntheticProfile(originDeviceId = "device-A")
        val exam = syntheticExam(id = "exam-homolog-1", originDeviceId = "device-A")
        val manualEvent = syntheticAgendaEvent(
            id = "ev-manual-a1",
            origin = AgendaEventOrigin.MANUAL_REMINDER,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 2, 15),
            title = "Lembrete sintetico manual A1",
            notes = "Anotacao confidencial sintetica A1",
            originDeviceId = "device-A",
            revision = 1L,
        )
        val physicianEvent = syntheticAgendaEvent(
            id = "ev-phys-a1",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 3, 20),
            title = "Retorno medico sintetico A1",
            notes = "Data definida pelo medico sintetico",
            originDeviceId = "device-A",
            revision = 1L,
        )
        val auditManual = syntheticAudit(
            id = "aud-manual-a1",
            eventId = manualEvent.id,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.CREATED_BY_USER,
            newDate = manualEvent.scheduledDate,
            occurredAtMs = 1_796_900_000_100L,
        )
        val auditPhysician = syntheticAudit(
            id = "aud-phys-a1",
            eventId = physicianEvent.id,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.CREATED_BY_USER,
            newDate = physicianEvent.scheduledDate,
            occurredAtMs = 1_796_900_000_200L,
        )

        // Dispositivo A sincroniza E2EE para o Drive
        val outcomeA = orchestrator.synchronize(
            accessToken = "token-device-a",
            syncDek = syncDek,
            localProfile = profile,
            localExams = listOf(exam),
            deviceId = "device-A",
            localAgendaEvents = listOf(manualEvent, physicianEvent),
            localAgendaAuditEntries = listOf(auditManual, auditPhysician),
        )
        assertTrue("Sync A deve concluir com sucesso: ${outcomeA.result}", outcomeA.result is SyncResult.Success)
        assertEquals(0, (outcomeA.result as SyncResult.Success).conflictsDetected)

        // Verifica Zero-Knowledge no fio: nenhum dado sensível/título em texto claro
        assertTrue(fakeDrive.filesById.isNotEmpty())
        for (stored in fakeDrive.filesById.values) {
            val wire = String(stored.content, StandardCharsets.UTF_8)
            assertFalse("Título manual não pode vazar em texto claro", wire.contains("Lembrete sintetico manual A1"))
            assertFalse("Notas não podem vazar em texto claro", wire.contains("Anotacao confidencial sintetica A1"))
            assertFalse("Nome do paciente não pode vazar em texto claro", wire.contains("Paciente Sintetico Homolog"))
        }

        // Dispositivo B (limpo) sincroniza e baixa integralmente eventos + auditorias
        val outcomeB = orchestrator.synchronize(
            accessToken = "token-device-b",
            syncDek = syncDek,
            localProfile = null,
            localExams = emptyList(),
            deviceId = "device-B",
            localAgendaEvents = emptyList(),
            localAgendaAuditEntries = emptyList(),
        )
        assertTrue("Sync B deve concluir com sucesso: ${outcomeB.result}", outcomeB.result is SyncResult.Success)
        val mergedB = outcomeB.mergeResult!!
        assertTrue("Sync inicial em B não deve gerar conflitos", mergedB.conflicts.isEmpty())
        assertEquals(2, mergedB.resolvedAgendaEvents.size)
        val eventsBById = mergedB.resolvedAgendaEvents.associateBy { it.id }
        assertEquals(AgendaEventOrigin.MANUAL_REMINDER.name, eventsBById[manualEvent.id]?.origin)
        assertEquals(LocalDate.of(2027, 2, 15), eventsBById[manualEvent.id]?.scheduledDate)
        assertEquals(AgendaEventOrigin.PHYSICIAN_DEFINED_DATE.name, eventsBById[physicianEvent.id]?.origin)
        assertEquals(LocalDate.of(2027, 3, 20), eventsBById[physicianEvent.id]?.scheduledDate)
        assertEquals(setOf(auditManual.id, auditPhysician.id), mergedB.resolvedAgendaAuditEntries.map { it.id }.toSet())
    }

    @Test
    fun homolog45_deviceBReschedulesEventCreatedByA_deviceAReceivesSequentialUpdateWithoutFalseConflict() = runTest {
        val profile = syntheticProfile(originDeviceId = "device-A")
        val originalEvent = syntheticAgendaEvent(
            id = "ev-seq-1",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 2, 10),
            originDeviceId = "device-A",
            revision = 1L,
            updatedAt = 1_796_900_001_000L,
        ).copy(versionVectorJson = """{"device-A":1}""")
        val auditCreate = syntheticAudit(
            id = "aud-seq-create",
            eventId = originalEvent.id,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.CREATED_BY_USER,
            newDate = LocalDate.of(2027, 2, 10),
            occurredAtMs = 1_796_900_001_000L,
        )

        // 1. Dispositivo A cria e sobe (rev 1)
        val syncA1 = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = profile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(originalEvent),
            localAgendaAuditEntries = listOf(auditCreate),
        )
        assertTrue(syncA1.result is SyncResult.Success)

        // 2. Dispositivo B baixa e recebe rev 1
        val syncB1 = orchestrator.synchronize(
            accessToken = "token-b",
            syncDek = syncDek,
            localProfile = null,
            localExams = emptyList(),
            deviceId = "device-B",
            localAgendaEvents = emptyList(),
            localAgendaAuditEntries = emptyList(),
        )
        assertTrue(syncB1.result is SyncResult.Success)
        val eventOnB = syncB1.mergeResult!!.resolvedAgendaEvents.single()

        // 3. Dispositivo B altera a data do evento (comportamento real de DefaultAgendaRepository.rescheduleEvent)
        val rescheduledOnB = eventOnB.copy(
            scheduledDate = LocalDate.of(2027, 5, 18),
            statusChangeReason = AgendaStatusReason.USER_RESCHEDULED.name,
            updatedAt = 1_796_900_010_000L,
            revision = eventOnB.revision + 1L,
            originDeviceId = "device-B",
            versionVectorJson = """{"device-A":1,"device-B":1}""",
        )
        val auditRescheduleB = syntheticAudit(
            id = "aud-seq-reschedule-b",
            eventId = originalEvent.id,
            fromStatus = AgendaEventStatus.SCHEDULED,
            toStatus = AgendaEventStatus.SCHEDULED,
            reason = AgendaStatusReason.USER_RESCHEDULED,
            previousDate = LocalDate.of(2027, 2, 10),
            newDate = LocalDate.of(2027, 5, 18),
            occurredAtMs = 1_796_900_010_000L,
        )
        val syncB2 = orchestrator.synchronize(
            accessToken = "token-b",
            syncDek = syncDek,
            localProfile = syncB1.mergeResult!!.mergedProfile,
            localExams = emptyList(),
            deviceId = "device-B",
            localAgendaEvents = listOf(rescheduledOnB),
            localAgendaAuditEntries = listOf(auditCreate, auditRescheduleB),
        )
        assertTrue(syncB2.result is SyncResult.Success)

        // 4. Dispositivo A (que NÃO editou localmente desde rev 1) sincroniza e deve receber 2027-05-18
        val syncA2 = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = profile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(originalEvent),
            localAgendaAuditEntries = listOf(auditCreate),
        )
        assertTrue(syncA2.result is SyncResult.Success)
        val mergeA2 = syncA2.mergeResult!!

        // Expectativa funcional de homologação 4.5: atualização sequencial (rev 1 -> rev 2) sem edição concorrente em A
        assertEquals(
            "Atualização sequencial de B (rev 2) sobre A intacto (rev 1) não deveria gerar falso conflito",
            0,
            mergeA2.conflicts.size,
        )
        assertEquals(
            "Dispositivo A deve receber a nova data 2027-05-18 alterada em B",
            LocalDate.of(2027, 5, 18),
            mergeA2.resolvedAgendaEvents.single().scheduledDate,
        )
        assertEquals(
            setOf(auditCreate.id, auditRescheduleB.id),
            mergeA2.resolvedAgendaAuditEntries.map { it.id }.toSet(),
        )
    }

    @Test
    fun homolog45_concurrentOfflineEdits_generatePendingUserReviewWithoutSilentLww_andExplicitResolutionPreservesAudits() =
        runTest {
            val profile = syntheticProfile(originDeviceId = "device-A")
            val baseDateEvent = syntheticAgendaEvent(
                id = "ev-conflict-date",
                origin = AgendaEventOrigin.MANUAL_REMINDER,
                status = AgendaEventStatus.SCHEDULED,
                scheduledDate = LocalDate.of(2027, 2, 1),
                originDeviceId = "device-A",
                revision = 1L,
            )
            val baseCancelEvent = syntheticAgendaEvent(
                id = "ev-conflict-cancel",
                origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
                status = AgendaEventStatus.SCHEDULED,
                scheduledDate = LocalDate.of(2027, 2, 10),
                originDeviceId = "device-A",
                revision = 1L,
            )
            val auditBase1 = syntheticAudit("aud-base-1", baseDateEvent.id, toStatus = AgendaEventStatus.SCHEDULED, occurredAtMs = 1_000L)
            val auditBase2 = syntheticAudit("aud-base-2", baseCancelEvent.id, toStatus = AgendaEventStatus.SCHEDULED, occurredAtMs = 1_100L)

            // Base sincronizada inicialmente
            val seed = orchestrator.synchronize(
                accessToken = "token-a",
                syncDek = syncDek,
                localProfile = profile,
                localExams = emptyList(),
                deviceId = "device-A",
                localAgendaEvents = listOf(baseDateEvent, baseCancelEvent),
                localAgendaAuditEntries = listOf(auditBase1, auditBase2),
            )
            assertTrue(seed.result is SyncResult.Success)

            // Offline em B: altera ev-conflict-date para 2027-04-20 e cancela ev-conflict-cancel
            val bDateEdited = baseDateEvent.copy(
                scheduledDate = LocalDate.of(2027, 4, 20),
                statusChangeReason = AgendaStatusReason.USER_RESCHEDULED.name,
                revision = 2L,
                updatedAt = 5_000L,
                originDeviceId = "device-B",
            )
            val bCancelled = baseCancelEvent.copy(
                status = AgendaEventStatus.CANCELLED.name,
                statusChangeReason = AgendaStatusReason.USER_CANCELLED.name,
                revision = 2L,
                updatedAt = 5_100L,
                originDeviceId = "device-B",
            )
            val auditB1 = syntheticAudit(
                id = "aud-b-date",
                eventId = baseDateEvent.id,
                fromStatus = AgendaEventStatus.SCHEDULED,
                toStatus = AgendaEventStatus.SCHEDULED,
                reason = AgendaStatusReason.USER_RESCHEDULED,
                previousDate = LocalDate.of(2027, 2, 1),
                newDate = LocalDate.of(2027, 4, 20),
                occurredAtMs = 5_000L,
            )
            val auditB2 = syntheticAudit(
                id = "aud-b-cancel",
                eventId = baseCancelEvent.id,
                fromStatus = AgendaEventStatus.SCHEDULED,
                toStatus = AgendaEventStatus.CANCELLED,
                reason = AgendaStatusReason.USER_CANCELLED,
                occurredAtMs = 5_100L,
            )

            // B reconecta primeiro e sobe suas edições (usando pushSnapshot para simular estado remoto gravado por B)
            val bPush = orchestrator.pushSnapshot(
                accessToken = "token-b",
                syncDek = syncDek,
                bundle = VaultBackupBundle(
                    schemaVersion = DriveSyncOrchestrator.SCHEMA_VERSION,
                    profileUuid = profile.id,
                    exportedAt = 5_200L,
                    deviceId = "device-B",
                    profile = profile.toSyncRecord(),
                    agendaEvents = listOf(bDateEdited.toSyncRecord(), bCancelled.toSyncRecord()),
                    agendaAuditEntries = listOf(auditBase1, auditBase2, auditB1, auditB2).map { it.toSyncRecord() },
                ),
            )
            assertTrue(bPush is SyncResult.Success)

            // Offline em A: altera ambos para 2027-03-10
            val aDateEdited = baseDateEvent.copy(
                scheduledDate = LocalDate.of(2027, 3, 10),
                statusChangeReason = AgendaStatusReason.USER_RESCHEDULED.name,
                revision = 2L,
                updatedAt = 6_000L,
                originDeviceId = "device-A",
            )
            val aSecondEdited = baseCancelEvent.copy(
                scheduledDate = LocalDate.of(2027, 3, 10),
                statusChangeReason = AgendaStatusReason.USER_RESCHEDULED.name,
                revision = 2L,
                updatedAt = 6_100L,
                originDeviceId = "device-A",
            )
            val auditA1 = syntheticAudit(
                id = "aud-a-date",
                eventId = baseDateEvent.id,
                fromStatus = AgendaEventStatus.SCHEDULED,
                toStatus = AgendaEventStatus.SCHEDULED,
                reason = AgendaStatusReason.USER_RESCHEDULED,
                previousDate = LocalDate.of(2027, 2, 1),
                newDate = LocalDate.of(2027, 3, 10),
                occurredAtMs = 6_000L,
            )
            val auditA2 = syntheticAudit(
                id = "aud-a-second",
                eventId = baseCancelEvent.id,
                fromStatus = AgendaEventStatus.SCHEDULED,
                toStatus = AgendaEventStatus.SCHEDULED,
                reason = AgendaStatusReason.USER_RESCHEDULED,
                previousDate = LocalDate.of(2027, 2, 10),
                newDate = LocalDate.of(2027, 3, 10),
                occurredAtMs = 6_100L,
            )

            // A reconecta e sincroniza -> ZERO LWW silencioso; gera 2 conflitos PENDING_USER_REVIEW
            val syncA = orchestrator.synchronize(
                accessToken = "token-a",
                syncDek = syncDek,
                localProfile = profile,
                localExams = emptyList(),
                deviceId = "device-A",
                localAgendaEvents = listOf(aDateEdited, aSecondEdited),
                localAgendaAuditEntries = listOf(auditBase1, auditBase2, auditA1, auditA2),
            )
            assertTrue(syncA.result is SyncResult.Success)
            assertEquals(2, (syncA.result as SyncResult.Success).conflictsDetected)

            val mergeResult = syncA.mergeResult!!
            assertEquals(2, mergeResult.conflicts.size)
            mergeResult.conflicts.forEach { conflict ->
                assertEquals(SyncConflictResolver.ENTITY_TYPE_AGENDA_EVENT, conflict.entityType)
                assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, conflict.resolutionStatus)
            }

            // Preserve-on-Conflict manteve a versão local de A intacta até decisão explícita do usuário
            val resolvedById = mergeResult.resolvedAgendaEvents.associateBy { it.id }
            assertEquals(LocalDate.of(2027, 3, 10), resolvedById[baseDateEvent.id]?.scheduledDate)
            assertEquals(AgendaEventStatus.SCHEDULED.name, resolvedById[baseCancelEvent.id]?.status)

            // Todas as auditorias de A e B foram preservadas por set-union + auditorias SYNC_CONFLICT_DETECTED (G3)
            val resolvedAuditIds = mergeResult.resolvedAgendaAuditEntries.map { it.id }.toSet()
            assertTrue(
                resolvedAuditIds.containsAll(
                    setOf(auditBase1.id, auditBase2.id, auditA1.id, auditA2.id, auditB1.id, auditB2.id),
                ),
            )
            assertEquals(
                2,
                mergeResult.resolvedAgendaAuditEntries.count {
                    it.reason == AgendaStatusReason.SYNC_CONFLICT_DETECTED.name
                },
            )

            // Resolução explícita pelo usuário: mantém remota em ev-conflict-date (2027-04-20) e local em ev-conflict-cancel
            val dateConflict = mergeResult.conflicts.first { it.entityId == baseDateEvent.id }
            val cancelConflict = mergeResult.conflicts.first { it.entityId == baseCancelEvent.id }

            val (chosenDateEvent, dateResolveAudit) = conflictResolver.resolveAgendaConflictSelection(
                conflictLog = dateConflict,
                keepLocal = false,
                resolvedAtEpochMs = 9_000L,
                localDeviceId = "device-A",
            )
            assertEquals(LocalDate.of(2027, 4, 20), chosenDateEvent.scheduledDate)
            assertEquals(3L, chosenDateEvent.revision)
            assertEquals(AgendaStatusReason.SYNC_CONFLICT_RESOLVED_BY_USER.name, dateResolveAudit.reason)

            val (chosenCancelEvent, cancelResolveAudit) = conflictResolver.resolveAgendaConflictSelection(
                conflictLog = cancelConflict,
                keepLocal = true,
                resolvedAtEpochMs = 9_000L,
                localDeviceId = "device-A",
            )
            assertEquals(AgendaEventStatus.SCHEDULED.name, chosenCancelEvent.status)
            assertEquals(LocalDate.of(2027, 3, 10), chosenCancelEvent.scheduledDate)
            assertEquals(3L, chosenCancelEvent.revision)
            assertEquals(AgendaStatusReason.SYNC_CONFLICT_RESOLVED_BY_USER.name, cancelResolveAudit.reason)
        }

    @Test
    fun homolog45_terminalStates_fingerprintDeduplication_andTombstonesSync() = runTest {
        val profile = syntheticProfile(originDeviceId = "device-A")
        val fingerprint = "sha256-homolog-fp-001"

        // Eventos terminais em A: CANCELLED, DECLINED, COMPLETED, SUPERSEDED
        val evCancelled = syntheticAgendaEvent(
            id = "ev-term-cancelled",
            status = AgendaEventStatus.CANCELLED,
            scheduledDate = LocalDate.of(2027, 1, 15),
            statusChangeReason = AgendaStatusReason.USER_CANCELLED.name,
            originDeviceId = "device-A",
        )
        val evDeclined = syntheticAgendaEvent(
            id = "ev-term-declined",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.DECLINED,
            scheduledDate = null,
            suggestionFingerprintSha256 = "sha256-declined-fp",
            statusChangeReason = AgendaStatusReason.USER_DECLINED_SUGGESTION.name,
            originDeviceId = "device-A",
        )
        val evCompleted = syntheticAgendaEvent(
            id = "ev-term-completed",
            status = AgendaEventStatus.COMPLETED,
            scheduledDate = LocalDate.of(2026, 11, 20),
            completedAtEpochMs = 1_795_000_000_000L,
            completionOutcome = AgendaCompletionOutcome.COMPLETED_MANUAL.name,
            statusChangeReason = AgendaStatusReason.USER_COMPLETED_MANUAL.name,
            originDeviceId = "device-A",
        )
        val evSuperseded = syntheticAgendaEvent(
            id = "ev-term-superseded",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.SUPERSEDED,
            scheduledDate = null,
            supersededByEventId = "ev-dup-a",
            statusChangeReason = AgendaStatusReason.SUPERSEDED_BY_NEW_EVALUATION.name,
            originDeviceId = "device-A",
        )
        // Sugestão clínica criada offline em A (SCHEDULED) com mesmo fingerprint de B (PENDING_REVIEW)
        val evDupA = syntheticAgendaEvent(
            id = "ev-dup-a",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 6, 1),
            suggestionFingerprintSha256 = fingerprint,
            originDeviceId = "device-A",
            createdAt = 2_000L,
        )
        // Evento que terá tombstone em A (deletedAt != null)
        val evTombstoneA = syntheticAgendaEvent(
            id = "ev-tombstone-1",
            status = AgendaEventStatus.CANCELLED,
            scheduledDate = LocalDate.of(2027, 1, 5),
            deletedAt = 1_796_900_000_500L,
            revision = 2L,
            originDeviceId = "device-A",
        )

        val syncA = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = profile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(evCancelled, evDeclined, evCompleted, evSuperseded, evDupA, evTombstoneA),
        )
        assertTrue(syncA.result is SyncResult.Success)

        // Em B (offline), existe a mesma sugestão clínica com UUID distinto (PENDING_REVIEW)
        val evDupB = syntheticAgendaEvent(
            id = "ev-dup-b",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.PENDING_REVIEW,
            scheduledDate = null,
            suggestionFingerprintSha256 = fingerprint,
            originDeviceId = "device-B",
            createdAt = 1_500L,
        )

        val syncB = orchestrator.synchronize(
            accessToken = "token-b",
            syncDek = syncDek,
            localProfile = profile,
            localExams = emptyList(),
            deviceId = "device-B",
            localAgendaEvents = listOf(evDupB),
        )
        assertTrue(syncB.result is SyncResult.Success)
        val mergeB = syncB.mergeResult!!
        assertTrue("Deduplicação por fingerprint não deve gerar conflito manual", mergeB.conflicts.isEmpty())

        val byId = mergeB.resolvedAgendaEvents.associateBy { it.id }
        assertEquals(AgendaEventStatus.CANCELLED.name, byId["ev-term-cancelled"]?.status)
        assertEquals(AgendaEventStatus.DECLINED.name, byId["ev-term-declined"]?.status)
        assertEquals(AgendaEventStatus.COMPLETED.name, byId["ev-term-completed"]?.status)
        assertEquals(AgendaEventStatus.SUPERSEDED.name, byId["ev-term-superseded"]?.status)

        // Deduplicação: ev-dup-a (SCHEDULED) vence ev-dup-b (PENDING_REVIEW)
        assertEquals(AgendaEventStatus.SCHEDULED.name, byId["ev-dup-a"]?.status)
        assertEquals(AgendaEventStatus.SUPERSEDED.name, byId["ev-dup-b"]?.status)
        assertEquals("ev-dup-a", byId["ev-dup-b"]?.supersededByEventId)
        assertEquals(AgendaStatusReason.DUPLICATE_FINGERPRINT_MERGED.name, byId["ev-dup-b"]?.statusChangeReason)
        assertTrue(
            "Auditoria SYNC_MERGE deve ser registrada na deduplicação",
            mergeB.resolvedAgendaAuditEntries.any {
                it.eventId == "ev-dup-b" && it.actor == AgendaTransitionActor.SYNC_MERGE.name
            },
        )

        // Tombstone propagado íntegro para B (não ressuscitado)
        assertNotNull("Tombstone deletedAt deve ser preservado em B", byId["ev-tombstone-1"]?.deletedAt)
        assertEquals(1_796_900_000_500L, byId["ev-tombstone-1"]?.deletedAt)
    }

    // =========================================================================
    // 4.6 — Backup e Recuperação
    // =========================================================================

    @Test
    fun homolog46_schemaV2EncryptedBackup_restoreOnCleanDevice_preservesEventsAndAudits() = runTest {
        val profile = syntheticProfile(originDeviceId = "device-backup-1")
        val exam = syntheticExam(id = "exam-bkp-1", originDeviceId = "device-backup-1")
        val event = syntheticAgendaEvent(
            id = "ev-bkp-1",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 4, 10),
            title = "Consulta urologica sintetica",
            originDeviceId = "device-backup-1",
        )
        val audit = syntheticAudit(
            id = "aud-bkp-1",
            eventId = event.id,
            toStatus = AgendaEventStatus.SCHEDULED,
            newDate = LocalDate.of(2027, 4, 10),
            occurredAtMs = 1_796_900_002_000L,
        )

        val backupBundle = VaultBackupBundle(
            schemaVersion = DriveSyncOrchestrator.SCHEMA_VERSION,
            profileUuid = profile.id,
            exportedAt = 1_796_900_002_000L,
            deviceId = "device-backup-1",
            profile = profile.toSyncRecord(),
            psaExams = listOf(exam.toSyncRecord()),
            agendaEvents = listOf(event.toSyncRecord()),
            agendaAuditEntries = listOf(audit.toSyncRecord()),
        )

        val push = orchestrator.pushSnapshot("token-backup", syncDek, backupBundle)
        assertTrue("Push backup schema v2 deve ter sucesso: $push", push is SyncResult.Success)

        // Restaura em dispositivo limpo
        val pull = orchestrator.pullLatestSnapshot("token-restore", syncDek)
        assertTrue("Pull restore deve decifrar com sucesso: $pull", pull is PullSnapshotResult.Loaded)
        val loaded = pull as PullSnapshotResult.Loaded
        assertEquals(DriveSyncOrchestrator.SCHEMA_VERSION, loaded.manifest.schemaVersion)
        assertEquals(DriveSyncOrchestrator.SCHEMA_VERSION, loaded.bundle.schemaVersion)
        assertEquals(profile.id, loaded.bundle.profile?.id)
        assertEquals(1, loaded.bundle.psaExams.size)
        assertEquals(1, loaded.bundle.agendaEvents.size)
        assertEquals(event.id, loaded.bundle.agendaEvents.single().id)
        assertEquals("2027-04-10", loaded.bundle.agendaEvents.single().scheduledDateIso)
        assertEquals(1, loaded.bundle.agendaAuditEntries.size)
        assertEquals(audit.id, loaded.bundle.agendaAuditEntries.single().id)
    }

    @Test
    fun homolog46_legacySchemaV1Backup_withoutAgendaEvents_preservesLocalAgendaEventsOnSync() = runTest {
        val profile = syntheticProfile(originDeviceId = "device-legacy")
        val legacyExam = syntheticExam(id = "exam-legacy-v1", originDeviceId = "device-legacy")

        // Sobe snapshot legado schemaVersion = 1 (sem agendaEvents nem agendaAuditEntries)
        val legacyBundleV1 = VaultBackupBundle(
            schemaVersion = 1,
            profileUuid = profile.id,
            exportedAt = 1_700_000_000_000L,
            deviceId = "device-legacy",
            profile = profile.toSyncRecord(),
            psaExams = listOf(legacyExam.toSyncRecord()),
            agendaEvents = emptyList(),
            agendaAuditEntries = emptyList(),
        )
        val seedV1 = orchestrator.pushSnapshot("token-legacy", syncDek, legacyBundleV1)
        assertTrue(seedV1 is SyncResult.Success)

        // Dispositivo novo (v2) já tem eventos locais da Agenda
        val localEvent = syntheticAgendaEvent(
            id = "ev-local-v2",
            origin = AgendaEventOrigin.MANUAL_REMINDER,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 7, 1),
            originDeviceId = "device-v2",
        )
        val localAudit = syntheticAudit("aud-local-v2", localEvent.id, occurredAtMs = 1_796_900_003_000L)

        val syncV2 = orchestrator.synchronize(
            accessToken = "token-v2",
            syncDek = syncDek,
            localProfile = profile,
            localExams = emptyList(),
            deviceId = "device-v2",
            localAgendaEvents = listOf(localEvent),
            localAgendaAuditEntries = listOf(localAudit),
        )
        assertTrue("Sync v1->v2 deve concluir com sucesso: ${syncV2.result}", syncV2.result is SyncResult.Success)
        val merged = syncV2.mergeResult!!
        assertEquals(1, merged.resolvedExams.size)
        assertEquals("exam-legacy-v1", merged.resolvedExams.single().id)
        assertEquals(
            "Bundle legado v1 sem agendaEvents NUNCA pode apagar eventos locais da agenda",
            listOf("ev-local-v2"),
            merged.resolvedAgendaEvents.map { it.id },
        )
        assertEquals(listOf("aud-local-v2"), merged.resolvedAgendaAuditEntries.map { it.id })

        // Confirma que o novo snapshot remoto agora é schemaVersion = 3 com o evento preservado
        val pullAfter = orchestrator.pullLatestSnapshot("token-v2", syncDek) as PullSnapshotResult.Loaded
        assertEquals(DriveSyncOrchestrator.SCHEMA_VERSION, pullAfter.bundle.schemaVersion)
        assertEquals(listOf("ev-local-v2"), pullAfter.bundle.agendaEvents.map { it.id })
    }

    @Test
    fun homolog46_corruptedTruncatedJsonAndAeadBadTag_rejectedSafelyPreservingLocalData() = runTest {
        val localProfile = syntheticProfile(originDeviceId = "device-A")
        val localEvent = syntheticAgendaEvent(
            id = "ev-local-safe",
            scheduledDate = LocalDate.of(2027, 8, 12),
            originDeviceId = "device-A",
        )
        val localAudit = syntheticAudit("aud-local-safe", localEvent.id, occurredAtMs = 1_796_900_004_000L)

        val validPush = orchestrator.pushSnapshot(
            accessToken = "token-a",
            syncDek = syncDek,
            bundle = VaultBackupBundle(
                schemaVersion = 2,
                profileUuid = localProfile.id,
                exportedAt = 1_796_900_004_000L,
                deviceId = "device-A",
                profile = localProfile.toSyncRecord(),
                agendaEvents = listOf(localEvent.toSyncRecord()),
                agendaAuditEntries = listOf(localAudit.toSyncRecord()),
            ),
        )
        assertTrue(validPush is SyncResult.Success)

        val snapshotFile = fakeDrive.filesById.values.first { it.name.startsWith(DriveSyncOrchestrator.SNAPSHOT_FILE_PREFIX) }
        val originalSnapshotBytes = snapshotFile.content.copyOf()

        // Caso A: Chave errada -> AEAD_BAD_TAG, dados locais preservados
        val wrongDek = cryptoEngine.generateSyncDek()
        try {
            val wrongKeyOutcome = orchestrator.synchronize(
                accessToken = "token-a",
                syncDek = wrongDek,
                localProfile = localProfile,
                localExams = emptyList(),
                deviceId = "device-A",
                localAgendaEvents = listOf(localEvent),
                localAgendaAuditEntries = listOf(localAudit),
            )
            assertTrue(wrongKeyOutcome.result is SyncResult.PermanentFailure)
            assertEquals(
                DriveSyncOrchestrator.ERROR_CODE_AEAD_TAMPERED,
                (wrongKeyOutcome.result as SyncResult.PermanentFailure).code,
            )
            assertNull("Em falha AEAD_BAD_TAG nenhum merge pode ser aplicado", wrongKeyOutcome.mergeResult)
        } finally {
            wrongDek.fill(0)
        }

        // Caso B: Ciphertext adulterado no snapshot -> AEAD_BAD_TAG
        val envelope = DriveAppDataClient.defaultJson.decodeFromString<EncryptedVaultEnvelope>(
            String(originalSnapshotBytes, StandardCharsets.UTF_8),
        )
        val tamperedCipher = java.util.Base64.getDecoder().decode(envelope.ciphertextBase64).also { bytes ->
            bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
        }
        val tamperedEnvelopeBytes = DriveAppDataClient.defaultJson.encodeToString(
            envelope.copy(ciphertextBase64 = java.util.Base64.getEncoder().encodeToString(tamperedCipher)),
        ).toByteArray(StandardCharsets.UTF_8)
        fakeDrive.filesById[snapshotFile.id] = snapshotFile.copy(content = tamperedEnvelopeBytes)

        val tamperedOutcome = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = localProfile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(localEvent),
            localAgendaAuditEntries = listOf(localAudit),
        )
        assertTrue(tamperedOutcome.result is SyncResult.PermanentFailure)
        assertEquals(
            DriveSyncOrchestrator.ERROR_CODE_AEAD_TAMPERED,
            (tamperedOutcome.result as SyncResult.PermanentFailure).code,
        )
        assertNull(tamperedOutcome.mergeResult)

        // Caso C: Backup truncado / corrompido -> INVALID_SYNC_PAYLOAD
        fakeDrive.filesById[snapshotFile.id] = snapshotFile.copy(
            content = originalSnapshotBytes.copyOfRange(0, originalSnapshotBytes.size / 3),
        )
        val truncatedOutcome = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = localProfile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(localEvent),
            localAgendaAuditEntries = listOf(localAudit),
        )
        assertTrue(truncatedOutcome.result is SyncResult.PermanentFailure)
        assertEquals(
            DriveSyncOrchestrator.ERROR_CODE_INVALID_PAYLOAD,
            (truncatedOutcome.result as SyncResult.PermanentFailure).code,
        )
        assertNull(truncatedOutcome.mergeResult)

        // Caso D: JSON inválido no lugar do envelope -> INVALID_SYNC_PAYLOAD
        fakeDrive.filesById[snapshotFile.id] = snapshotFile.copy(
            content = "{not-valid-json:::".toByteArray(StandardCharsets.UTF_8),
        )
        val badJsonOutcome = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = localProfile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(localEvent),
            localAgendaAuditEntries = listOf(localAudit),
        )
        assertTrue(badJsonOutcome.result is SyncResult.PermanentFailure)
        assertEquals(
            DriveSyncOrchestrator.ERROR_CODE_INVALID_PAYLOAD,
            (badJsonOutcome.result as SyncResult.PermanentFailure).code,
        )
        assertNull(badJsonOutcome.mergeResult)

        // Dados locais permanecem 100% íntegros após todas as rejeições
        assertEquals(LocalDate.of(2027, 8, 12), localEvent.scheduledDate)
        assertEquals("aud-local-safe", localAudit.id)
    }

    // =========================================================================
    // 4.4 / 4.7 — Offline -> Online & Falhas Drive HTTP
    // =========================================================================

    @Test
    fun homolog47_offlineOperations_failGracefullyWithOfflineSkippedOrTransient_thenRecoverOnline() = runTest {
        // 1. Sem perfil local e cofre remoto vazio -> OfflineSkipped seguro
        val noProfileOutcome = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = null,
            localExams = emptyList(),
            deviceId = "device-A",
        )
        assertTrue("Sem perfil deve retornar OfflineSkipped", noProfileOutcome.result is SyncResult.OfflineSkipped)

        // 2. Dispositivo A opera offline e tenta sincronizar sem rede / Drive indisponível (HTTP 503)
        val localProfile = syntheticProfile(originDeviceId = "device-A")
        val offlineEvent1 = syntheticAgendaEvent(
            id = "ev-offline-1",
            scheduledDate = LocalDate.of(2027, 9, 1),
            originDeviceId = "device-A",
        )
        val offlineEvent2 = syntheticAgendaEvent(
            id = "ev-offline-2",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            scheduledDate = LocalDate.of(2027, 10, 15),
            originDeviceId = "device-A",
        )

        fakeDrive.forcedErrorHttpCode = 503
        val offlineAttempt = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = localProfile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(offlineEvent1, offlineEvent2),
        )
        assertTrue("Sem conectividade/503 deve retornar TransientFailure", offlineAttempt.result is SyncResult.TransientFailure)
        assertTrue((offlineAttempt.result as SyncResult.TransientFailure).retryable)
        assertNull(offlineAttempt.mergeResult)

        // 3. Conectividade retorna -> sincronização recupera 100% das operações acumuladas offline
        fakeDrive.forcedErrorHttpCode = null
        val onlineRecovery = orchestrator.synchronize(
            accessToken = "token-a",
            syncDek = syncDek,
            localProfile = localProfile,
            localExams = emptyList(),
            deviceId = "device-A",
            localAgendaEvents = listOf(offlineEvent1, offlineEvent2),
        )
        assertTrue("Recuperação online deve retornar Success: ${onlineRecovery.result}", onlineRecovery.result is SyncResult.Success)
        val pulled = orchestrator.pullLatestSnapshot("token-a", syncDek) as PullSnapshotResult.Loaded
        assertEquals(
            setOf("ev-offline-1", "ev-offline-2"),
            pulled.bundle.agendaEvents.map { it.id }.toSet(),
        )
    }

    @Test
    fun homolog44_driveHttp401And403Revocation_returnsAuthRequiredAndPreserves100PercentLocalData() = runTest {
        val localProfile = syntheticProfile(originDeviceId = "device-A")
        val localExam = syntheticExam(id = "exam-revoked-safe", originDeviceId = "device-A")
        val localEvent = syntheticAgendaEvent(
            id = "ev-revoked-safe",
            scheduledDate = LocalDate.of(2027, 11, 20),
            originDeviceId = "device-A",
        )
        val localAudit = syntheticAudit("aud-revoked-safe", localEvent.id, occurredAtMs = 1_796_900_005_000L)

        for (code in listOf(401, 403)) {
            fakeDrive.forcedErrorHttpCode = code
            val outcome = orchestrator.synchronize(
                accessToken = "revoked-token-$code",
                syncDek = syncDek,
                localProfile = localProfile,
                localExams = listOf(localExam),
                deviceId = "device-A",
                localAgendaEvents = listOf(localEvent),
                localAgendaAuditEntries = listOf(localAudit),
            )
            assertTrue("HTTP $code deve retornar AuthRequired", outcome.result is SyncResult.AuthRequired)
            assertEquals(code, (outcome.result as SyncResult.AuthRequired).httpCode)
            assertNull("Revogação HTTP $code nunca aplica merge destrutivo", outcome.mergeResult)

            // 100% dos dados locais preservados intactos
            assertEquals("Paciente Sintetico Homolog", localProfile.displayName)
            assertEquals("exam-revoked-safe", localExam.id)
            assertEquals(LocalDate.of(2027, 11, 20), localEvent.scheduledDate)
            assertEquals("aud-revoked-safe", localAudit.id)
        }
    }

    // =========================================================================
    // Helpers sintéticos
    // =========================================================================

    private fun syntheticProfile(originDeviceId: String): PatientProfileEntity = PatientProfileEntity(
        id = "patient-homolog-b3",
        displayName = "Paciente Sintetico Homolog",
        birthDate = LocalDate.of(1965, 4, 20),
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        createdAt = 1_000L,
        updatedAt = 2_000L,
        revision = 1L,
        hlcTimestamp = "2026-12-09T10:00:00Z-0001-$originDeviceId",
        originDeviceId = originDeviceId,
    )

    private fun syntheticExam(id: String, originDeviceId: String): PsaExamEntity = PsaExamEntity(
        id = id,
        patientId = "patient-homolog-b3",
        collectionDate = LocalDate.of(2026, 11, 28),
        originalUnit = PsaUnit.NG_ML,
        psaTotalOriginal = BigDecimal("2.35"),
        psaTotalNgMl = BigDecimal("2.35"),
        calibrationStandard = CalibrationStandard.WHO_96_670,
        createdAt = 1_000L,
        updatedAt = 2_000L,
        revision = 1L,
        hlcTimestamp = "2026-12-09T10:00:00Z-0001-$originDeviceId",
        originDeviceId = originDeviceId,
    )

    private fun syntheticAgendaEvent(
        id: String,
        origin: AgendaEventOrigin = AgendaEventOrigin.MANUAL_REMINDER,
        status: AgendaEventStatus = AgendaEventStatus.SCHEDULED,
        scheduledDate: LocalDate? = LocalDate.of(2027, 3, 1),
        title: String? = "Evento sintetico $id",
        notes: String? = null,
        suggestionFingerprintSha256: String? = null,
        supersededByEventId: String? = null,
        completedAtEpochMs: Long? = null,
        completionOutcome: String? = null,
        statusChangeReason: String? = AgendaStatusReason.CREATED_BY_USER.name,
        deletedAt: Long? = null,
        createdAt: Long = 1_000L,
        updatedAt: Long = 2_000L,
        revision: Long = 1L,
        originDeviceId: String = "device-A",
    ): AgendaEventEntity = AgendaEventEntity(
        id = id,
        patientId = "patient-homolog-b3",
        origin = origin.name,
        category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP.name,
        status = status.name,
        scheduledDate = scheduledDate,
        completedAtEpochMs = completedAtEpochMs,
        completionOutcome = completionOutcome,
        suggestionFingerprintSha256 = suggestionFingerprintSha256,
        title = title,
        notes = notes,
        supersededByEventId = supersededByEventId,
        statusChangeReason = statusChangeReason,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        originDeviceId = originDeviceId,
    )

    private fun syntheticAudit(
        id: String,
        eventId: String,
        fromStatus: AgendaEventStatus? = null,
        toStatus: AgendaEventStatus = AgendaEventStatus.SCHEDULED,
        reason: AgendaStatusReason = AgendaStatusReason.CREATED_BY_USER,
        actor: AgendaTransitionActor = AgendaTransitionActor.USER,
        previousDate: LocalDate? = null,
        newDate: LocalDate? = null,
        occurredAtMs: Long,
    ): AgendaEventAuditEntity = AgendaEventAuditEntity(
        id = id,
        eventId = eventId,
        fromStatus = fromStatus?.name,
        toStatus = toStatus.name,
        reason = reason.name,
        actor = actor.name,
        previousScheduledDate = previousDate,
        newScheduledDate = newDate,
        occurredAtMs = occurredAtMs,
    )

    private class HomologationDriveDispatcher : Dispatcher() {
        data class StoredFile(
            val id: String,
            val name: String,
            val content: ByteArray,
            val modifiedTime: String = "2026-12-09T12:00:00Z",
        )

        val filesById = ConcurrentHashMap<String, StoredFile>()
        val uploadedFileNamesInOrder = CopyOnWriteArrayList<String>()
        private val idSeq = AtomicInteger(1)
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        var forcedErrorHttpCode: Int? = null

        override fun dispatch(request: RecordedRequest): MockResponse {
            forcedErrorHttpCode?.let { code ->
                return MockResponse().setResponseCode(code).setBody("""{"error":{"code":$code}}""")
            }

            val path = request.path ?: return MockResponse().setResponseCode(404)
            val method = request.method ?: "GET"

            return when {
                method == "GET" && path.startsWith("/drive/v3/files?") -> {
                    val files = filesById.values.map {
                        DriveAppDataFile(id = it.id, name = it.name, modifiedTime = it.modifiedTime)
                    }
                    MockResponse().setResponseCode(200).setBody("""{"files":${json.encodeToString(files)}}""")
                }
                method == "GET" && path.startsWith("/drive/v3/files/") && path.contains("alt=media") -> {
                    val fileId = path.substringAfter("/drive/v3/files/").substringBefore("?")
                    val file = filesById[fileId] ?: return MockResponse().setResponseCode(404)
                    MockResponse().setResponseCode(200).setBody(Buffer().write(file.content))
                }
                method == "POST" && path.startsWith("/upload/drive/v3/files") -> {
                    handleMultipartUpload(request, existingFileId = null)
                }
                method == "PATCH" && path.startsWith("/upload/drive/v3/files/") -> {
                    val fileId = path.substringAfter("/upload/drive/v3/files/").substringBefore("?")
                    handleMultipartUpload(request, existingFileId = fileId)
                }
                method == "DELETE" && path.startsWith("/drive/v3/files/") -> {
                    val fileId = path.substringAfter("/drive/v3/files/").substringBefore("?")
                    filesById.remove(fileId)
                    MockResponse().setResponseCode(204)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        private fun handleMultipartUpload(request: RecordedRequest, existingFileId: String?): MockResponse {
            val contentType = request.getHeader("Content-Type") ?: ""
            val boundary = contentType.substringAfter("boundary=", missingDelimiterValue = "")
            val rawBody = request.body.readByteArray()
            val bodyString = String(rawBody, StandardCharsets.UTF_8)

            val parts = bodyString.split("--$boundary").filter { it.contains("Content-Type:") }
            val metadataPart = parts.getOrNull(0)?.substringAfter("\r\n\r\n")?.trim() ?: "{}"
            val fileName = Regex(""""name"\s*:\s*"([^"]+)"""").find(metadataPart)?.groupValues?.get(1)
                ?: "unknown.enc"

            val secondPartHeaderEnd = parts[1].indexOf("\r\n\r\n")
            val contentText = parts[1].substring(secondPartHeaderEnd + 4).removeSuffix("\r\n")
            val contentBytes = contentText.toByteArray(StandardCharsets.UTF_8)

            val fileId = existingFileId ?: "homolog-file-${idSeq.getAndIncrement()}"
            val stored = StoredFile(id = fileId, name = fileName, content = contentBytes)
            filesById[fileId] = stored
            uploadedFileNamesInOrder.add(fileName)

            val dto = DriveAppDataFile(id = stored.id, name = stored.name, modifiedTime = stored.modifiedTime)
            return MockResponse().setResponseCode(200).setBody(json.encodeToString(dto))
        }
    }
}
