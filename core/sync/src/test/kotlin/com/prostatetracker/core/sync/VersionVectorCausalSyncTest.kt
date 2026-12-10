package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.model.agenda.VersionVector
import com.prostatetracker.core.model.agenda.VersionVectorLimitExceededException
import com.prostatetracker.core.model.agenda.VersionVectorRelation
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Matriz completa de testes de causalidade e concorrência do Bloco B.3.2
 * (`TC-CONC-001` a `TC-CONC-020`, exceto `TC-CONC-016` em `RoomMigration3To4InstrumentedTest`).
 */
class VersionVectorCausalSyncTest {

    private val resolver = SyncConflictResolver()
    private val nowMs = 1_796_900_000_000L

    private val devA = "11111111-1111-4111-8111-111111111111"
    private val devB = "22222222-2222-4222-8222-222222222222"
    private val devC = "33333333-3333-4333-8333-333333333333"

    @Test
    fun tcConc001SequentialNToNPlus1FastForwardsCleanly() {
        val localA = event(
            id = "ev-1",
            scheduledDate = LocalDate.of(2027, 3, 10),
            revision = 1L,
            updatedAt = 2000L,
            originDeviceId = devA,
            vector = mapOf(devA to 1L),
        )
        val remoteB = localA.copy(
            scheduledDate = LocalDate.of(2027, 4, 15),
            revision = 2L,
            updatedAt = 3000L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localA), listOf(remoteB), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(result.conflicts.isEmpty())
        assertTrue(result.conflictAudits.isEmpty())
        assertEquals(LocalDate.of(2027, 4, 15), result.resolvedEvents.single().scheduledDate)
        assertEquals(2L, result.resolvedEvents.single().revision)
    }

    @Test
    fun tcConc002SequentialNToNPlus2FastForwardsCleanly() {
        val localA = event(
            id = "ev-2",
            scheduledDate = LocalDate.of(2027, 3, 10),
            revision = 1L,
            updatedAt = 2000L,
            originDeviceId = devA,
            vector = mapOf(devA to 1L),
        )
        val remoteB = localA.copy(
            scheduledDate = LocalDate.of(2027, 5, 1),
            revision = 3L,
            updatedAt = 5000L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 2L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localA), listOf(remoteB), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 5, 1), result.resolvedEvents.single().scheduledDate)
        assertEquals(3L, result.resolvedEvents.single().revision)
    }

    @Test
    fun tcConc003ConcurrentNToNPlus1RaisesExplicitConflictZeroLww() {
        val localA = event(
            id = "ev-3",
            scheduledDate = LocalDate.of(2027, 3, 10),
            revision = 2L,
            updatedAt = 4000L,
            originDeviceId = devA,
            vector = mapOf(devA to 2L),
        )
        val remoteB = localA.copy(
            scheduledDate = LocalDate.of(2027, 4, 20),
            revision = 2L,
            updatedAt = 5000L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localA), listOf(remoteB), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, result.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, result.conflicts.single().resolutionStatus)
        assertEquals(SyncConflictResolver.REASON_AGENDA_CONCURRENT_EDIT, result.conflicts.single().conflictReason)
        assertEquals(LocalDate.of(2027, 3, 10), result.resolvedEvents.single().scheduledDate)
    }

    @Test
    fun tcConc004AsymmetricNPlus2VsNPlus1DoesNotSilentlyOverwrite() {
        // B3-AUD-MED-01: A editou 2x offline (rev=3, updatedAt=6000) vs B editou 1x offline (rev=2, updatedAt=5000)
        val stateA = event(
            id = "ev-4",
            scheduledDate = LocalDate.of(2027, 6, 10),
            revision = 3L,
            updatedAt = 6000L,
            originDeviceId = devA,
            vector = mapOf(devA to 3L),
        )
        val stateB = event(
            id = "ev-4",
            scheduledDate = LocalDate.of(2027, 7, 1),
            revision = 2L,
            updatedAt = 5000L,
            originDeviceId = devB,
            vector = mapOf(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(stateB), listOf(stateA), nowEpochMs = nowMs, localDeviceId = devB)
        assertEquals(1, result.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, result.conflicts.single().resolutionStatus)
        assertEquals(SyncConflictResolver.REASON_AGENDA_CONCURRENT_EDIT, result.conflicts.single().conflictReason)
        // B não foi sobrescrito silenciosamente por A
        assertEquals(LocalDate.of(2027, 7, 1), result.resolvedEvents.single().scheduledDate)
    }

    @Test
    fun tcConc005ReverseSyncOrdersBothDetectConflictAndConvergeCleanlyAfterResolution() {
        val stateA = event(
            id = "ev-5",
            scheduledDate = LocalDate.of(2027, 6, 10),
            revision = 3L,
            updatedAt = 6000L,
            originDeviceId = devA,
            vector = mapOf(devA to 3L),
        )
        val stateB = event(
            id = "ev-5",
            scheduledDate = LocalDate.of(2027, 7, 1),
            revision = 2L,
            updatedAt = 5000L,
            originDeviceId = devB,
            vector = mapOf(devA to 1L, devB to 1L),
        )

        // Ordem 1: A sobe primeiro -> B puxa A
        val mergeAtB = resolver.mergeAgendaEvents(listOf(stateB), listOf(stateA), nowEpochMs = nowMs, localDeviceId = devB)
        assertEquals(1, mergeAtB.conflicts.size)
        val (resolvedAtB, auditAtB) = resolver.resolveAgendaConflictSelection(
            conflictLog = mergeAtB.conflicts.single(),
            keepLocal = true,
            resolvedAtEpochMs = nowMs + 1000L,
            localDeviceId = devB,
        )
        assertEquals(AgendaStatusReason.SYNC_CONFLICT_RESOLVED_BY_USER.name, auditAtB.reason)
        // A sincroniza com o resultado resolvido por B -> converge limpo sem novo conflito!
        val convergeAtA = resolver.mergeAgendaEvents(listOf(stateA), listOf(resolvedAtB), nowEpochMs = nowMs + 2000L, localDeviceId = devA)
        assertTrue(convergeAtA.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 7, 1), convergeAtA.resolvedEvents.single().scheduledDate)

        // Ordem 2: B sobe primeiro -> A puxa B
        val mergeAtA = resolver.mergeAgendaEvents(listOf(stateA), listOf(stateB), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, mergeAtA.conflicts.size)
        val (resolvedAtA, _) = resolver.resolveAgendaConflictSelection(
            conflictLog = mergeAtA.conflicts.single(),
            keepLocal = true,
            resolvedAtEpochMs = nowMs + 1000L,
            localDeviceId = devA,
        )
        val convergeAtB = resolver.mergeAgendaEvents(listOf(stateB), listOf(resolvedAtA), nowEpochMs = nowMs + 2000L, localDeviceId = devB)
        assertTrue(convergeAtB.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 6, 10), convergeAtB.resolvedEvents.single().scheduledDate)
    }

    @Test
    fun tcConc006AsymmetricConcurrentTombstonePreservesActiveRecordUntilResolution() {
        // B3-AUD-BAIXO-02: A editou 2x vs B deletou concorrentemente
        val activeA = event(
            id = "ev-6",
            scheduledDate = LocalDate.of(2027, 8, 12),
            revision = 3L,
            updatedAt = 6000L,
            originDeviceId = devA,
            vector = mapOf(devA to 3L),
        )
        val deletedB = activeA.copy(
            deletedAt = 5500L,
            updatedAt = 5500L,
            revision = 2L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        // Quando local é tombstone (B) e remoto é ativo editado (A) -> preserva ativo (A) em tela + loga conflito
        val mergeAtB = resolver.mergeAgendaEvents(listOf(deletedB), listOf(activeA), nowEpochMs = nowMs, localDeviceId = devB)
        assertEquals(1, mergeAtB.conflicts.size)
        assertNull(mergeAtB.resolvedEvents.single().deletedAt)
        assertEquals(LocalDate.of(2027, 8, 12), mergeAtB.resolvedEvents.single().scheduledDate)

        // Quando local é ativo (A) e remoto é tombstone (B) -> preserva ativo (A) em tela + loga conflito
        val mergeAtA = resolver.mergeAgendaEvents(listOf(activeA), listOf(deletedB), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, mergeAtA.conflicts.size)
        assertNull(mergeAtA.resolvedEvents.single().deletedAt)
    }

    @Test
    fun tcConc007LinearTombstonePropagatesOverActiveAndOverTerminalEvent() {
        // B3-AUD-BAIXO-01: tombstone linear sobre evento já CANCELLED (terminal) propaga sem falso conflito
        val localCancelled = event(
            id = "ev-7",
            status = AgendaEventStatus.CANCELLED,
            scheduledDate = LocalDate.of(2027, 3, 1),
            revision = 1L,
            updatedAt = 2000L,
            originDeviceId = devA,
            vector = mapOf(devA to 1L),
        )
        val remoteDeletedTerminal = localCancelled.copy(
            deletedAt = 5000L,
            updatedAt = 5000L,
            revision = 2L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(
            local = listOf(localCancelled),
            remote = listOf(remoteDeletedTerminal),
            nowEpochMs = nowMs,
            localDeviceId = devA,
        )
        assertTrue(result.conflicts.isEmpty())
        assertEquals(5000L, result.resolvedEvents.single().deletedAt)
    }

    @Test
    fun tcConc008IdempotentSyncRepeatedWithIdenticalVectorAndContent() {
        val ev = event(
            id = "ev-8",
            revision = 3L,
            updatedAt = 5000L,
            originDeviceId = devA,
            vector = mapOf(devA to 2L, devB to 1L),
        )
        val result = resolver.mergeAgendaEvents(listOf(ev), listOf(ev.copy()), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(3L, result.resolvedEvents.single().revision)
        assertEquals(ev.versionVectorJson, result.resolvedEvents.single().versionVectorJson)
    }

    @Test
    fun tcConc009OutOfOrderStaleRemoteSnapshotKeepsLocalWithoutConflict() {
        val localNewer = event(
            id = "ev-9",
            scheduledDate = LocalDate.of(2027, 9, 10),
            revision = 4L,
            updatedAt = 8000L,
            originDeviceId = devA,
            vector = mapOf(devA to 2L, devB to 2L),
        )
        val remoteStale = localNewer.copy(
            scheduledDate = LocalDate.of(2027, 8, 1),
            revision = 2L,
            updatedAt = 4000L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localNewer), listOf(remoteStale), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 9, 10), result.resolvedEvents.single().scheduledDate)
        assertEquals(4L, result.resolvedEvents.single().revision)
    }

    @Test
    fun tcConc010LongOfflineReconnectWith50PlusEdits() {
        val untouchedA = event(
            id = "ev-10",
            scheduledDate = LocalDate.of(2027, 2, 1),
            revision = 1L,
            originDeviceId = devA,
            vector = mapOf(devA to 1L),
        )
        val heavilyEditedB = untouchedA.copy(
            scheduledDate = LocalDate.of(2027, 11, 20),
            revision = 53L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 52L),
        )

        // Sem edição em A -> fast-forward limpo para B
        val clean = resolver.mergeAgendaEvents(listOf(untouchedA), listOf(heavilyEditedB), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(clean.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 11, 20), clean.resolvedEvents.single().scheduledDate)

        // Com 1 edição em A -> CONCURRENT -> PENDING_USER_REVIEW
        val editedOnceA = untouchedA.copy(
            scheduledDate = LocalDate.of(2027, 3, 5),
            revision = 2L,
            versionVectorJson = vecJson(devA to 2L),
        )
        val conflict = resolver.mergeAgendaEvents(listOf(editedOnceA), listOf(heavilyEditedB), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, conflict.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, conflict.conflicts.single().resolutionStatus)
    }

    @Test
    fun tcConc011AsymmetricDivergentTerminalsCompletedVsCancelled() {
        val localCompleted = event(
            id = "ev-11",
            status = AgendaEventStatus.COMPLETED,
            revision = 3L,
            originDeviceId = devA,
            vector = mapOf(devA to 3L),
        )
        val remoteCancelled = localCompleted.copy(
            status = AgendaEventStatus.CANCELLED.name,
            revision = 2L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localCompleted), listOf(remoteCancelled), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, result.conflicts.size)
        assertEquals(SyncConflictResolver.REASON_AGENDA_DIVERGENT_TERMINAL, result.conflicts.single().conflictReason)
    }

    @Test
    fun tcConc012OncologyBlockedFailSafePrevailsUnderConcurrencyWithJoinedIncrementedVector() {
        val localScheduled = event(
            id = "ev-12",
            status = AgendaEventStatus.SCHEDULED,
            revision = 5L,
            originDeviceId = devA,
            vector = mapOf(devA to 5L),
        )
        val remoteBlocked = localScheduled.copy(
            status = AgendaEventStatus.BLOCKED.name,
            scheduledDate = null,
            statusChangeReason = AgendaStatusReason.BLOCKED_ONCOLOGY_GATE.name,
            revision = 2L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localScheduled), listOf(remoteBlocked), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(result.conflicts.isEmpty())
        val resolved = result.resolvedEvents.single()
        assertEquals(AgendaEventStatus.BLOCKED.name, resolved.status)
        assertEquals(AgendaStatusReason.BLOCKED_ONCOLOGY_GATE.name, resolved.statusChangeReason)
        // join({A:5}, {A:1, B:1}).increment(A) = {A:6, B:1}
        assertEquals(VersionVector.of(mapOf(devA to 6L, devB to 1L)), VersionVector.fromJson(resolved.versionVectorJson))
    }

    @Test
    fun tcConc013BackwardClockSkewDoesNotPreventSequentialFastForward() {
        // B3-AUD-INFO-01: relógio de B está atrasado (updatedAt=4000 < local 9000), mas V_L < V_R
        val localA = event(
            id = "ev-13",
            scheduledDate = LocalDate.of(2027, 4, 1),
            revision = 1L,
            updatedAt = 9000L,
            originDeviceId = devA,
            vector = mapOf(devA to 1L),
        )
        val remoteBClockSkew = localA.copy(
            scheduledDate = LocalDate.of(2027, 5, 1),
            revision = 2L,
            updatedAt = 4000L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localA), listOf(remoteBClockSkew), nowEpochMs = nowMs, localDeviceId = devA)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 5, 1), result.resolvedEvents.single().scheduledDate)
    }

    @Test
    fun tcConc014CompatibilityWithSchemaV1AndSchemaV2Backups() {
        val localV3 = event(
            id = "ev-14",
            scheduledDate = LocalDate.of(2027, 6, 1),
            revision = 2L,
            originDeviceId = devA,
            vector = mapOf(devA to 2L),
        )

        // Backup v1 (sem agenda) -> preserva local integralmente
        val mergeV1 = resolver.mergeAgendaEvents(
            local = listOf(localV3),
            remote = emptyList(),
            remoteSchemaVersion = 1,
            nowEpochMs = nowMs,
            localDeviceId = devA,
        )
        assertTrue(mergeV1.conflicts.isEmpty())
        assertEquals(localV3, mergeV1.resolvedEvents.single())

        // Backup v2 (versionVector = {}) com conteúdo idêntico -> preserva vLocal intacto sem conflito
        val remoteV2Same = localV3.copy(versionVectorJson = "{}")
        val mergeV2Same = resolver.mergeAgendaEvents(
            local = listOf(localV3),
            remote = listOf(remoteV2Same),
            remoteSchemaVersion = 2,
            nowEpochMs = nowMs,
            localDeviceId = devA,
        )
        assertTrue(mergeV2Same.conflicts.isEmpty())
        assertEquals(localV3.versionVectorJson, mergeV2Same.resolvedEvents.single().versionVectorJson)

        // Backup v2 (versionVector = {}) divergente de outro dispositivo -> PENDING_USER_REVIEW (fail-safe, zero LWW)
        val remoteV2Divergent = localV3.copy(
            scheduledDate = LocalDate.of(2027, 7, 15),
            originDeviceId = devB,
            revision = 5L,
            updatedAt = 9999L,
            versionVectorJson = "{}",
        )
        val mergeV2Divergent = resolver.mergeAgendaEvents(
            local = listOf(localV3),
            remote = listOf(remoteV2Divergent),
            remoteSchemaVersion = 2,
            nowEpochMs = nowMs,
            localDeviceId = devA,
        )
        assertEquals(1, mergeV2Divergent.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, mergeV2Divergent.conflicts.single().resolutionStatus)
    }

    @Test
    fun tcConc015ThreeDevicesMixedCausalGraphDetectsConflictAndConverges() {
        val syncedAB = event(
            id = "ev-15",
            scheduledDate = LocalDate.of(2027, 4, 10),
            revision = 2L,
            originDeviceId = devB,
            vector = mapOf(devA to 1L, devB to 1L),
        )
        val offlineC = event(
            id = "ev-15",
            scheduledDate = LocalDate.of(2027, 5, 20),
            revision = 2L,
            originDeviceId = devC,
            vector = mapOf(devA to 1L, devC to 1L),
        )

        // C sincroniza com {A:1, B:1} -> CONCURRENT detectado matematicamente
        val mergeAtC = resolver.mergeAgendaEvents(listOf(offlineC), listOf(syncedAB), nowEpochMs = nowMs, localDeviceId = devC)
        assertEquals(1, mergeAtC.conflicts.size)

        // Usuário resolve em C -> {A:1, B:1, C:2}
        val (resolvedAtC, _) = resolver.resolveAgendaConflictSelection(
            conflictLog = mergeAtC.conflicts.single(),
            keepLocal = true,
            resolvedAtEpochMs = nowMs + 500L,
            localDeviceId = devC,
        )
        val resolvedVec = VersionVector.fromJson(resolvedAtC.versionVectorJson)
        assertEquals(VersionVector.of(mapOf(devA to 1L, devB to 1L, devC to 2L)), resolvedVec)
        assertEquals(VersionVectorRelation.AFTER, resolvedVec.compareToCausal(VersionVector.fromJson(syncedAB.versionVectorJson)))

        // A e B convergem limpo ao receber resolvedAtC
        val convergeAB = resolver.mergeAgendaEvents(listOf(syncedAB), listOf(resolvedAtC), nowEpochMs = nowMs + 1000L, localDeviceId = devA)
        assertTrue(convergeAB.conflicts.isEmpty())
        assertEquals(LocalDate.of(2027, 5, 20), convergeAB.resolvedEvents.single().scheduledDate)
    }

    @Test
    fun tcConc017DecisionDB3103ConcurrentScheduledVsSnoozedSameDateRaisesConflict() {
        val sameDate = LocalDate.of(2027, 3, 10)
        val localScheduled = event(
            id = "ev-17",
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = sameDate,
            revision = 2L,
            originDeviceId = devA,
            vector = mapOf(devA to 2L),
        )
        val remoteSnoozed = localScheduled.copy(
            status = AgendaEventStatus.SNOOZED.name,
            snoozedUntilEpochMs = nowMs + 86_400_000L,
            revision = 2L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val result = resolver.mergeAgendaEvents(listOf(localScheduled), listOf(remoteSnoozed), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, result.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, result.conflicts.single().resolutionStatus)
        assertEquals(SyncConflictResolver.REASON_AGENDA_CONCURRENT_EDIT, result.conflicts.single().conflictReason)
    }

    @Test
    fun tcConc018VersionVector64EntriesAllowedAnd65BlockedWithoutDropping() = runTest {
        val map64 = (1..64).associate { i -> "dev-$i" to 1L }
        val record64 = event(
            id = "ev-64",
            originDeviceId = devA,
            vector = map64,
        ).toSyncRecord()
        assertTrue(record64.validateForImport())

        val map65 = map64 + ("dev-65" to 1L)
        val record65 = record64.copy(versionVector = map65)
        assertFalse(record65.validateForImport())

        // No resolver direto: vetor com 65 entradas lança VersionVectorLimitExceededException sem truncar
        val json65 = (1..65).joinToString(prefix = "{", postfix = "}") { i -> "\"dev-$i\":1" }
        val badEntity = event(id = "ev-65", originDeviceId = devA, vector = mapOf(devA to 1L))
            .copy(versionVectorJson = json65)
        var threwLimitException = false
        try {
            resolver.mergeAgendaEvents(
                local = listOf(event(id = "ev-65", originDeviceId = devA, vector = mapOf(devA to 1L))),
                remote = listOf(badEntity),
                nowEpochMs = nowMs,
                localDeviceId = devA,
            )
        } catch (e: VersionVectorLimitExceededException) {
            threwLimitException = true
            assertEquals(65, e.actualSize)
        }
        assertTrue(threwLimitException)

        // No DriveSyncOrchestrator: bundle remoto com 65 entradas falha explicitamente sem corromper dados locais
        withMockDriveOrchestrator { orchestrator, syncDek ->
            val profile = sampleProfile("p1")

            val badBundle = VaultBackupBundle(
                schemaVersion = 3,
                profileUuid = "p1",
                exportedAt = nowMs,
                deviceId = devB,
                profile = profile.toSyncRecord(),
                agendaEvents = listOf(record65),
            )
            val push = orchestrator.pushSnapshot("tok", syncDek, badBundle)
            assertTrue(push is SyncResult.Success)

            val syncOutcome = orchestrator.synchronize(
                accessToken = "tok",
                syncDek = syncDek,
                localProfile = profile,
                localExams = emptyList(),
                deviceId = devA,
                localAgendaEvents = listOf(event(id = "ev-local", originDeviceId = devA, vector = mapOf(devA to 1L))),
            )
            assertTrue(syncOutcome.result is SyncResult.PermanentFailure)
            assertEquals(
                DriveSyncOrchestrator.ERROR_CODE_VERSION_VECTOR_LIMIT_EXCEEDED,
                (syncOutcome.result as SyncResult.PermanentFailure).code,
            )
        }
    }

    @Test
    fun tcConc019InstallationIdentityNotCopiedInBackupAndBlankDeviceIdFailsClosed() = runTest {
        withMockDriveOrchestrator { orchestrator, syncDek ->
            val profile = sampleProfile("p1")

            // 1. Fail-closed: sync com deviceId vazio é rejeitado imediatamente
            val failClosedOutcome = orchestrator.synchronize(
                accessToken = "tok",
                syncDek = syncDek,
                localProfile = profile,
                localExams = emptyList(),
                deviceId = "",
            )
            assertTrue(failClosedOutcome.result is SyncResult.PermanentFailure)
            assertEquals(
                DriveSyncOrchestrator.ERROR_CODE_IDENTITY_CORRUPTED,
                (failClosedOutcome.result as SyncResult.PermanentFailure).code,
            )

            // 2. Instalação A envia backup; JSON do bundle nunca contém campo localInstallationDeviceId
            val evA = event(id = "ev-a", originDeviceId = devA, vector = mapOf(devA to 1L))
            val bundleA = VaultBackupBundle(
                schemaVersion = 3,
                profileUuid = "p1",
                exportedAt = nowMs,
                deviceId = devA,
                profile = profile.toSyncRecord(),
                agendaEvents = listOf(evA.toSyncRecord()),
            )
            val encodedJson = DriveAppDataClient.defaultJson.encodeToString(bundleA)
            assertFalse(encodedJson.contains("localInstallationDeviceId"))
            orchestrator.pushSnapshot("tok", syncDek, bundleA)

            // 3. Instalação B restaura backup mantendo seu próprio devB
            val syncB = orchestrator.synchronize(
                accessToken = "tok",
                syncDek = syncDek,
                localProfile = null,
                localExams = emptyList(),
                deviceId = devB,
            )
            assertTrue(syncB.result is SyncResult.Success)
            val pulled = orchestrator.pullLatestSnapshot("tok", syncDek) as PullSnapshotResult.Loaded
            assertEquals(devB, pulled.bundle.deviceId)
            assertEquals(1, pulled.bundle.agendaEvents.size)
            assertEquals(mapOf(devA to 1L), pulled.bundle.agendaEvents.single().versionVector)
        }
    }

    @Test
    fun tcConc020ConflictLogPreservesFullPayloadsAndVectorsPlusDetectionAndResolutionAudits() {
        val localA = event(
            id = "ev-20",
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 4, 10),
            revision = 2L,
            originDeviceId = devA,
            vector = mapOf(devA to 2L),
        ).copy(title = "Exame PSA Lab A", notes = "Nota local")

        val remoteB = localA.copy(
            status = AgendaEventStatus.SNOOZED.name,
            scheduledDate = LocalDate.of(2027, 5, 1),
            snoozedUntilEpochMs = nowMs + 86_400_000L,
            title = "Exame PSA Lab B",
            notes = "Nota remota",
            revision = 2L,
            originDeviceId = devB,
            versionVectorJson = vecJson(devA to 1L, devB to 1L),
        )

        val merge = resolver.mergeAgendaEvents(listOf(localA), listOf(remoteB), nowEpochMs = nowMs, localDeviceId = devA)
        assertEquals(1, merge.conflicts.size)
        assertEquals(1, merge.conflictAudits.size)

        val conflictLog = merge.conflicts.single()
        val detectionAudit = merge.conflictAudits.single()
        assertEquals(SyncConflictResolver.REASON_AGENDA_SNOOZE_DATE_DIVERGENCE, conflictLog.conflictReason)
        assertEquals(AgendaStatusReason.SYNC_CONFLICT_DETECTED.name, detectionAudit.reason)
        assertEquals(AgendaTransitionActor.SYNC_MERGE.name, detectionAudit.actor)

        // Payloads preservam 100% dos campos e vetores originais
        val decodedLocal = DriveAppDataClient.defaultJson.decodeFromString<SyncAgendaEventRecord>(conflictLog.localPayloadJson)
        val decodedRemote = DriveAppDataClient.defaultJson.decodeFromString<SyncAgendaEventRecord>(conflictLog.remotePayloadJson)
        assertEquals(mapOf(devA to 2L), decodedLocal.versionVector)
        assertEquals("Nota local", decodedLocal.notes)
        assertEquals(mapOf(devA to 1L, devB to 1L), decodedRemote.versionVector)
        assertEquals("Nota remota", decodedRemote.notes)
        assertEquals(nowMs + 86_400_000L, decodedRemote.snoozedUntilEpochMs)

        // Resolução explícita no dispositivo A gera vetor join(vL, vR).increment(devA) + auditoria USER
        val (resolvedEntity, resolutionAudit) = resolver.resolveAgendaConflictSelection(
            conflictLog = conflictLog,
            keepLocal = false,
            resolvedAtEpochMs = nowMs + 1000L,
            localDeviceId = devA,
        )
        assertNotNull(resolvedEntity)
        assertEquals(AgendaEventStatus.SNOOZED.name, resolvedEntity.status)
        assertEquals("Nota remota", resolvedEntity.notes)
        assertEquals(VersionVector.of(mapOf(devA to 3L, devB to 1L)), VersionVector.fromJson(resolvedEntity.versionVectorJson))
        assertEquals(AgendaStatusReason.SYNC_CONFLICT_RESOLVED_BY_USER.name, resolutionAudit.reason)
        assertEquals(AgendaTransitionActor.USER.name, resolutionAudit.actor)
    }

    private fun vecJson(vararg pairs: Pair<String, Long>): String =
        VersionVector.of(linkedMapOf(*pairs)).toCanonicalJson()

    private fun event(
        id: String,
        status: AgendaEventStatus = AgendaEventStatus.SCHEDULED,
        scheduledDate: LocalDate? = LocalDate.of(2027, 3, 10),
        revision: Long = 1L,
        updatedAt: Long = 2000L,
        originDeviceId: String = devA,
        vector: Map<String, Long> = mapOf(originDeviceId to revision),
    ): AgendaEventEntity = AgendaEventEntity(
        id = id,
        patientId = "p1",
        origin = AgendaEventOrigin.MANUAL_REMINDER.name,
        category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP.name,
        status = status.name,
        scheduledDate = scheduledDate,
        createdAt = 1000L,
        updatedAt = updatedAt,
        revision = revision,
        originDeviceId = originDeviceId,
        versionVectorJson = VersionVector.of(vector).toCanonicalJson(),
    )

    private fun sampleProfile(id: String): PatientProfileEntity = PatientProfileEntity(
        id = id,
        displayName = "Paciente Causal",
        birthDate = LocalDate.of(1968, 5, 10),
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        createdAt = 1000L,
        updatedAt = 1000L,
        revision = 1L,
        originDeviceId = devA,
    )

    private suspend fun withMockDriveOrchestrator(
        block: suspend (DriveSyncOrchestrator, ByteArray) -> Unit,
    ) {
        val server = MockWebServer().apply {
            dispatcher = InMemoryDriveDispatcher()
            start()
        }
        val crypto = VaultCryptoEngine(pbkdf2Iterations = 1_000, allowReducedIterationsForTesting = true)
        val syncDek = crypto.generateSyncDek()
        try {
            val client = DriveAppDataClient(OkHttpClient(), baseUrl = server.url("/").toString())
            val orchestrator = DriveSyncOrchestrator(client, crypto, resolver, clock = { nowMs })
            block(orchestrator, syncDek)
        } finally {
            syncDek.fill(0)
            server.shutdown()
        }
    }

    private class InMemoryDriveDispatcher : Dispatcher() {
        private data class StoredFile(val id: String, val name: String, val content: ByteArray)
        private val filesById = ConcurrentHashMap<String, StoredFile>()
        private val idSeq = AtomicInteger(1)
        private val json = Json { ignoreUnknownKeys = true }

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path ?: return MockResponse().setResponseCode(404)
            val method = request.method ?: "GET"
            return when {
                method == "GET" && path.startsWith("/drive/v3/files?") -> {
                    val files = filesById.values.map { DriveAppDataFile(id = it.id, name = it.name) }
                    MockResponse().setResponseCode(200).setBody("""{"files":${json.encodeToString(files)}}""")
                }
                method == "GET" && path.startsWith("/drive/v3/files/") && path.contains("alt=media") -> {
                    val fileId = path.substringAfter("/drive/v3/files/").substringBefore("?")
                    val file = filesById[fileId] ?: return MockResponse().setResponseCode(404)
                    MockResponse().setResponseCode(200).setBody(Buffer().write(file.content))
                }
                method == "POST" && path.startsWith("/upload/drive/v3/files") -> handleUpload(request, null)
                method == "PATCH" && path.startsWith("/upload/drive/v3/files/") -> {
                    val fileId = path.substringAfter("/upload/drive/v3/files/").substringBefore("?")
                    handleUpload(request, fileId)
                }
                method == "DELETE" && path.startsWith("/drive/v3/files/") -> {
                    val fileId = path.substringAfter("/drive/v3/files/").substringBefore("?")
                    filesById.remove(fileId)
                    MockResponse().setResponseCode(204)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        private fun handleUpload(request: RecordedRequest, existingFileId: String?): MockResponse {
            val contentType = request.getHeader("Content-Type") ?: ""
            val boundary = contentType.substringAfter("boundary=", missingDelimiterValue = "")
            val bodyString = String(request.body.readByteArray(), StandardCharsets.UTF_8)
            val parts = bodyString.split("--$boundary").filter { it.contains("Content-Type:") }
            val metadataPart = parts.getOrNull(0)?.substringAfter("\r\n\r\n")?.trim() ?: "{}"
            val fileName = Regex(""""name"\s*:\s*"([^"]+)"""").find(metadataPart)?.groupValues?.get(1) ?: "unknown.enc"
            val secondPartHeaderEnd = parts[1].indexOf("\r\n\r\n")
            val contentBytes = parts[1].substring(secondPartHeaderEnd + 4).removeSuffix("\r\n").toByteArray(StandardCharsets.UTF_8)
            val fileId = existingFileId ?: "drive-file-${idSeq.getAndIncrement()}"
            filesById[fileId] = StoredFile(id = fileId, name = fileName, content = contentBytes)
            return MockResponse().setResponseCode(200).setBody(json.encodeToString(DriveAppDataFile(id = fileId, name = fileName)))
        }
    }
}
