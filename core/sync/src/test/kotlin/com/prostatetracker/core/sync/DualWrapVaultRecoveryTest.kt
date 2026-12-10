package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.AEADBadTagException

/**
 * Testes ponta a ponta de recuperação Zero-Knowledge (`DualWrapHeader` / `vault_header.json`)
 * entre dispositivos e após reinstalação limpa.
 */
class DualWrapVaultRecoveryTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var fakeDrive: InMemoryDriveDispatcher
    private lateinit var driveClient: DriveAppDataClient
    private lateinit var cryptoEngine: VaultCryptoEngine
    private lateinit var orchestrator: DriveSyncOrchestrator

    @Before
    fun setUp() {
        fakeDrive = InMemoryDriveDispatcher()
        mockWebServer = MockWebServer().apply {
            dispatcher = fakeDrive
            start()
        }
        driveClient = DriveAppDataClient(
            okHttpClient = OkHttpClient(),
            baseUrl = mockWebServer.url("/").toString(),
        )
        cryptoEngine = VaultCryptoEngine(
            pbkdf2Iterations = 1_000,
            allowReducedIterationsForTesting = true,
        )
        orchestrator = DriveSyncOrchestrator(
            driveClient = driveClient,
            vaultCryptoEngine = cryptoEngine,
            conflictResolver = SyncConflictResolver(),
            clock = { 1_765_000_000_000L },
        )
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `empty remote vault returns Empty and OAuth revocation returns AuthRequired`() = runTest {
        val emptyInspection = orchestrator.inspectRemoteVault("valid-token")
        assertTrue("Cofre vazio deve retornar Empty: $emptyInspection", emptyInspection is RemoteVaultInspection.Empty)

        fakeDrive.forcedErrorHttpCode = 401
        val authInspection = orchestrator.inspectRemoteVault("revoked-token")
        assertTrue(authInspection is RemoteVaultInspection.AuthRequired)
        assertEquals(401, (authInspection as RemoteVaultInspection.AuthRequired).httpCode)
    }

    @Test
    fun `device A uploads DualWrapHeader and E2EE snapshot then device B recovers 100 percent via passphrase or recovery key`() =
        runTest {
            val passphrase = "SenhaForte#Prostate2026"
            val deviceADek = cryptoEngine.generateSyncDek()
            val recoveryKey = cryptoEngine.generateRecoveryKey()

            try {
                // 1. Dispositivo A cria DualWrapHeader com passphrase + recoveryKey e sobe vault_header.json
                val header = cryptoEngine.createDualWrapHeader(
                    syncDek = deviceADek,
                    passphrase = passphrase.toCharArray(),
                    recoveryKey = recoveryKey.copyOf(),
                )
                val headerUpload = orchestrator.uploadVaultHeader(
                    accessToken = "token-device-A",
                    header = header,
                )
                assertTrue("Upload de vault_header.json deve ter sucesso: $headerUpload", headerUpload is SyncResult.Success)

                // Sobe snapshot E2EE completo (perfil + exames + agenda)
                val profile = sampleProfile("Paciente Recuperação E2EE")
                val exam1 = sampleExam("exam-rec-1", BigDecimal("2.15"), LocalDate.of(2026, 6, 10))
                val exam2 = sampleExam("exam-rec-2", BigDecimal("2.40"), LocalDate.of(2026, 11, 20))
                val agendaEvent = sampleAgendaEvent("agenda-rec-1", profile.id, LocalDate.of(2027, 5, 20))

                val bundle = VaultBackupBundle(
                    profileUuid = profile.id,
                    exportedAt = 1_765_000_000_000L,
                    deviceId = "device-A",
                    profile = profile.toSyncRecord(),
                    psaExams = listOf(exam1.toSyncRecord(), exam2.toSyncRecord()),
                    agendaEvents = listOf(agendaEvent.toSyncRecord()),
                )
                val pushResult = orchestrator.pushSnapshot(
                    accessToken = "token-device-A",
                    syncDek = deviceADek,
                    bundle = bundle,
                )
                assertTrue("Push E2EE deve ter sucesso: $pushResult", pushResult is SyncResult.Success)

                // 2. Dispositivo B (reinstalação limpa, sem chave local) inspeciona o Drive -> HasDualWrapHeader
                val inspection = orchestrator.inspectRemoteVault("token-device-B")
                assertTrue(
                    "Dispositivo B deve detectar HasDualWrapHeader: $inspection",
                    inspection is RemoteVaultInspection.HasDualWrapHeader,
                )
                val remoteHeader = (inspection as RemoteVaultInspection.HasDualWrapHeader).header
                assertEquals(header, remoteHeader)

                // 3. Senha incorreta -> AEADBadTagException (rejeitado com segurança)
                try {
                    cryptoEngine.unwrapWithPassphrase(remoteHeader, "SenhaErrada123".toCharArray())
                    fail("Senha errada deve lançar AEADBadTagException")
                } catch (_: AEADBadTagException) {
                    // Comportamento esperado
                }

                // 4. Senha correta -> recupera a mesma SYNC_DEK -> pullLatestSnapshot restaura 100% dos exames e Agenda
                val recoveredByPassphrase = cryptoEngine.unwrapWithPassphrase(remoteHeader, passphrase.toCharArray())
                try {
                    assertArrayEquals(deviceADek, recoveredByPassphrase)
                    val pullPass = orchestrator.pullLatestSnapshot("token-device-B", recoveredByPassphrase)
                    assertTrue("Pull com DEK recuperada por senha deve ter sucesso: $pullPass", pullPass is PullSnapshotResult.Loaded)
                    val loadedPass = pullPass as PullSnapshotResult.Loaded
                    assertEquals("Paciente Recuperação E2EE", loadedPass.bundle.profile?.displayName)
                    assertEquals(2, loadedPass.bundle.psaExams.size)
                    assertEquals(0, BigDecimal("2.15").compareTo(loadedPass.bundle.psaExams[0].toEntity().psaTotalNgMl))
                    assertEquals(0, BigDecimal("2.40").compareTo(loadedPass.bundle.psaExams[1].toEntity().psaTotalNgMl))
                    assertEquals(1, loadedPass.bundle.agendaEvents.size)
                    assertEquals("Retorno Urologia Semestral", loadedPass.bundle.agendaEvents.single().title)
                } finally {
                    recoveredByPassphrase.fill(0)
                }

                // 5. Recovery Key correta -> também recupera a mesma SYNC_DEK e restaura 100% dos dados
                val recoveredByKey = cryptoEngine.unwrapWithRecoveryKey(remoteHeader, recoveryKey.copyOf())
                try {
                    assertArrayEquals(deviceADek, recoveredByKey)
                    val pullKey = orchestrator.pullLatestSnapshot("token-device-B", recoveredByKey)
                    assertTrue("Pull com DEK recuperada por Recovery Key deve ter sucesso: $pullKey", pullKey is PullSnapshotResult.Loaded)
                    val loadedKey = pullKey as PullSnapshotResult.Loaded
                    assertEquals("Paciente Recuperação E2EE", loadedKey.bundle.profile?.displayName)
                    assertEquals(2, loadedKey.bundle.psaExams.size)
                    assertEquals(1, loadedKey.bundle.agendaEvents.size)
                } finally {
                    recoveredByKey.fill(0)
                }
            } finally {
                deviceADek.fill(0)
                recoveryKey.fill('\u0000')
            }
        }

    @Test
    fun `legacy vault without vault_header_json returns LegacyWithoutHeader and resetRemoteVaultAndPush upgrades to recoverable DualWrap vault`() =
        runTest {
            val legacyDek = cryptoEngine.generateSyncDek()
            val newDek = cryptoEngine.generateSyncDek()
            val newRecoveryKey = cryptoEngine.generateRecoveryKey()
            val newPassphrase = "NovaSenhaSegura!2026"

            try {
                // Cofre legado: apenas snapshot + manifest, sem vault_header.json
                val profile = sampleProfile("Paciente Legado")
                val exam = sampleExam("exam-legacy-1", BigDecimal("3.10"), LocalDate.of(2026, 10, 5))
                val legacyBundle = VaultBackupBundle(
                    profileUuid = profile.id,
                    exportedAt = 1_765_000_000_000L,
                    deviceId = "legacy-device",
                    profile = profile.toSyncRecord(),
                    psaExams = listOf(exam.toSyncRecord()),
                )
                val legacyPush = orchestrator.pushSnapshot("valid-token", legacyDek, legacyBundle)
                assertTrue(legacyPush is SyncResult.Success)

                // Inspeção detecta LegacyWithoutHeader
                val legacyInspection = orchestrator.inspectRemoteVault("valid-token")
                assertTrue(
                    "Cofre sem vault_header.json deve retornar LegacyWithoutHeader: $legacyInspection",
                    legacyInspection is RemoteVaultInspection.LegacyWithoutHeader,
                )

                // Upgrade com resetRemoteVaultAndPush(..., header)
                val newHeader = cryptoEngine.createDualWrapHeader(
                    syncDek = newDek,
                    passphrase = newPassphrase.toCharArray(),
                    recoveryKey = newRecoveryKey.copyOf(),
                )
                fakeDrive.uploadedFileNamesInOrder.clear()
                val upgradedBundle = legacyBundle.copy(
                    exportedAt = 1_765_100_000_000L,
                    deviceId = "device-B",
                )
                val resetResult = orchestrator.resetRemoteVaultAndPush(
                    accessToken = "valid-token",
                    syncDek = newDek,
                    bundle = upgradedBundle,
                    header = newHeader,
                )
                assertTrue("Reset + upgrade deve ter sucesso: $resetResult", resetResult is SyncResult.Success)

                // Garante ordem estrita: vault_header.json ANTES do snapshot e do manifest
                assertEquals(
                    listOf(
                        DriveSyncOrchestrator.VAULT_HEADER_FILE_NAME,
                        "vault_snapshot_v1.enc",
                        DriveSyncOrchestrator.MANIFEST_FILE_NAME,
                    ),
                    fakeDrive.uploadedFileNamesInOrder,
                )

                // Agora inspectRemoteVault retorna HasDualWrapHeader e um terceiro dispositivo consegue restaurar tudo
                val upgradedInspection = orchestrator.inspectRemoteVault("valid-token")
                assertTrue(upgradedInspection is RemoteVaultInspection.HasDualWrapHeader)
                val fetchedHeader = (upgradedInspection as RemoteVaultInspection.HasDualWrapHeader).header
                val recoveredDek = cryptoEngine.unwrapWithPassphrase(fetchedHeader, newPassphrase.toCharArray())
                try {
                    assertArrayEquals(newDek, recoveredDek)
                    val pullResult = orchestrator.pullLatestSnapshot("valid-token", recoveredDek)
                    assertTrue(pullResult is PullSnapshotResult.Loaded)
                    val loaded = pullResult as PullSnapshotResult.Loaded
                    assertEquals("Paciente Legado", loaded.bundle.profile?.displayName)
                    assertEquals(1, loaded.bundle.psaExams.size)
                } finally {
                    recoveredDek.fill(0)
                }
            } finally {
                legacyDek.fill(0)
                newDek.fill(0)
                newRecoveryKey.fill('\u0000')
            }
        }

    private fun sampleProfile(displayName: String): PatientProfileEntity = PatientProfileEntity(
        id = "patient-uuid-dualwrap-1",
        displayName = displayName,
        birthDate = LocalDate.of(1962, 7, 20),
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        createdAt = 1_000L,
        updatedAt = 2_000L,
        revision = 1L,
        hlcTimestamp = "2026-12-06T08:00:00Z-0001-devA",
        originDeviceId = "device-A",
    )

    private fun sampleExam(
        id: String,
        psaTotal: BigDecimal,
        collectionDate: LocalDate,
    ): PsaExamEntity = PsaExamEntity(
        id = id,
        patientId = "patient-uuid-dualwrap-1",
        collectionDate = collectionDate,
        originalUnit = PsaUnit.NG_ML,
        psaTotalOriginal = psaTotal,
        psaTotalNgMl = psaTotal,
        calibrationStandard = CalibrationStandard.WHO_96_670,
        createdAt = 1_000L,
        updatedAt = 2_000L,
        revision = 1L,
        hlcTimestamp = "2026-12-06T08:00:00Z-0001-devA",
        originDeviceId = "device-A",
    )

    private fun sampleAgendaEvent(
        id: String,
        patientId: String,
        scheduledDate: LocalDate,
    ): AgendaEventEntity = AgendaEventEntity(
        id = id,
        patientId = patientId,
        origin = AgendaEventOrigin.MANUAL_REMINDER.name,
        category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP.name,
        status = AgendaEventStatus.SCHEDULED.name,
        scheduledDate = scheduledDate,
        title = "Retorno Urologia Semestral",
        notes = "Levar último exame de PSA",
        notificationEnabled = true,
        createdAt = 1_000L,
        updatedAt = 2_000L,
        revision = 1L,
        hlcTimestamp = "2026-12-06T08:00:00Z-0001-devA",
        originDeviceId = "device-A",
        versionVectorJson = VersionVector.of(mapOf("device-A" to 1L)).toCanonicalJson(),
    )

    private class InMemoryDriveDispatcher : Dispatcher() {
        data class StoredFile(
            val id: String,
            val name: String,
            val content: ByteArray,
            val modifiedTime: String = "2026-12-06T03:00:00Z",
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
                method == "GET" && path.startsWith("/drive/v3/files?") -> handleList()
                method == "GET" && path.startsWith("/drive/v3/files/") && path.contains("alt=media") -> {
                    val fileId = path.substringAfter("/drive/v3/files/").substringBefore("?")
                    handleDownload(fileId)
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

        private fun handleList(): MockResponse {
            val files = filesById.values.map {
                DriveAppDataFile(id = it.id, name = it.name, modifiedTime = it.modifiedTime)
            }
            val payload = """{"files":${json.encodeToString(files)}}"""
            return MockResponse().setResponseCode(200).setBody(payload)
        }

        private fun handleDownload(fileId: String): MockResponse {
            val file = filesById[fileId] ?: return MockResponse().setResponseCode(404)
            return MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(file.content))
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

            val fileId = existingFileId ?: "drive-file-${idSeq.getAndIncrement()}"
            val stored = StoredFile(id = fileId, name = fileName, content = contentBytes)
            filesById[fileId] = stored
            uploadedFileNamesInOrder.add(fileName)

            val dto = DriveAppDataFile(id = stored.id, name = stored.name, modifiedTime = stored.modifiedTime)
            return MockResponse().setResponseCode(200).setBody(json.encodeToString(dto))
        }
    }
}
