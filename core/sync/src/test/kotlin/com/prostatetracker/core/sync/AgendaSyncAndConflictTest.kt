package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AgendaSyncAndConflictTest {

    private val resolver = SyncConflictResolver()
    private val nowMs = 1_796_800_000_000L

    @Test
    fun tb032VaultBackupBundleSchemaV2SerializesAgendaEventsAndAuditEntriesRoundTrip() {
        val event = sampleAgendaEntity(id = "ev-sync-1", status = AgendaEventStatus.SCHEDULED)
        val audit = sampleAudit(id = "aud-sync-1", eventId = "ev-sync-1", occurredAtMs = nowMs)
        val bundle = VaultBackupBundle(
            profileUuid = "p1",
            exportedAt = nowMs,
            deviceId = "dev-1",
            agendaEvents = listOf(event.toSyncRecord()),
            agendaAuditEntries = listOf(audit.toSyncRecord()),
        )
        assertEquals(3, bundle.schemaVersion)
        val encoded = DriveAppDataClient.defaultJson.encodeToString(bundle)
        val decoded = DriveAppDataClient.defaultJson.decodeFromString<VaultBackupBundle>(encoded)
        assertEquals(3, decoded.schemaVersion)
        assertEquals(1, decoded.agendaEvents.size)
        assertEquals("ev-sync-1", decoded.agendaEvents.first().id)
        assertEquals(1, decoded.agendaAuditEntries.size)
        assertEquals("aud-sync-1", decoded.agendaAuditEntries.first().id)
    }

    @Test
    fun tb036AndB2Info01LegacySchemaV1BundleDecodesAndPreservesLocalAgendaEvents() {
        val legacyJson = """
            {
                "schemaVersion": 1,
                "profileUuid": "p1",
                "exportedAt": 1700000000000,
                "deviceId": "dev-old",
                "psaExams": []
            }
        """.trimIndent()
        val decoded = DriveAppDataClient.defaultJson.decodeFromString<VaultBackupBundle>(legacyJson)
        assertEquals(1, decoded.schemaVersion)
        assertTrue(decoded.agendaEvents.isEmpty())
        assertTrue(decoded.agendaAuditEntries.isEmpty())

        val localEvent = sampleAgendaEntity(id = "ev-local-1", status = AgendaEventStatus.SCHEDULED)
        val merged = resolver.mergeAgendaEvents(
            local = listOf(localEvent),
            remote = emptyList(),
            remoteSchemaVersion = decoded.schemaVersion,
            nowEpochMs = nowMs,
        )
        assertEquals(1, merged.resolvedEvents.size)
        assertEquals("ev-local-1", merged.resolvedEvents.first().id)
        assertTrue(merged.conflicts.isEmpty())
    }

    @Test
    fun tb033NonConflictingEditsAndAuditSetUnionMergeCleanly() {
        val localOnly = sampleAgendaEntity(id = "ev-a", originDeviceId = "dev-a")
        val remoteOnly = sampleAgendaEntity(id = "ev-b", originDeviceId = "dev-b")
        val merged = resolver.mergeAgendaEvents(
            local = listOf(localOnly),
            remote = listOf(remoteOnly),
            nowEpochMs = nowMs,
        )
        assertEquals(setOf("ev-a", "ev-b"), merged.resolvedEvents.map { it.id }.toSet())
        assertTrue(merged.conflicts.isEmpty())

        val audit1 = sampleAudit("aud-1", "ev-a", 1000L)
        val audit2 = sampleAudit("aud-2", "ev-b", 2000L)
        val mergedAudits = resolver.mergeAgendaAuditEntries(
            local = listOf(audit1),
            remote = listOf(audit1, audit2),
        )
        assertEquals(listOf("aud-1", "aud-2"), mergedAudits.map { it.id })
    }

    @Test
    fun tb034ConcurrentUserEditsAndDivergentTerminalsLogConflictWithoutSilentLww() {
        // Caso 1: SCHEDULED 10/01 (dev-a) vs SCHEDULED 25/01 (dev-b)
        val localSched = sampleAgendaEntity(
            id = "ev-1",
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 1, 10),
            originDeviceId = "dev-a",
            revision = 2L,
            versionVectorJson = """{"dev-a":2}""",
        )
        val remoteSched = localSched.copy(
            scheduledDate = LocalDate.of(2027, 1, 25),
            originDeviceId = "dev-b",
            revision = 2L,
            versionVectorJson = """{"dev-a":1,"dev-b":1}""",
        )
        val res1 = resolver.mergeAgendaEvents(listOf(localSched), listOf(remoteSched), nowEpochMs = nowMs, localDeviceId = "dev-a")
        assertEquals(1, res1.conflicts.size)
        assertEquals(SyncConflictResolver.ENTITY_TYPE_AGENDA_EVENT, res1.conflicts.first().entityType)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, res1.conflicts.first().resolutionStatus)
        assertEquals(1, res1.conflictAudits.size)
        assertEquals(AgendaStatusReason.SYNC_CONFLICT_DETECTED.name, res1.conflictAudits.first().reason)

        // Resolução explícita em T15 escolhendo versão remota
        val (chosen, resolveAudit) = resolver.resolveAgendaConflictSelection(
            conflictLog = res1.conflicts.first(),
            keepLocal = false,
            resolvedAtEpochMs = nowMs,
            localDeviceId = "dev-a",
        )
        assertEquals(LocalDate.of(2027, 1, 25), chosen.scheduledDate)
        assertEquals(3L, chosen.revision)
        assertEquals("""{"dev-a":3,"dev-b":1}""", chosen.versionVectorJson)
        assertEquals(AgendaStatusReason.SYNC_CONFLICT_RESOLVED_BY_USER.name, resolveAudit.reason)
        assertEquals(AgendaTransitionActor.USER.name, resolveAudit.actor)

        // Caso 2: Terminais divergentes COMPLETED vs CANCELLED
        val localComp = sampleAgendaEntity(
            id = "ev-2",
            status = AgendaEventStatus.COMPLETED,
            originDeviceId = "dev-a",
            revision = 3L,
            versionVectorJson = """{"dev-a":3}""",
        )
        val remoteCanc = localComp.copy(
            status = AgendaEventStatus.CANCELLED.name,
            originDeviceId = "dev-b",
            revision = 3L,
            versionVectorJson = """{"dev-a":1,"dev-b":2}""",
        )
        val res2 = resolver.mergeAgendaEvents(listOf(localComp), listOf(remoteCanc), nowEpochMs = nowMs, localDeviceId = "dev-a")
        assertEquals(1, res2.conflicts.size)
        assertEquals(SyncConflictResolver.REASON_AGENDA_DIVERGENT_TERMINAL, res2.conflicts.first().conflictReason)

        // Caso 3 (D-B31-03): SCHEDULED vs SNOOZED com mesma scheduledDate ->
        // sequencial (V_L < V_R) faz fast-forward; concorrente (V_L || V_R) abre conflito explícito!
        val snoozedSequential = localSched.copy(
            status = AgendaEventStatus.SNOOZED.name,
            snoozedUntilEpochMs = nowMs + 86_400_000L,
            originDeviceId = "dev-b",
            revision = 3L,
            versionVectorJson = """{"dev-a":2,"dev-b":1}""",
        )
        val res3Seq = resolver.mergeAgendaEvents(listOf(localSched), listOf(snoozedSequential), nowEpochMs = nowMs, localDeviceId = "dev-a")
        assertTrue(res3Seq.conflicts.isEmpty())
        assertEquals(AgendaEventStatus.SNOOZED.name, res3Seq.resolvedEvents.first().status)

        val snoozedConcurrent = snoozedSequential.copy(
            versionVectorJson = """{"dev-a":1,"dev-b":1}""",
        )
        val res3Conc = resolver.mergeAgendaEvents(listOf(localSched), listOf(snoozedConcurrent), nowEpochMs = nowMs, localDeviceId = "dev-a")
        assertEquals(1, res3Conc.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, res3Conc.conflicts.first().resolutionStatus)
    }

    @Test
    fun tb035OncologyBlockedAlwaysPrevailsOverScheduled() {
        val localSched = sampleAgendaEntity(
            id = "ev-1",
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 1, 10),
            originDeviceId = "dev-a",
            revision = 5L,
        )
        val remoteBlocked = localSched.copy(
            status = AgendaEventStatus.BLOCKED.name,
            scheduledDate = null,
            statusChangeReason = AgendaStatusReason.BLOCKED_ONCOLOGY_GATE.name,
            originDeviceId = "dev-b",
            revision = 2L,
        )
        val res = resolver.mergeAgendaEvents(listOf(localSched), listOf(remoteBlocked), nowEpochMs = nowMs)
        assertTrue(res.conflicts.isEmpty())
        assertEquals(AgendaEventStatus.BLOCKED.name, res.resolvedEvents.first().status)
        assertEquals(AgendaStatusReason.BLOCKED_ONCOLOGY_GATE.name, res.resolvedEvents.first().statusChangeReason)
    }

    @Test
    fun tb037CorruptedRemoteRecordIsRejectedByValidation() {
        val valid = sampleAgendaEntity(id = "ev-ok", status = AgendaEventStatus.SCHEDULED).toSyncRecord()
        assertTrue(valid.validateForImport())

        // SCHEDULED sem scheduledDateIso
        val missingDate = valid.copy(scheduledDateIso = null)
        assertFalse(missingDate.validateForImport())

        // Data ISO inválida
        val badDate = valid.copy(scheduledDateIso = "2027-99-99")
        assertFalse(badDate.validateForImport())

        // Enum desconhecido
        val badStatus = valid.copy(status = "INVENTED_STATE")
        assertFalse(badStatus.validateForImport())

        // MANUAL_REMINDER com sourceRuleId preenchido
        val pollutedManual = valid.copy(
            origin = AgendaEventOrigin.MANUAL_REMINDER.name,
            sourceRuleId = "RULE-EAU-001",
        )
        assertFalse(pollutedManual.validateForImport())
    }

    @Test
    fun tb044OfflineDuplicateClinicalSuggestionsWithDistinctUuidsDeduplicateByPrecedence() {
        val fingerprint = "sha256-same-suggestion"
        val devAScheduled = sampleAgendaEntity(
            id = "uuid-a",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 3, 15),
            suggestionFingerprintSha256 = fingerprint,
            createdAt = 2000L,
            originDeviceId = "dev-a",
        )
        val devBPending = sampleAgendaEntity(
            id = "uuid-b",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.PENDING_REVIEW,
            scheduledDate = null,
            suggestionFingerprintSha256 = fingerprint,
            createdAt = 1000L,
            originDeviceId = "dev-b",
        )

        val merged = resolver.mergeAgendaEvents(
            local = listOf(devAScheduled),
            remote = listOf(devBPending),
            nowEpochMs = nowMs,
        )
        assertTrue(merged.conflicts.isEmpty())
        val byId = merged.resolvedEvents.associateBy { it.id }
        assertEquals(AgendaEventStatus.SCHEDULED.name, byId["uuid-a"]?.status)
        assertEquals(AgendaEventStatus.SUPERSEDED.name, byId["uuid-b"]?.status)
        assertEquals("uuid-a", byId["uuid-b"]?.supersededByEventId)
        assertEquals(AgendaStatusReason.DUPLICATE_FINGERPRINT_MERGED.name, byId["uuid-b"]?.statusChangeReason)
        assertEquals(1, merged.deduplicationAudits.size)
        assertEquals(AgendaTransitionActor.SYNC_MERGE.name, merged.deduplicationAudits.first().actor)
    }

    private fun sampleAgendaEntity(
        id: String,
        origin: AgendaEventOrigin = AgendaEventOrigin.MANUAL_REMINDER,
        status: AgendaEventStatus = AgendaEventStatus.SCHEDULED,
        scheduledDate: LocalDate? = LocalDate.of(2027, 2, 1),
        suggestionFingerprintSha256: String? = null,
        createdAt: Long = 1000L,
        revision: Long = 1L,
        originDeviceId: String = "dev-1",
        versionVectorJson: String = """{"$originDeviceId":$revision}""",
    ): AgendaEventEntity = AgendaEventEntity(
        id = id,
        patientId = "p1",
        origin = origin.name,
        category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP.name,
        status = status.name,
        scheduledDate = scheduledDate,
        suggestionFingerprintSha256 = suggestionFingerprintSha256,
        createdAt = createdAt,
        updatedAt = createdAt + 100L,
        revision = revision,
        originDeviceId = originDeviceId,
        versionVectorJson = versionVectorJson,
    )

    private fun sampleAudit(id: String, eventId: String, occurredAtMs: Long): AgendaEventAuditEntity =
        AgendaEventAuditEntity(
            id = id,
            eventId = eventId,
            fromStatus = null,
            toStatus = AgendaEventStatus.SCHEDULED.name,
            reason = AgendaStatusReason.CREATED_BY_USER.name,
            actor = AgendaTransitionActor.USER.name,
            occurredAtMs = occurredAtMs,
        )

    @Test
    fun auditBaixo01PhysicianDefinedDateWithSourceRuleIdIsRejectedOnImport() {
        val corrupted = SyncAgendaEventRecord(
            id = "ev-phys-bad",
            patientId = "p1",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE.name,
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP.name,
            status = AgendaEventStatus.SCHEDULED.name,
            scheduledDateIso = "2027-02-01",
            sourceRuleId = "RULE-EAU-001",
            createdAt = 1000L,
            updatedAt = 1100L,
            revision = 1L,
            hlcTimestamp = "",
            originDeviceId = "dev-1",
        )
        assertFalse(corrupted.validateForImport())
    }

    @Test
    fun b3Medio01LinearTombstonePropagatesWhileConcurrentDeleteRaisesConflict() {
        val localActiveRev1 = sampleAgendaEntity(
            id = "ev-tomb-1",
            status = AgendaEventStatus.SCHEDULED,
            originDeviceId = "dev-a",
            revision = 1L,
            createdAt = 1000L,
            versionVectorJson = """{"dev-a":1}""",
        )
        val remoteDeletedRev2 = localActiveRev1.copy(
            deletedAt = 5000L,
            updatedAt = 5000L,
            revision = 2L,
            originDeviceId = "dev-b",
            versionVectorJson = """{"dev-a":1,"dev-b":1}""",
        )
        val linearMerge = resolver.mergeAgendaEvents(
            local = listOf(localActiveRev1),
            remote = listOf(remoteDeletedRev2),
            nowEpochMs = nowMs,
            localDeviceId = "dev-a",
        )
        assertTrue(linearMerge.conflicts.isEmpty())
        assertEquals(5000L, linearMerge.resolvedEvents.first().deletedAt)

        // Deleção concorrente (V_L={dev-a:2} vs V_R={dev-a:1, dev-b:1}) -> gera conflito sem LWW silencioso
        val localEditedRev2 = localActiveRev1.copy(
            scheduledDate = LocalDate.of(2027, 4, 15),
            updatedAt = 4500L,
            revision = 2L,
            originDeviceId = "dev-a",
            versionVectorJson = """{"dev-a":2}""",
        )
        val concurrentMerge = resolver.mergeAgendaEvents(
            local = listOf(localEditedRev2),
            remote = listOf(remoteDeletedRev2),
            nowEpochMs = nowMs,
            localDeviceId = "dev-a",
        )
        assertEquals(1, concurrentMerge.conflicts.size)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, concurrentMerge.conflicts.first().resolutionStatus)
    }
}
