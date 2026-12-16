package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.ClinicalConditionEntity
import com.prostatetracker.core.database.entity.ComplementaryExamEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.MedicationRecordEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PreAnalyticalInterferenceEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.model.agenda.VersionVector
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bateria de auditoria ponta a ponta dos Cenários A–F de sincronização E2EE, Dual-Wrap,
 * recuperação pós-limpeza de dados (rebind canônico de FKs), desconexão/reconexão,
 * falhas de rede/revogação OAuth e integridade criptográfica.
 */
class SyncRecoveryEndToEndAuditTest {

    private lateinit var server: MockWebServer
    private lateinit var fakeDrive: InMemoryDriveDispatcher
    private lateinit var driveClient: DriveAppDataClient
    private lateinit var cryptoEngine: VaultCryptoEngine
    private lateinit var orchestrator: DriveSyncOrchestrator

    @Before
    fun setUp() {
        fakeDrive = InMemoryDriveDispatcher()
        server = MockWebServer().apply {
            dispatcher = fakeDrive
            start()
        }
        driveClient = DriveAppDataClient(
            okHttpClient = OkHttpClient(),
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
        cryptoEngine = VaultCryptoEngine()
        orchestrator = DriveSyncOrchestrator(
            driveClient = driveClient,
            vaultCryptoEngine = cryptoEngine,
            conflictResolver = SyncConflictResolver(),
            clock = { 1_765_800_000_000L },
            dateProvider = { LocalDate.of(2026, 12, 15) },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `scenarios A to F - full vault creation, first sync, clean reinstall restore, reconnect idempotency and integrity`() =
        runTest {
            val token = "oauth-session-token-valid"
            val passphrase = "CofreSeguro!2026".toCharArray()
            val originalDek = cryptoEngine.generateSyncDek()
            val recoveryKey = cryptoEngine.generateRecoveryKey()

            try {
                // === CENÁRIO A: Conexão inicial + escopo drive.appdata + criação do cofre Dual-Wrap ===
                assertEquals(
                    "https://www.googleapis.com/auth/drive.appdata",
                    DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE,
                )
                assertTrue(orchestrator.inspectRemoteVault(token) is RemoteVaultInspection.Empty)

                val header = cryptoEngine.createDualWrapHeader(
                    syncDek = originalDek,
                    passphrase = passphrase.copyOf(),
                    recoveryKey = recoveryKey.copyOf(),
                )
                val headerUpload = orchestrator.uploadVaultHeader(token, header)
                assertTrue(headerUpload is SyncResult.Success)
                assertTrue(orchestrator.inspectRemoteVault(token) is RemoteVaultInspection.HasDualWrapHeader)

                // === CENÁRIO B: Primeira sincronização com conjunto sintético completo ===
                val deviceA = "install-uuid-device-A"
                val originalProfile = PatientProfileEntity(
                    id = "patient-uuid-original-A",
                    displayName = "Paciente Sintetico A",
                    birthDate = LocalDate.of(1962, 5, 20),
                    guidelineProfile = GuidelineProfile.EAU_2026,
                    createdAt = 1_000L,
                    updatedAt = 2_000L,
                    revision = 1L,
                    originDeviceId = deviceA,
                )
                val lab = LaboratoryEntity(
                    id = "lab-1",
                    name = "Lab Sintetico",
                    normalizedName = "lab sintetico",
                    createdAt = 1_000L,
                    updatedAt = 2_000L,
                )
                val exam1 = PsaExamEntity(
                    id = "exam-1",
                    patientId = originalProfile.id,
                    laboratoryId = lab.id,
                    collectionDate = LocalDate.of(2026, 4, 10),
                    originalUnit = PsaUnit.NG_ML,
                    psaTotalOriginal = BigDecimal("1.85"),
                    psaTotalNgMl = BigDecimal("1.85"),
                    calibrationStandard = CalibrationStandard.WHO_96_670,
                    createdAt = 1_000L,
                    updatedAt = 2_000L,
                    revision = 1L,
                    originDeviceId = deviceA,
                )
                val exam2 = PsaExamEntity(
                    id = "exam-2",
                    patientId = originalProfile.id,
                    laboratoryId = lab.id,
                    collectionDate = LocalDate.of(2026, 10, 15),
                    originalUnit = PsaUnit.NG_ML,
                    psaTotalOriginal = BigDecimal("2.15"),
                    psaTotalNgMl = BigDecimal("2.15"),
                    calibrationStandard = CalibrationStandard.WHO_96_670,
                    createdAt = 1_500L,
                    updatedAt = 2_500L,
                    revision = 1L,
                    originDeviceId = deviceA,
                )
                val med = MedicationRecordEntity(
                    id = "med-1",
                    patientId = originalProfile.id,
                    medicationClass = "FIVE_ARI_FINASTERIDE",
                    medicationName = "Finasterida 5mg",
                    startDate = LocalDate.of(2026, 1, 1),
                    createdAt = 1_000L,
                    updatedAt = 2_000L,
                )
                val condition = ClinicalConditionEntity(
                    id = "cond-1",
                    patientId = originalProfile.id,
                    conditionType = "BPH",
                    onsetDate = LocalDate.of(2025, 3, 1),
                    createdAt = 1_000L,
                    updatedAt = 2_000L,
                )
                val interference = PreAnalyticalInterferenceEntity(
                    id = "int-1",
                    examId = exam2.id,
                    interferenceType = InterferenceType.VIGOROUS_CYCLING_LT_48H,
                    hoursBeforeCollection = 18,
                    createdAt = 1_500L,
                    updatedAt = 2_500L,
                )
                val compExam = ComplementaryExamEntity(
                    id = "comp-1",
                    patientId = originalProfile.id,
                    examType = "MULTIPARAMETRIC_MRI",
                    examDate = LocalDate.of(2026, 9, 1),
                    prostateVolumeCc = BigDecimal("38.5"),
                    piradsScore = 2,
                    createdAt = 1_200L,
                    updatedAt = 2_200L,
                )
                val agendaEvent = AgendaEventEntity(
                    id = "agenda-1",
                    patientId = originalProfile.id,
                    origin = AgendaEventOrigin.MANUAL_REMINDER.name,
                    category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP.name,
                    status = AgendaEventStatus.SCHEDULED.name,
                    scheduledDate = LocalDate.of(2027, 4, 15),
                    title = "PSA Anual",
                    createdAt = 1_500L,
                    updatedAt = 2_500L,
                    revision = 1L,
                    originDeviceId = deviceA,
                    versionVectorJson = VersionVector.EMPTY.increment(deviceA).toCanonicalJson(),
                )
                val agendaAudit = AgendaEventAuditEntity(
                    id = "audit-1",
                    eventId = agendaEvent.id,
                    fromStatus = null,
                    toStatus = AgendaEventStatus.SCHEDULED.name,
                    reason = AgendaStatusReason.CREATED_BY_USER.name,
                    actor = AgendaTransitionActor.USER.name,
                    newScheduledDate = LocalDate.of(2027, 4, 15),
                    occurredAtMs = 2_500L,
                )

                val firstSync = orchestrator.synchronize(
                    accessToken = token,
                    syncDek = originalDek,
                    localProfile = originalProfile,
                    localExams = listOf(exam1, exam2),
                    deviceId = deviceA,
                    localLaboratories = listOf(lab),
                    localMedications = listOf(med),
                    localConditions = listOf(condition),
                    localInterferences = listOf(interference),
                    localComplementaryExams = listOf(compExam),
                    localAgendaEvents = listOf(agendaEvent),
                    localAgendaAuditEntries = listOf(agendaAudit),
                )
                assertTrue("First sync must succeed: ${firstSync.result}", firstSync.result is SyncResult.Success)
                assertEquals(1L, (firstSync.result as SyncResult.Success).manifestRevision)

                // === CENÁRIO C & F: Limpeza de dados / reinstalação + desbloqueio + restauração integral ===
                val deviceB = "install-uuid-device-B-reinstalled"
                val inspection = orchestrator.inspectRemoteVault(token)
                assertTrue(inspection is RemoteVaultInspection.HasDualWrapHeader)
                val remoteHeader = (inspection as RemoteVaultInspection.HasDualWrapHeader).header

                val unlockedDekFromPass = cryptoEngine.unwrapWithPassphrase(remoteHeader, passphrase.copyOf())
                val unlockedDekFromKey = cryptoEngine.unwrapWithRecoveryKey(remoteHeader, recoveryKey.copyOf())
                assertTrue(originalDek.contentEquals(unlockedDekFromPass))
                assertTrue(originalDek.contentEquals(unlockedDekFromKey))

                // Simula onboarding vazio após limpar dados (UUID novo + updatedAt mais recente)
                val freshOnboardingProfile = PatientProfileEntity(
                    id = "patient-uuid-onboarding-B",
                    displayName = "Placeholder Onboarding",
                    birthDate = LocalDate.of(1970, 1, 1),
                    guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                    createdAt = 9_999L,
                    updatedAt = 9_999L,
                    revision = 1L,
                    originDeviceId = deviceB,
                )

                val restoreSync = orchestrator.synchronize(
                    accessToken = token,
                    syncDek = unlockedDekFromPass,
                    localProfile = freshOnboardingProfile,
                    localExams = emptyList(),
                    deviceId = deviceB,
                )
                assertTrue("Restore sync must succeed: ${restoreSync.result}", restoreSync.result is SyncResult.Success)
                val restored = restoreSync.mergeResult!!

                // Valida restauração integral de perfil, contagens, identificadores e integridade de FKs
                assertEquals(originalProfile.id, restored.mergedProfile?.id)
                assertEquals("Paciente Sintetico A", restored.mergedProfile?.displayName)
                assertEquals(GuidelineProfile.EAU_2026, restored.mergedProfile?.guidelineProfile)
                assertEquals(2, restored.resolvedExams.size)
                assertEquals(setOf("exam-1", "exam-2"), restored.resolvedExams.map { it.id }.toSet())
                assertTrue(restored.resolvedExams.all { it.patientId == originalProfile.id })
                assertTrue(restored.resolvedExams.all { it.laboratoryId == lab.id })
                assertEquals(1, restored.resolvedLaboratories.size)
                assertEquals(1, restored.resolvedMedications.size)
                assertEquals(originalProfile.id, restored.resolvedMedications.first().patientId)
                assertEquals(1, restored.resolvedConditions.size)
                assertEquals(originalProfile.id, restored.resolvedConditions.first().patientId)
                assertEquals(1, restored.resolvedInterferences.size)
                assertEquals(exam2.id, restored.resolvedInterferences.first().examId)
                assertEquals(1, restored.resolvedComplementaryExams.size)
                assertEquals(originalProfile.id, restored.resolvedComplementaryExams.first().patientId)
                assertEquals(1, restored.resolvedAgendaEvents.size)
                assertEquals(originalProfile.id, restored.resolvedAgendaEvents.first().patientId)
                assertEquals(1, restored.resolvedAgendaAuditEntries.size)
                assertEquals(agendaEvent.id, restored.resolvedAgendaAuditEntries.first().eventId)
                assertTrue(restored.conflicts.isEmpty())

                // === CENÁRIO D: Desconexão e reconexão idempotente (zero duplicação) ===
                val reconnectSync = orchestrator.synchronize(
                    accessToken = token,
                    syncDek = unlockedDekFromKey,
                    localProfile = restored.mergedProfile,
                    localExams = restored.resolvedExams,
                    deviceId = deviceB,
                    localLaboratories = restored.resolvedLaboratories,
                    localMedications = restored.resolvedMedications,
                    localConditions = restored.resolvedConditions,
                    localInterferences = restored.resolvedInterferences,
                    localComplementaryExams = restored.resolvedComplementaryExams,
                    localAgendaEvents = restored.resolvedAgendaEvents,
                    localAgendaAuditEntries = restored.resolvedAgendaAuditEntries,
                )
                assertTrue(reconnectSync.result is SyncResult.Success)
                val reconnected = reconnectSync.mergeResult!!
                assertEquals(2, reconnected.resolvedExams.size)
                assertEquals(1, reconnected.resolvedAgendaEvents.size)
                assertEquals(1, reconnected.resolvedAgendaAuditEntries.size)
                assertTrue(reconnected.conflicts.isEmpty())

                // === CENÁRIO E: Revogação OAuth (401) + Falha de rede (503) preservam dados locais ===
                fakeDrive.forcedErrorHttpCode = 401
                val revokedOutcome = orchestrator.synchronize(
                    accessToken = "revoked-token",
                    syncDek = unlockedDekFromPass,
                    localProfile = reconnected.mergedProfile,
                    localExams = reconnected.resolvedExams,
                    deviceId = deviceB,
                )
                assertTrue(revokedOutcome.result is SyncResult.AuthRequired)

                fakeDrive.forcedErrorHttpCode = 503
                val transientOutcome = orchestrator.synchronize(
                    accessToken = token,
                    syncDek = unlockedDekFromPass,
                    localProfile = reconnected.mergedProfile,
                    localExams = reconnected.resolvedExams,
                    deviceId = deviceB,
                )
                assertTrue(transientOutcome.result is SyncResult.TransientFailure)
                fakeDrive.forcedErrorHttpCode = null

                // Valida integridade criptográfica: chave errada rejeitada com AEAD_BAD_TAG
                val wrongDek = cryptoEngine.generateSyncDek()
                try {
                    val wrongKeyPull = orchestrator.pullLatestSnapshot(token, wrongDek)
                    assertTrue(wrongKeyPull is PullSnapshotResult.PermanentError)
                    assertEquals(
                        DriveSyncOrchestrator.ERROR_CODE_AEAD_TAMPERED,
                        (wrongKeyPull as PullSnapshotResult.PermanentError).code,
                    )
                } finally {
                    wrongDek.fill(0)
                }
            } finally {
                originalDek.fill(0)
                passphrase.fill('\u0000')
                recoveryKey.fill('\u0000')
            }
        }

    private class InMemoryDriveDispatcher : Dispatcher() {
        data class StoredFile(val id: String, val name: String, val content: ByteArray)
        val filesById = ConcurrentHashMap<String, StoredFile>()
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
                    val files = filesById.values.map { DriveAppDataFile(id = it.id, name = it.name, modifiedTime = "2026-12-15T20:00:00Z") }
                    MockResponse().setResponseCode(200).setBody("""{"files":${json.encodeToString(files)}}""")
                }
                method == "GET" && path.startsWith("/drive/v3/files/") && path.contains("alt=media") -> {
                    val fileId = path.substringAfter("/drive/v3/files/").substringBefore("?")
                    val file = filesById[fileId] ?: return MockResponse().setResponseCode(404)
                    MockResponse().setResponseCode(200).setBody(Buffer().write(file.content))
                }
                method == "POST" && path.startsWith("/upload/drive/v3/files") -> handleMultipart(request, null)
                method == "PATCH" && path.startsWith("/upload/drive/v3/files/") -> {
                    handleMultipart(request, path.substringAfter("/upload/drive/v3/files/").substringBefore("?"))
                }
                method == "DELETE" && path.startsWith("/drive/v3/files/") -> {
                    filesById.remove(path.substringAfter("/drive/v3/files/").substringBefore("?"))
                    MockResponse().setResponseCode(204)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        private fun handleMultipart(request: RecordedRequest, existingFileId: String?): MockResponse {
            val boundary = (request.getHeader("Content-Type") ?: "").substringAfter("boundary=", "")
            val bodyString = String(request.body.readByteArray(), StandardCharsets.UTF_8)
            val parts = bodyString.split("--$boundary").filter { it.contains("Content-Type:") }
            val metadataPart = parts.getOrNull(0)?.substringAfter("\r\n\r\n")?.trim() ?: "{}"
            val fileName = Regex(""""name"\s*:\s*"([^"]+)"""").find(metadataPart)?.groupValues?.get(1) ?: "unknown"
            val secondPartHeaderEnd = parts[1].indexOf("\r\n\r\n")
            val contentBytes = parts[1].substring(secondPartHeaderEnd + 4).removeSuffix("\r\n").toByteArray(StandardCharsets.UTF_8)
            val fileId = existingFileId ?: "drive-file-${idSeq.getAndIncrement()}"
            filesById[fileId] = StoredFile(fileId, fileName, contentBytes)
            val dto = DriveAppDataFile(id = fileId, name = fileName, modifiedTime = "2026-12-15T20:00:00Z")
            return MockResponse().setResponseCode(200).setBody(json.encodeToString(dto))
        }
    }
}
