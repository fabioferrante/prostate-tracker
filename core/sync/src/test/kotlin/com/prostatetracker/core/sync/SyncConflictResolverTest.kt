package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PsaUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class SyncConflictResolverTest {

    private val resolver = SyncConflictResolver(idGenerator = { "conflict-fixed-id" })

    @Test
    fun `TC-057 divergent edits on same PsaExamEntity preserve local version and log PENDING_USER_REVIEW conflict without silent LWW`() {
        val sharedExamId = "exam-uuid-057"
        val localExam = sampleExam(
            id = sharedExamId,
            psaTotal = BigDecimal("3.40"),
            notes = "Editado no dispositivo A",
            revision = 2L,
            updatedAt = 2_000L,
            hlc = "2026-12-06T10:00:00Z-0001-devA",
            originDeviceId = "device-A",
        )
        // Remoto tem timestamp e revisão MAIORES — LWW silencioso sobrescreveria local, o que é PROIBIDO!
        val remoteExam = sampleExam(
            id = sharedExamId,
            psaTotal = BigDecimal("3.85"),
            notes = "Editado no dispositivo B",
            revision = 5L,
            updatedAt = 9_000L,
            hlc = "2026-12-06T12:00:00Z-0001-devB",
            originDeviceId = "device-B",
        )

        val decision = resolver.resolvePsaExam(
            local = localExam,
            remote = remoteExam,
            nowEpochMs = 10_000L,
        )

        assertTrue(
            "Conflito divergente deve retornar PreserveLocalAndLogConflict",
            decision is SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict,
        )
        val preserved = decision as SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict
        assertEquals(BigDecimal("3.40"), preserved.localExam.psaTotalNgMl)
        assertEquals("Editado no dispositivo A", preserved.localExam.notes)

        val log = preserved.conflictLog
        assertEquals("conflict-fixed-id", log.id)
        assertEquals(SyncConflictResolver.ENTITY_TYPE_PSA_EXAM, log.entityType)
        assertEquals(sharedExamId, log.entityId)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, log.resolutionStatus)
        assertEquals("PENDING_USER_REVIEW", log.resolutionStatus)
        assertEquals(SyncConflictResolver.REASON_CONCURRENT_CLINICAL_EDIT, log.conflictReason)
        assertEquals(10_000L, log.detectedAt)
        assertTrue(log.localPayloadJson.contains("3.40"))
        assertTrue(log.remotePayloadJson.contains("3.85"))
    }

    @Test
    fun `TC-058 oncology fail-safe rule forces true over false for ALL 5 oncology flags regardless of causality`() {
        val baseOlder = sampleProfile(
            displayName = "Nome Antigo",
            revision = 1L,
            updatedAt = 1_000L,
            hlc = "2026-12-06T08:00:00Z-0001-devA",
            originDeviceId = "device-A",
        )
        val baseNewer = sampleProfile(
            displayName = "Nome Novo",
            revision = 9L,
            updatedAt = 9_000L,
            hlc = "2026-12-06T18:00:00Z-0001-devB",
            originDeviceId = "device-B",
        )

        val flagCases: List<Pair<String, (PatientProfileEntity, Boolean) -> PatientProfileEntity>> = listOf(
            "hasPriorProstateCancerDiagnosis" to { p, v -> p.copy(hasPriorProstateCancerDiagnosis = v) },
            "onActiveSurveillance" to { p, v -> p.copy(onActiveSurveillance = v) },
            "hasPriorRadicalProstatectomy" to { p, v -> p.copy(hasPriorRadicalProstatectomy = v) },
            "hasPriorProstateRadiotherapy" to { p, v -> p.copy(hasPriorProstateRadiotherapy = v) },
            "onAndrogenDeprivationTherapy" to { p, v -> p.copy(onAndrogenDeprivationTherapy = v) },
        )

        for ((flagName, setter) in flagCases) {
            // Direção 1: local (mais antigo) = true, remote (mais novo) = false -> true DEVE vencer!
            val localTrueRemoteFalse = resolver.resolvePatientProfile(
                local = setter(baseOlder, true),
                remote = setter(baseNewer, false),
            )
            assertNotNull(localTrueRemoteFalse)
            assertTrue("Fail-safe deveria ativar para $flagName (local=true, remote=false)", localTrueRemoteFalse!!.oncologyFailSafeTriggered)
            assertEquals("Campo descritivo segue mais novo", "Nome Novo", localTrueRemoteFalse.mergedProfile.displayName)
            assertFlagTrue(localTrueRemoteFalse.mergedProfile, flagName)

            // Direção 2: local (mais novo) = false, remote (mais antigo) = true -> true DEVE vencer!
            val localFalseRemoteTrue = resolver.resolvePatientProfile(
                local = setter(baseNewer, false),
                remote = setter(baseOlder, true),
            )
            assertNotNull(localFalseRemoteTrue)
            assertTrue("Fail-safe deveria ativar para $flagName (local=false, remote=true)", localFalseRemoteTrue!!.oncologyFailSafeTriggered)
            assertEquals("Campo descritivo segue mais novo", "Nome Novo", localFalseRemoteTrue.mergedProfile.displayName)
            assertFlagTrue(localFalseRemoteTrue.mergedProfile, flagName)
        }
    }

    @Test
    fun `clean merge combines distinct exam UUIDs without conflicts and respects deterministic tombstones`() {
        val localExamA = sampleExam(
            id = "exam-uuid-A",
            psaTotal = BigDecimal("1.50"),
            originDeviceId = "device-A",
        )
        val localDeletedTarget = sampleExam(
            id = "exam-uuid-deleted",
            psaTotal = BigDecimal("2.10"),
            revision = 1L,
            updatedAt = 1_000L,
            hlc = "2026-12-06T09:00:00Z-0001-devA",
            originDeviceId = "device-A",
        )
        val remoteDeletedTarget = localDeletedTarget.copy(
            deletedAt = 3_000L,
            updatedAt = 3_000L,
            revision = 2L,
            hlcTimestamp = "2026-12-06T10:00:00Z-0001-devB",
            originDeviceId = "device-B",
        )
        val remoteExamB = sampleExam(
            id = "exam-uuid-B",
            psaTotal = BigDecimal("2.80"),
            originDeviceId = "device-B",
        )

        val result = resolver.mergeBundles(
            localProfile = sampleProfile(),
            remoteProfile = sampleProfile(),
            localExams = listOf(localExamA, localDeletedTarget),
            remoteExams = listOf(remoteExamB, remoteDeletedTarget),
            nowEpochMs = 5_000L,
        )

        assertFalse(result.oncologyFailSafeTriggered)
        assertTrue("Merge limpo não deve gerar conflitos", result.conflicts.isEmpty())
        assertEquals(3, result.resolvedExams.size)

        val byId = result.resolvedExams.associateBy { it.id }
        assertNotNull(byId["exam-uuid-A"])
        assertNotNull(byId["exam-uuid-B"])
        assertEquals(
            "Tombstone linear deve propagar e não ressuscitar registro apagado",
            3_000L,
            byId["exam-uuid-deleted"]?.deletedAt,
        )
    }

    @Test
    fun `tombstone vs concurrent edit preserves edited exam and logs PENDING_USER_REVIEW conflict`() {
        val localEdited = sampleExam(
            id = "exam-uuid-tombstone-conflict",
            psaTotal = BigDecimal("4.20"),
            notes = "Valor corrigido offline",
            revision = 2L,
            updatedAt = 4_000L,
            hlc = "2026-12-06T11:00:00Z-0001-devA",
            originDeviceId = "device-A",
        )
        val remoteDeleted = sampleExam(
            id = "exam-uuid-tombstone-conflict",
            psaTotal = BigDecimal("3.90"),
            notes = null,
            revision = 2L,
            updatedAt = 3_500L,
            deletedAt = 3_500L,
            hlc = "2026-12-06T10:30:00Z-0001-devB",
            originDeviceId = "device-B",
        )

        val decision = resolver.resolvePsaExam(localEdited, remoteDeleted, nowEpochMs = 6_000L)
        assertTrue(decision is SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict)
        val preserved = decision as SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict
        assertEquals(null, preserved.localExam.deletedAt)
        assertEquals(BigDecimal("4.20"), preserved.localExam.psaTotalNgMl)
        assertEquals(SyncConflictResolver.STATUS_PENDING_USER_REVIEW, preserved.conflictLog.resolutionStatus)
        assertEquals("PENDING_USER_REVIEW", preserved.conflictLog.resolutionStatus)
        assertEquals(SyncConflictResolver.REASON_TOMBSTONE_VS_EDIT, preserved.conflictLog.conflictReason)
    }

    private fun assertFlagTrue(profile: PatientProfileEntity, flagName: String) {
        val value = when (flagName) {
            "hasPriorProstateCancerDiagnosis" -> profile.hasPriorProstateCancerDiagnosis
            "onActiveSurveillance" -> profile.onActiveSurveillance
            "hasPriorRadicalProstatectomy" -> profile.hasPriorRadicalProstatectomy
            "hasPriorProstateRadiotherapy" -> profile.hasPriorProstateRadiotherapy
            "onAndrogenDeprivationTherapy" -> profile.onAndrogenDeprivationTherapy
            else -> error("Unknown flag $flagName")
        }
        assertTrue("Flag oncológica $flagName DEVE permanecer true após merge Fail-Safe", value)
    }

    private fun sampleProfile(
        displayName: String = "Paciente Sintético",
        revision: Long = 1L,
        updatedAt: Long = 1_000L,
        hlc: String = "2026-12-06T08:00:00Z-0001-devA",
        originDeviceId: String = "device-A",
    ): PatientProfileEntity = PatientProfileEntity(
        id = "patient-uuid-001",
        displayName = displayName,
        birthDate = LocalDate.of(1965, 5, 10),
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        createdAt = 1_000L,
        updatedAt = updatedAt,
        revision = revision,
        hlcTimestamp = hlc,
        originDeviceId = originDeviceId,
    )

    private fun sampleExam(
        id: String,
        psaTotal: BigDecimal,
        notes: String? = null,
        revision: Long = 1L,
        updatedAt: Long = 1_000L,
        deletedAt: Long? = null,
        hlc: String = "2026-12-06T08:00:00Z-0001-devA",
        originDeviceId: String = "device-A",
    ): PsaExamEntity = PsaExamEntity(
        id = id,
        patientId = "patient-uuid-001",
        collectionDate = LocalDate.of(2026, 11, 20),
        originalUnit = PsaUnit.NG_ML,
        psaTotalOriginal = psaTotal,
        psaTotalNgMl = psaTotal,
        calibrationStandard = CalibrationStandard.WHO_96_670,
        notes = notes,
        createdAt = 1_000L,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlc,
        originDeviceId = originDeviceId,
    )
}
