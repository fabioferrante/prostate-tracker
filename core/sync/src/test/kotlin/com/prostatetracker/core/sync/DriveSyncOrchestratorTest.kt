package com.prostatetracker.core.sync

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

class DriveSyncOrchestratorTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var fakeDrive: InMemoryDriveDispatcher
    private lateinit var driveClient: DriveAppDataClient
    private lateinit var cryptoEngine: VaultCryptoEngine
    private lateinit var orchestrator: DriveSyncOrchestrator
    private lateinit var syncDek: ByteArray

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
        syncDek = cryptoEngine.generateSyncDek()
        orchestrator = DriveSyncOrchestrator(
            driveClient = driveClient,
            vaultCryptoEngine = cryptoEngine,
            conflictResolver = SyncConflictResolver(),
            clock = { 1_765_000_000_000L },
        )
    }

    @After
    fun tearDown() {
        syncDek.fill(0)
        mockWebServer.shutdown()
    }

    @Test
    fun `TC-055 TC-056 full E2EE upload then download and decrypt preserves clinical precision and hides plaintext on wire`() =
        runTest {
            val profile = sampleProfile("Paciente Confidencial 055")
            val exam = sampleExam("exam-055", BigDecimal("4.25"))
            val bundle = VaultBackupBundle(
                profileUuid = profile.id,
                exportedAt = 1_765_000_000_000L,
                deviceId = "device-A",
                profile = profile.toSyncRecord(),
                psaExams = listOf(exam.toSyncRecord()),
            )

            val pushResult = orchestrator.pushSnapshot(
                accessToken = "valid-token",
                syncDek = syncDek,
                bundle = bundle,
            )

            assertTrue("Push E2EE deve ter sucesso: $pushResult", pushResult is SyncResult.Success)
            val success = pushResult as SyncResult.Success
            assertEquals(1L, success.manifestRevision)

            // Verifica ordem estrita Write-Ahead (snapshot) -> Commit-Last (manifest)
            assertEquals(
                listOf("vault_snapshot_v1.enc", "sync_manifest.json.enc"),
                fakeDrive.uploadedFileNamesInOrder,
            )

            // Verifica Zero-Knowledge no fio: nenhum PHI/valor clínico aparece em texto claro nos blobs armazenados
            for ((_, stored) in fakeDrive.filesById) {
                val wireText = String(stored.content, StandardCharsets.UTF_8)
                assertFalse("Nome do paciente não pode trafegar em texto claro", wireText.contains("Paciente Confidencial 055"))
                assertFalse("Valor de PSA não pode trafegar em texto claro", wireText.contains("4.25"))
            }

            // Download + decrypt completo
            val pullResult = orchestrator.pullLatestSnapshot(
                accessToken = "valid-token",
                syncDek = syncDek,
            )
            assertTrue("Pull E2EE deve decifrar com sucesso: $pullResult", pullResult is PullSnapshotResult.Loaded)
            val loaded = pullResult as PullSnapshotResult.Loaded
            assertEquals(1L, loaded.manifest.manifestRevision)
            assertEquals("vault_snapshot_v1.enc", loaded.manifest.snapshotFileName)
            assertEquals("Paciente Confidencial 055", loaded.bundle.profile?.displayName)
            assertEquals(1, loaded.bundle.psaExams.size)
            assertEquals(0, BigDecimal("4.25").compareTo(loaded.bundle.psaExams.first().toEntity().psaTotalNgMl))
        }

    @Test
    fun `TC-055 tampered ciphertext or substituted fileRole fails permanently with AEAD_BAD_TAG`() = runTest {
        val profile = sampleProfile("Paciente Integridade")
        val bundle = VaultBackupBundle(
            profileUuid = profile.id,
            exportedAt = 1_765_000_000_000L,
            deviceId = "device-A",
            profile = profile.toSyncRecord(),
            psaExams = listOf(sampleExam("exam-int", BigDecimal("2.10")).toSyncRecord()),
        )

        val pushResult = orchestrator.pushSnapshot("valid-token", syncDek, bundle)
        assertTrue(pushResult is SyncResult.Success)

        // Ataque de substituição de arquivo: coloca os bytes do manifesto no lugar do snapshot!
        val manifestFile = fakeDrive.filesById.values.first { it.name == DriveSyncOrchestrator.MANIFEST_FILE_NAME }
        val snapshotFile = fakeDrive.filesById.values.first { it.name == "vault_snapshot_v1.enc" }
        fakeDrive.filesById[snapshotFile.id] = snapshotFile.copy(content = manifestFile.content.copyOf())

        val pullResult = orchestrator.pullLatestSnapshot("valid-token", syncDek)
        assertTrue("Substituição de arquivo deve falhar com PermanentError", pullResult is PullSnapshotResult.PermanentError)
        val error = pullResult as PullSnapshotResult.PermanentError
        assertEquals(DriveSyncOrchestrator.ERROR_CODE_AEAD_TAMPERED, error.code)
    }

    @Test
    fun `TC-059 partial failure during Write-Ahead Commit-Last leaves previous manifest intact and recoverable`() =
        runTest {
            val profile = sampleProfile("Paciente Atomicidade")
            val bundleV1 = VaultBackupBundle(
                profileUuid = profile.id,
                exportedAt = 1_765_000_000_000L,
                deviceId = "device-A",
                profile = profile.toSyncRecord(),
                psaExams = listOf(sampleExam("exam-v1", BigDecimal("1.80")).toSyncRecord()),
            )
            val pushV1 = orchestrator.pushSnapshot("valid-token", syncDek, bundleV1)
            assertTrue(pushV1 is SyncResult.Success)
            assertEquals(1L, (pushV1 as SyncResult.Success).manifestRevision)

            // Simula falha HTTP 500 exatamente na fase Commit-Last (PATCH sync_manifest.json.enc)
            fakeDrive.failNextManifestCommitWithHttpCode = 500

            val bundleV2 = bundleV1.copy(
                exportedAt = 1_765_000_100_000L,
                psaExams = listOf(
                    sampleExam("exam-v1", BigDecimal("1.80")).toSyncRecord(),
                    sampleExam("exam-v2", BigDecimal("2.95")).toSyncRecord(),
                ),
            )
            val pushV2 = orchestrator.pushSnapshot("valid-token", syncDek, bundleV2)
            assertTrue("Falha no commit-last deve retornar TransientFailure", pushV2 is SyncResult.TransientFailure)

            // Confirma que o snapshot v2 chegou a subir (write-ahead), mas o manifesto v1 permanece intacto!
            assertTrue(fakeDrive.filesById.values.any { it.name == "vault_snapshot_v2.enc" })

            // Recuperação a partir do manifesto remoto deve retornar v1 íntegro sem corrupção
            val pullAfterFailure = orchestrator.pullLatestSnapshot("valid-token", syncDek)
            assertTrue(pullAfterFailure is PullSnapshotResult.Loaded)
            val recovered = pullAfterFailure as PullSnapshotResult.Loaded
            assertEquals(1L, recovered.manifest.manifestRevision)
            assertEquals("vault_snapshot_v1.enc", recovered.manifest.snapshotFileName)
            assertEquals(1, recovered.bundle.psaExams.size)
            assertEquals("exam-v1", recovered.bundle.psaExams.first().id)
        }

    @Test
    fun `TC-060 OAuth revocation HTTP 401 and 403 throw DriveAuthRevokedException and preserve local offline data`() =
        runTest {
            val localProfile = sampleProfile("Paciente Offline Protegido")
            val localExams = listOf(
                sampleExam("exam-offline-1", BigDecimal("3.15")),
                sampleExam("exam-offline-2", BigDecimal("3.20")),
            )

            for (revokedCode in listOf(401, 403)) {
                fakeDrive.forcedErrorHttpCode = revokedCode

                // 1. Verifica que o cliente REST lança DriveAuthRevokedException explicitamente
                try {
                    driveClient.listAppDataFiles("revoked-token")
                    fail("Esperava DriveAuthRevokedException para HTTP $revokedCode")
                } catch (e: DriveAuthRevokedException) {
                    assertEquals(revokedCode, e.httpCode)
                }

                // 2. Verifica que o orquestrador retorna AuthRequired sem perder nem mutar os dados locais
                val outcome = orchestrator.synchronize(
                    accessToken = "revoked-token",
                    syncDek = syncDek,
                    localProfile = localProfile,
                    localExams = localExams,
                    deviceId = "device-A",
                )
                assertTrue(
                    "Esperava SyncResult.AuthRequired para HTTP $revokedCode, obtido: ${outcome.result}",
                    outcome.result is SyncResult.AuthRequired,
                )
                assertEquals(revokedCode, (outcome.result as SyncResult.AuthRequired).httpCode)
                assertEquals(null, outcome.mergeResult)

                // Dados locais intactos offline
                assertEquals("Paciente Offline Protegido", localProfile.displayName)
                assertEquals(2, localExams.size)
                assertEquals(0, BigDecimal("3.15").compareTo(localExams[0].psaTotalNgMl))
            }
        }

    @Test
    fun `A2-07 VaultBackupBundle and synchronize preserve all clinical entities end-to-end with backward compatibility`() =
        runTest {
            val profile = sampleProfile("Paciente Completo A2-07")
            val exam = sampleExam("exam-a207", BigDecimal("3.75"))
            val lab = LaboratoryEntity(
                id = "lab-1",
                name = "Lab Central",
                normalizedName = "lab central",
                calibrationStandard = CalibrationStandard.WHO_96_670,
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val med = MedicationRecordEntity(
                id = "med-1",
                patientId = profile.id,
                medicationClass = "FIVE_ARI_FINASTERIDE",
                medicationName = "Finasterida 5mg",
                dosageCode = "FINASTERIDE_5MG",
                doseMg = BigDecimal("5.0"),
                startDate = LocalDate.of(2026, 1, 10),
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val condition = ClinicalConditionEntity(
                id = "cond-1",
                patientId = profile.id,
                conditionType = "BPH",
                onsetDate = LocalDate.of(2025, 6, 1),
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val interference = PreAnalyticalInterferenceEntity(
                id = "int-1",
                examId = exam.id,
                interferenceType = InterferenceType.VIGOROUS_CYCLING_LT_48H,
                hoursBeforeCollection = 12,
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val compExam = ComplementaryExamEntity(
                id = "comp-1",
                patientId = profile.id,
                examType = "MULTIPARAMETRIC_MRI",
                examDate = LocalDate.of(2026, 10, 5),
                prostateVolumeCc = BigDecimal("42.5"),
                piradsScore = 2,
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )

            val outcome = orchestrator.synchronize(
                accessToken = "valid-token",
                syncDek = syncDek,
                localProfile = profile,
                localExams = listOf(exam),
                deviceId = "device-A",
                localLaboratories = listOf(lab),
                localMedications = listOf(med),
                localConditions = listOf(condition),
                localInterferences = listOf(interference),
                localComplementaryExams = listOf(compExam),
            )

            assertTrue(outcome.result is SyncResult.Success)
            val pullResult = orchestrator.pullLatestSnapshot("valid-token", syncDek)
            assertTrue(pullResult is PullSnapshotResult.Loaded)
            val loaded = (pullResult as PullSnapshotResult.Loaded).bundle
            assertEquals(1, loaded.laboratories.size)
            assertEquals("Lab Central", loaded.laboratories.first().name)
            assertEquals(1, loaded.medications.size)
            assertEquals(0, BigDecimal("5.0").compareTo(loaded.medications.first().toEntity().doseMg))
            assertEquals(1, loaded.conditions.size)
            assertEquals("BPH", loaded.conditions.first().conditionType)
            assertEquals(1, loaded.interferences.size)
            assertEquals(InterferenceType.VIGOROUS_CYCLING_LT_48H, loaded.interferences.first().toEntity().interferenceType)
            assertEquals(1, loaded.complementaryExams.size)
            assertEquals(0, BigDecimal("42.5").compareTo(loaded.complementaryExams.first().toEntity().prostateVolumeCc))
            assertEquals(2, loaded.complementaryExams.first().piradsScore)
        }

    @Test
    fun `remote pull filters corrupted exams and corrupted profile via DomainInputValidator before local merge`() =
        runTest {
            val localProfile = sampleProfile("Paciente Local Integro")
            val localExam = sampleExam("exam-local-ok", BigDecimal("2.10"))

            val corruptedProfile = localProfile.toSyncRecord().copy(
                displayName = "Perfil Remoto Corrompido",
                birthDateIso = "2099-01-01",
                revision = 99L,
                updatedAt = 9_999_999L,
            )
            val validRemoteExam = sampleExam("exam-remote-valid", BigDecimal("2.45")).toSyncRecord()
            val negativePsaExam = sampleExam("exam-remote-negative", BigDecimal("1.00")).toSyncRecord().copy(
                psaTotalOriginal = "-1.50",
                psaTotalNgMl = "-1.50",
            )
            val invertedFreeTotalExam = sampleExam("exam-remote-inverted", BigDecimal("2.00")).toSyncRecord().copy(
                psaTotalOriginal = "2.00",
                psaTotalNgMl = "2.00",
                psaFreeOriginal = "2.80",
                psaFreeNgMl = "2.80",
            )
            val invalidDateExam = sampleExam("exam-remote-bad-date", BigDecimal("1.90")).toSyncRecord().copy(
                collectionDateIso = "2026-02-30",
            )
            val extremeFutureDateExam = sampleExam("exam-remote-future", BigDecimal("1.95")).toSyncRecord().copy(
                collectionDateIso = "2099-05-01",
            )

            val remoteCorruptedBundle = VaultBackupBundle(
                profileUuid = localProfile.id,
                exportedAt = 1_765_000_000_000L,
                deviceId = "device-B",
                profile = corruptedProfile,
                psaExams = listOf(
                    validRemoteExam,
                    negativePsaExam,
                    invertedFreeTotalExam,
                    invalidDateExam,
                    extremeFutureDateExam,
                ),
            )

            val seedPush = orchestrator.pushSnapshot("valid-token", syncDek, remoteCorruptedBundle)
            assertTrue(seedPush is SyncResult.Success)

            val deterministicOrchestrator = DriveSyncOrchestrator(
                driveClient = driveClient,
                vaultCryptoEngine = cryptoEngine,
                conflictResolver = SyncConflictResolver(),
                clock = { 1_765_000_050_000L },
                dateProvider = { LocalDate.of(2026, 12, 8) },
            )

            val outcome = deterministicOrchestrator.synchronize(
                accessToken = "valid-token",
                syncDek = syncDek,
                localProfile = localProfile,
                localExams = listOf(localExam),
                deviceId = "device-A",
            )

            assertTrue("Sincronização deve concluir filtrando registros inválidos: ${outcome.result}", outcome.result is SyncResult.Success)
            val mergeResult = outcome.mergeResult!!
            // Perfil remoto corrompido foi rejeitado; perfil local permaneceu íntegro
            assertEquals("Paciente Local Integro", mergeResult.mergedProfile?.displayName)
            assertEquals(LocalDate.of(1964, 3, 15), mergeResult.mergedProfile?.birthDate)

            // Apenas o exame local e o exame remoto válido devem constar após o merge
            val resolvedIds = mergeResult.resolvedExams.map { it.id }.toSet()
            assertEquals(setOf("exam-local-ok", "exam-remote-valid"), resolvedIds)
        }

    @Test
    fun `resetRemoteVaultAndPush deletes old AEAD_BAD_TAG files and pushes clean snapshot with current key`() =
        runTest {
            val oldDek = cryptoEngine.generateSyncDek()
            try {
                val profile = sampleProfile("Paciente Recuperacao AEAD")
                val oldBundle = VaultBackupBundle(
                    profileUuid = profile.id,
                    exportedAt = 1_764_900_000_000L,
                    deviceId = "old-device",
                    profile = profile.toSyncRecord(),
                    psaExams = listOf(sampleExam("exam-old", BigDecimal("1.90")).toSyncRecord()),
                )

                val seedOld = orchestrator.pushSnapshot("valid-token", oldDek, oldBundle)
                assertTrue(seedOld is SyncResult.Success)
                val oldFileIds = fakeDrive.filesById.keys.toSet()
                assertEquals(2, oldFileIds.size)

                // Com a nova chave (syncDek), o pull falha com AEAD_BAD_TAG
                val failedPull = orchestrator.pullLatestSnapshot("valid-token", syncDek)
                assertTrue(failedPull is PullSnapshotResult.PermanentError)
                assertEquals(
                    DriveSyncOrchestrator.ERROR_CODE_AEAD_TAMPERED,
                    (failedPull as PullSnapshotResult.PermanentError).code,
                )

                // Recuperação consciente: reinicia cofre remoto e reenvia dados locais atuais
                val localBundle = VaultBackupBundle(
                    profileUuid = profile.id,
                    exportedAt = 1_765_000_000_000L,
                    deviceId = "device-new",
                    profile = profile.toSyncRecord(),
                    psaExams = listOf(
                        sampleExam("exam-local-1", BigDecimal("2.30")).toSyncRecord(),
                        sampleExam("exam-local-2", BigDecimal("2.85")).toSyncRecord(),
                    ),
                )

                val resetResult = orchestrator.resetRemoteVaultAndPush(
                    accessToken = "valid-token",
                    syncDek = syncDek,
                    bundle = localBundle,
                )
                assertTrue("Reset deve concluir com sucesso: $resetResult", resetResult is SyncResult.Success)
                val success = resetResult as SyncResult.Success
                assertEquals(1L, success.manifestRevision)

                // Nenhum arquivo antigo permanece no appDataFolder
                assertTrue(oldFileIds.none { it in fakeDrive.filesById.keys })
                assertEquals(2, fakeDrive.filesById.size)

                // Pull com a nova chave agora decifra integralmente os dados locais enviados
                val pullAfterReset = orchestrator.pullLatestSnapshot("valid-token", syncDek)
                assertTrue(pullAfterReset is PullSnapshotResult.Loaded)
                val loaded = pullAfterReset as PullSnapshotResult.Loaded
                assertEquals(1L, loaded.manifest.manifestRevision)
                assertEquals(2, loaded.bundle.psaExams.size)
                assertEquals(setOf("exam-local-1", "exam-local-2"), loaded.bundle.psaExams.map { it.id }.toSet())

                // Valida tratamento de revogação OAuth durante reset
                fakeDrive.forcedErrorHttpCode = 401
                val authError = orchestrator.resetRemoteVaultAndPush("revoked-token", syncDek, localBundle)
                assertTrue(authError is SyncResult.AuthRequired)
                assertEquals(401, (authError as SyncResult.AuthRequired).httpCode)
            } finally {
                oldDek.fill(0)
            }
        }

    @Test
    fun `fresh onboarding profile after clear data restores remote profile and rebinds all foreign keys cleanly`() =
        runTest {
            val remoteProfile = sampleProfile("Paciente Original Nuvem").copy(
                id = "patient-uuid-remote-original",
                guidelineProfile = GuidelineProfile.EAU_2026,
                updatedAt = 2_000L,
                hlcTimestamp = "",
            )
            val remoteExam = sampleExam("exam-remote-1", BigDecimal("2.40")).copy(
                patientId = remoteProfile.id,
                laboratoryId = "missing-lab-id",
            )
            val remoteMed = MedicationRecordEntity(
                id = "med-remote-1",
                patientId = remoteProfile.id,
                medicationClass = "FIVE_ARI_FINASTERIDE",
                medicationName = "Finasterida 5mg",
                startDate = LocalDate.of(2026, 1, 10),
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val remoteCond = ClinicalConditionEntity(
                id = "cond-remote-1",
                patientId = remoteProfile.id,
                conditionType = "BPH",
                onsetDate = LocalDate.of(2025, 6, 1),
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val remoteComp = ComplementaryExamEntity(
                id = "comp-remote-1",
                patientId = remoteProfile.id,
                examType = "MULTIPARAMETRIC_MRI",
                examDate = LocalDate.of(2026, 10, 5),
                prostateVolumeCc = BigDecimal("40.0"),
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )
            val orphanInterference = PreAnalyticalInterferenceEntity(
                id = "int-orphan-1",
                examId = "non-existent-exam-id",
                interferenceType = InterferenceType.VIGOROUS_CYCLING_LT_48H,
                hoursBeforeCollection = 12,
                createdAt = 1_000L,
                updatedAt = 2_000L,
            )

            val remoteBundle = VaultBackupBundle(
                profileUuid = remoteProfile.id,
                exportedAt = 2_000L,
                deviceId = "device-old",
                profile = remoteProfile.toSyncRecord(),
                psaExams = listOf(remoteExam.toSyncRecord()),
                medications = listOf(remoteMed.toSyncRecord()),
                conditions = listOf(remoteCond.toSyncRecord()),
                interferences = listOf(orphanInterference.toSyncRecord()),
                complementaryExams = listOf(remoteComp.toSyncRecord()),
            )
            assertTrue(orchestrator.pushSnapshot("valid-token", syncDek, remoteBundle) is SyncResult.Success)

            // Simula limpeza de dados + novo onboarding local (UUID novo e updatedAt mais recente, sem exames locais)
            val freshLocalProfile = sampleProfile("Onboarding Temporario").copy(
                id = "patient-uuid-local-fresh",
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                createdAt = 9_000L,
                updatedAt = 9_000L,
                revision = 1L,
                hlcTimestamp = "",
            )

            val outcome = orchestrator.synchronize(
                accessToken = "valid-token",
                syncDek = syncDek,
                localProfile = freshLocalProfile,
                localExams = emptyList(),
                deviceId = "device-reinstalled",
            )

            assertTrue("Restore pós-clear-data deve concluir com sucesso: ${outcome.result}", outcome.result is SyncResult.Success)
            val merged = outcome.mergeResult!!
            assertEquals(remoteProfile.id, merged.mergedProfile?.id)
            assertEquals("Paciente Original Nuvem", merged.mergedProfile?.displayName)
            assertEquals(GuidelineProfile.EAU_2026, merged.mergedProfile?.guidelineProfile)

            assertEquals(1, merged.resolvedExams.size)
            assertEquals(remoteProfile.id, merged.resolvedExams.first().patientId)
            assertEquals(null, merged.resolvedExams.first().laboratoryId)
            assertEquals(remoteProfile.id, merged.resolvedMedications.first().patientId)
            assertEquals(remoteProfile.id, merged.resolvedConditions.first().patientId)
            assertEquals(remoteProfile.id, merged.resolvedComplementaryExams.first().patientId)
            assertTrue("Interferência órfã não deve ser persistida", merged.resolvedInterferences.isEmpty())
        }

    @Test
    fun `different local and remote profile UUIDs with local exams rebind all children to canonical patientId`() =
        runTest {
            val remoteProfile = sampleProfile("Perfil Remoto").copy(
                id = "patient-uuid-remote-2",
                updatedAt = 2_000L,
                hlcTimestamp = "",
            )
            val remoteExam = sampleExam("exam-remote-2", BigDecimal("1.80")).copy(
                patientId = remoteProfile.id,
            )
            val remoteBundle = VaultBackupBundle(
                profileUuid = remoteProfile.id,
                exportedAt = 2_000L,
                deviceId = "device-A",
                profile = remoteProfile.toSyncRecord(),
                psaExams = listOf(remoteExam.toSyncRecord()),
            )
            assertTrue(orchestrator.pushSnapshot("valid-token", syncDek, remoteBundle) is SyncResult.Success)

            // Usuário limpou dados, fez onboarding e JÁ cadastrou um exame local antes de sincronizar
            val localProfile = sampleProfile("Perfil Local Novo").copy(
                id = "patient-uuid-local-2",
                createdAt = 9_000L,
                updatedAt = 9_000L,
                revision = 1L,
                hlcTimestamp = "",
            )
            val localExam = sampleExam("exam-local-2", BigDecimal("2.10")).copy(
                patientId = localProfile.id,
            )

            val outcome = orchestrator.synchronize(
                accessToken = "valid-token",
                syncDek = syncDek,
                localProfile = localProfile,
                localExams = listOf(localExam),
                deviceId = "device-B",
            )

            assertTrue(outcome.result is SyncResult.Success)
            val merged = outcome.mergeResult!!
            val canonicalId = merged.mergedProfile!!.id
            assertEquals(2, merged.resolvedExams.size)
            assertTrue(
                "Todos os exames devem apontar para o patientId canônico ($canonicalId)",
                merged.resolvedExams.all { it.patientId == canonicalId },
            )
        }

    private fun sampleProfile(displayName: String): PatientProfileEntity = PatientProfileEntity(
        id = "patient-uuid-sync-1",
        displayName = displayName,
        birthDate = LocalDate.of(1964, 3, 15),
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        createdAt = 1_000L,
        updatedAt = 2_000L,
        revision = 1L,
        hlcTimestamp = "2026-12-06T08:00:00Z-0001-devA",
        originDeviceId = "device-A",
    )

    private fun sampleExam(id: String, psaTotal: BigDecimal): PsaExamEntity = PsaExamEntity(
        id = id,
        patientId = "patient-uuid-sync-1",
        collectionDate = LocalDate.of(2026, 11, 25),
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

    /**
     * Simulador determinístico em memória da Google Drive REST API v3 (`appDataFolder`)
     * para `MockWebServer`.
     */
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

        @Volatile
        var failNextManifestCommitWithHttpCode: Int? = null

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

            if (fileName == DriveSyncOrchestrator.MANIFEST_FILE_NAME && failNextManifestCommitWithHttpCode != null) {
                val code = failNextManifestCommitWithHttpCode!!
                failNextManifestCommitWithHttpCode = null
                return MockResponse().setResponseCode(code).setBody("""{"error":{"code":$code}}""")
            }

            // Extrai o corpo binário/UTF-8 da segunda parte preservando exatamente o payload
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
