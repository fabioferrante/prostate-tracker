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
import com.prostatetracker.core.model.agenda.VersionVector
import com.prostatetracker.core.model.agenda.VersionVectorLimitExceededException
import com.prostatetracker.core.security.DualWrapHeader
import com.prostatetracker.core.security.EncryptedPayload
import com.prostatetracker.core.security.VaultAad
import com.prostatetracker.core.security.VaultCryptoEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Base64
import javax.crypto.AEADBadTagException

/**
 * Resultado da inspeção do cofre remoto na pasta oculta `appDataFolder` do Google Drive.
 */
sealed class RemoteVaultInspection {
    data object Empty : RemoteVaultInspection()

    data class HasDualWrapHeader(
        val header: DualWrapHeader,
        val fileId: String,
    ) : RemoteVaultInspection()

    data object LegacyWithoutHeader : RemoteVaultInspection()

    data class AuthRequired(
        val httpCode: Int?,
        val message: String,
    ) : RemoteVaultInspection()

    data class TransientError(
        val message: String,
    ) : RemoteVaultInspection()

    data class PermanentError(
        val code: String,
        val message: String,
    ) : RemoteVaultInspection()
}

/**
 * Saída completa de um ciclo de sincronização (pull + merge determinístico + push Write-Ahead).
 */
data class SyncCycleOutcome(
    val result: SyncResult,
    val mergeResult: SyncConflictDecision.BatchMergeResult? = null,
)

/**
 * Orquestrador E2EE de sincronização com o Google Drive `appDataFolder`.
 *
 * Implementa rigorosamente o protocolo **Write-Ahead + Commit-Last (`TC-059`)**:
 * 1. Serializa `VaultBackupBundle` em JSON UTF-8.
 * 2. Cifra com `VaultCryptoEngine.encryptPayload` (AES-256-GCM + AAD canônico de 5 campos com `fileRole`).
 * 3. **Write-Ahead:** Sobe primeiro `vault_snapshot_v{rev}.enc`.
 * 4. **Commit-Last:** Somente após HTTP 200 do snapshot, cifra e sobe `sync_manifest.json.enc`.
 *    Caso ocorra queda de rede ou erro HTTP no meio do ciclo, o manifesto anterior permanece intacto e recuperável.
 * 5. **Revogação OAuth (`TC-060`):** HTTP 401/403 retorna `SyncResult.AuthRequired` preservando 100% dos dados locais.
 */
class DriveSyncOrchestrator(
    private val driveClient: DriveAppDataClient,
    private val vaultCryptoEngine: VaultCryptoEngine,
    private val conflictResolver: SyncConflictResolver = SyncConflictResolver(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val json: Json = DriveAppDataClient.defaultJson,
    private val dateProvider: () -> LocalDate = { LocalDate.now() },
) {

    /**
     * Envia um snapshot cifrado seguindo o protocolo Write-Ahead + Commit-Last.
     */
    suspend fun pushSnapshot(
        accessToken: String,
        syncDek: ByteArray,
        bundle: VaultBackupBundle,
        keyVersion: Int = 1,
    ): SyncResult {
        return try {
            val remoteFiles = driveClient.listAppDataFiles(accessToken)
            val existingManifestFile = remoteFiles.firstOrNull { it.name == MANIFEST_FILE_NAME }

            val existingManifest: SyncManifest? = if (existingManifestFile != null) {
                val rawManifestEnvelope = driveClient.downloadFile(accessToken, existingManifestFile.id)
                decryptEnvelopeAs(
                    syncDek = syncDek,
                    rawEnvelopeBytes = rawManifestEnvelope,
                    expectedFileRole = FILE_ROLE_MANIFEST,
                )
            } else {
                null
            }

            val nextRevision = (existingManifest?.manifestRevision ?: 0L) + 1L
            val uploadTimestamp = clock()
            val snapshotFileName = "$SNAPSHOT_FILE_PREFIX$nextRevision$ENCRYPTED_SUFFIX"

            // 1. Empacota e cifra o snapshot com AES-256-GCM + AAD de 5 campos
            val bundlePlaintext = json.encodeToString(bundle).toByteArray(StandardCharsets.UTF_8)
            val snapshotSha256 = sha256Hex(bundlePlaintext)
            val encryptedSnapshotEnvelopeBytes = encryptToEnvelopeBytes(
                syncDek = syncDek,
                plaintext = bundlePlaintext,
                profileUuid = bundle.profileUuid,
                keyVersion = keyVersion,
                uploadTimestamp = uploadTimestamp,
                fileRole = FILE_ROLE_SNAPSHOT,
            )

            // 2. FASE WRITE-AHEAD: sobe vault_snapshot_v{rev}.enc ANTES de tocar no manifesto
            val uploadedSnapshot = driveClient.uploadMultipartFile(
                accessToken = accessToken,
                fileName = snapshotFileName,
                bytes = encryptedSnapshotEnvelopeBytes,
                existingFileId = null,
            )

            // 3. FASE COMMIT-LAST: somente após HTTP 200 do snapshot, atualiza sync_manifest.json.enc
            val obsoleteIds = buildList {
                if (existingManifest != null) {
                    addAll(existingManifest.obsoleteFileIds)
                    add(existingManifest.snapshotFileId)
                }
            }
            val newManifest = SyncManifest(
                formatVersion = FORMAT_VERSION,
                schemaVersion = bundle.schemaVersion,
                keyVersion = keyVersion,
                profileUuid = bundle.profileUuid,
                manifestRevision = nextRevision,
                snapshotFileId = uploadedSnapshot.id,
                snapshotFileName = snapshotFileName,
                snapshotSha256 = snapshotSha256,
                snapshotUploadTimestamp = uploadTimestamp,
                updatedAt = uploadTimestamp,
                deviceId = bundle.deviceId,
                obsoleteFileIds = obsoleteIds,
            )

            val manifestPlaintext = json.encodeToString(newManifest).toByteArray(StandardCharsets.UTF_8)
            val encryptedManifestEnvelopeBytes = encryptToEnvelopeBytes(
                syncDek = syncDek,
                plaintext = manifestPlaintext,
                profileUuid = bundle.profileUuid,
                keyVersion = keyVersion,
                uploadTimestamp = uploadTimestamp,
                fileRole = FILE_ROLE_MANIFEST,
            )

            driveClient.uploadMultipartFile(
                accessToken = accessToken,
                fileName = MANIFEST_FILE_NAME,
                bytes = encryptedManifestEnvelopeBytes,
                existingFileId = existingManifestFile?.id,
            )

            SyncResult.Success(
                manifestRevision = nextRevision,
                uploadedSnapshotFileId = uploadedSnapshot.id,
                downloadedSnapshotFileId = existingManifest?.snapshotFileId,
                mergedExamsCount = bundle.psaExams.size,
                conflictsDetected = 0,
            )
        } catch (auth: DriveAuthRevokedException) {
            SyncResult.AuthRequired(
                httpCode = auth.httpCode,
                message = auth.message ?: "Google Drive authorization revoked",
            )
        } catch (transient: DriveTransientException) {
            SyncResult.TransientFailure(
                message = transient.message ?: "Transient Google Drive sync error",
                retryable = true,
            )
        } catch (tampered: AEADBadTagException) {
            SyncResult.PermanentFailure(
                code = ERROR_CODE_AEAD_TAMPERED,
                message = tampered.message ?: "GCM authentication tag verification failed",
            )
        } catch (api: DriveApiException) {
            SyncResult.PermanentFailure(
                code = "DRIVE_HTTP_${api.httpCode}",
                message = api.message ?: "Google Drive API error",
            )
        } catch (e: IllegalArgumentException) {
            SyncResult.PermanentFailure(
                code = ERROR_CODE_INVALID_PAYLOAD,
                message = e.message ?: "Invalid sync payload",
            )
        }
    }

    /**
     * Inspeciona a pasta oculta `appDataFolder` para identificar se o cofre remoto está vazio,
     * possui cabeçalho Dual-Wrap recuperável (`vault_header.json`) ou é um cofre legado sem cabeçalho.
     */
    suspend fun inspectRemoteVault(accessToken: String): RemoteVaultInspection {
        return try {
            val remoteFiles = driveClient.listAppDataFiles(accessToken)
            val headerFile = remoteFiles.firstOrNull { it.name == VAULT_HEADER_FILE_NAME }
            if (headerFile != null) {
                val rawHeaderBytes = driveClient.downloadFile(accessToken, headerFile.id)
                val header = json.decodeFromString<DualWrapHeader>(
                    String(rawHeaderBytes, StandardCharsets.UTF_8),
                )
                return RemoteVaultInspection.HasDualWrapHeader(
                    header = header,
                    fileId = headerFile.id,
                )
            }
            val manifestFile = remoteFiles.firstOrNull { it.name == MANIFEST_FILE_NAME }
            if (manifestFile != null) {
                RemoteVaultInspection.LegacyWithoutHeader
            } else {
                RemoteVaultInspection.Empty
            }
        } catch (auth: DriveAuthRevokedException) {
            RemoteVaultInspection.AuthRequired(
                httpCode = auth.httpCode,
                message = auth.message ?: "Google Drive authorization revoked",
            )
        } catch (transient: DriveTransientException) {
            RemoteVaultInspection.TransientError(
                message = transient.message ?: "Transient Google Drive inspection error",
            )
        } catch (api: DriveApiException) {
            RemoteVaultInspection.PermanentError(
                code = "DRIVE_HTTP_${api.httpCode}",
                message = api.message ?: "Google Drive API error",
            )
        } catch (e: Exception) {
            RemoteVaultInspection.PermanentError(
                code = ERROR_CODE_INVALID_PAYLOAD,
                message = e.message ?: "Failed to decode remote vault_header.json",
            )
        }
    }

    /**
     * Sobe ou atualiza `vault_header.json` (`DualWrapHeader`) na pasta oculta `appDataFolder`.
     */
    suspend fun uploadVaultHeader(
        accessToken: String,
        header: DualWrapHeader,
    ): SyncResult {
        return try {
            val remoteFiles = driveClient.listAppDataFiles(accessToken)
            val existingHeaderFile = remoteFiles.firstOrNull { it.name == VAULT_HEADER_FILE_NAME }
            val headerBytes = json.encodeToString(header).toByteArray(StandardCharsets.UTF_8)
            val uploaded = driveClient.uploadMultipartFile(
                accessToken = accessToken,
                fileName = VAULT_HEADER_FILE_NAME,
                bytes = headerBytes,
                existingFileId = existingHeaderFile?.id,
                mimeType = "application/json",
            )
            SyncResult.Success(
                manifestRevision = 0L,
                uploadedSnapshotFileId = uploaded.id,
            )
        } catch (auth: DriveAuthRevokedException) {
            SyncResult.AuthRequired(
                httpCode = auth.httpCode,
                message = auth.message ?: "Google Drive authorization revoked",
            )
        } catch (transient: DriveTransientException) {
            SyncResult.TransientFailure(
                message = transient.message ?: "Transient Google Drive header upload error",
                retryable = true,
            )
        } catch (api: DriveApiException) {
            SyncResult.PermanentFailure(
                code = "DRIVE_HTTP_${api.httpCode}",
                message = api.message ?: "Google Drive API error",
            )
        } catch (e: IllegalArgumentException) {
            SyncResult.PermanentFailure(
                code = ERROR_CODE_INVALID_PAYLOAD,
                message = e.message ?: "Invalid vault header payload",
            )
        }
    }

    /**
     * Remove todos os arquivos antigos da pasta oculta `appDataFolder` e envia apenas `vault_header.json`
     * (usado quando ainda não há perfil local para gerar snapshot imediato).
     */
    suspend fun resetRemoteVaultWithHeaderOnly(
        accessToken: String,
        header: DualWrapHeader,
    ): SyncResult {
        try {
            val remoteFiles = driveClient.listAppDataFiles(accessToken)
            for (file in remoteFiles) {
                driveClient.deleteFile(accessToken, file.id)
            }
        } catch (auth: DriveAuthRevokedException) {
            return SyncResult.AuthRequired(
                httpCode = auth.httpCode,
                message = auth.message ?: "Google Drive authorization revoked",
            )
        } catch (transient: DriveTransientException) {
            return SyncResult.TransientFailure(
                message = transient.message ?: "Transient Google Drive reset error",
                retryable = true,
            )
        } catch (api: DriveApiException) {
            return SyncResult.PermanentFailure(
                code = "DRIVE_HTTP_${api.httpCode}",
                message = api.message ?: "Google Drive API error",
            )
        }
        return uploadVaultHeader(accessToken = accessToken, header = header)
    }

    /**
     * Reinicia explicitamente o cofre remoto na pasta privada `appDataFolder` removendo todos os
     * arquivos existentes (ex.: cifrados com chave antiga após reinstalação ou troca de aparelho),
     * sobe `vault_header.json` (se informado) e envia um novo snapshot cifrado com a chave local atual,
     * preservando 100% dos dados locais.
     */
    suspend fun resetRemoteVaultAndPush(
        accessToken: String,
        syncDek: ByteArray,
        bundle: VaultBackupBundle,
        keyVersion: Int = 1,
        header: DualWrapHeader? = null,
    ): SyncResult {
        try {
            val remoteFiles = driveClient.listAppDataFiles(accessToken)
            for (file in remoteFiles) {
                driveClient.deleteFile(accessToken, file.id)
            }
        } catch (auth: DriveAuthRevokedException) {
            return SyncResult.AuthRequired(
                httpCode = auth.httpCode,
                message = auth.message ?: "Google Drive authorization revoked",
            )
        } catch (transient: DriveTransientException) {
            return SyncResult.TransientFailure(
                message = transient.message ?: "Transient Google Drive reset error",
                retryable = true,
            )
        } catch (api: DriveApiException) {
            return SyncResult.PermanentFailure(
                code = "DRIVE_HTTP_${api.httpCode}",
                message = api.message ?: "Google Drive API error",
            )
        }

        if (header != null) {
            val headerResult = uploadVaultHeader(accessToken = accessToken, header = header)
            if (headerResult !is SyncResult.Success) {
                return headerResult
            }
        }

        return pushSnapshot(
            accessToken = accessToken,
            syncDek = syncDek,
            bundle = bundle,
            keyVersion = keyVersion,
        )
    }

    /**
     * Baixa e decifra o manifesto e o snapshot mais recente do `appDataFolder`,
     * validando AAD de 5 campos (com `fileRole` fixo) e SHA-256 do conteúdo.
     */
    suspend fun pullLatestSnapshot(
        accessToken: String,
        syncDek: ByteArray,
    ): PullSnapshotResult {
        return try {
            val remoteFiles = driveClient.listAppDataFiles(accessToken)
            val manifestFile = remoteFiles.firstOrNull { it.name == MANIFEST_FILE_NAME }
                ?: return PullSnapshotResult.EmptyVault

            val rawManifestBytes = driveClient.downloadFile(accessToken, manifestFile.id)
            val manifest: SyncManifest = decryptEnvelopeAs(
                syncDek = syncDek,
                rawEnvelopeBytes = rawManifestBytes,
                expectedFileRole = FILE_ROLE_MANIFEST,
            )

            val rawSnapshotBytes = driveClient.downloadFile(accessToken, manifest.snapshotFileId)
            val snapshotPlaintext = decryptEnvelopeRaw(
                syncDek = syncDek,
                rawEnvelopeBytes = rawSnapshotBytes,
                expectedFileRole = FILE_ROLE_SNAPSHOT,
            )

            val actualSha256 = sha256Hex(snapshotPlaintext)
            if (actualSha256 != manifest.snapshotSha256) {
                return PullSnapshotResult.PermanentError(
                    code = ERROR_CODE_CHECKSUM_MISMATCH,
                    message = "Snapshot SHA-256 mismatch",
                )
            }

            val bundle = json.decodeFromString<VaultBackupBundle>(
                String(snapshotPlaintext, StandardCharsets.UTF_8),
            )
            PullSnapshotResult.Loaded(manifest = manifest, bundle = bundle)
        } catch (auth: DriveAuthRevokedException) {
            PullSnapshotResult.AuthRequired(
                httpCode = auth.httpCode,
                message = auth.message ?: "Google Drive authorization revoked",
            )
        } catch (transient: DriveTransientException) {
            PullSnapshotResult.TransientError(
                message = transient.message ?: "Transient Google Drive download error",
            )
        } catch (tampered: AEADBadTagException) {
            PullSnapshotResult.PermanentError(
                code = ERROR_CODE_AEAD_TAMPERED,
                message = tampered.message ?: "GCM authentication tag verification failed",
            )
        } catch (api: DriveApiException) {
            PullSnapshotResult.PermanentError(
                code = "DRIVE_HTTP_${api.httpCode}",
                message = api.message ?: "Google Drive API error",
            )
        } catch (e: Exception) {
            PullSnapshotResult.PermanentError(
                code = ERROR_CODE_INVALID_PAYLOAD,
                message = e.message ?: "Failed to decode remote vault snapshot",
            )
        }
    }

    /**
     * Executa o ciclo completo: Pull E2EE -> Merge determinístico (sem LWW silencioso) -> Push Write-Ahead + Commit-Last.
     * Em caso de revogação OAuth (`401`/`403`) ou falha, nunca descarta nem modifica os dados locais.
     */
    suspend fun synchronize(
        accessToken: String,
        syncDek: ByteArray,
        localProfile: PatientProfileEntity?,
        localExams: List<PsaExamEntity>,
        deviceId: String,
        keyVersion: Int = 1,
        localLaboratories: List<LaboratoryEntity> = emptyList(),
        localMedications: List<MedicationRecordEntity> = emptyList(),
        localConditions: List<ClinicalConditionEntity> = emptyList(),
        localInterferences: List<PreAnalyticalInterferenceEntity> = emptyList(),
        localComplementaryExams: List<ComplementaryExamEntity> = emptyList(),
        localAgendaEvents: List<AgendaEventEntity> = emptyList(),
        localAgendaAuditEntries: List<AgendaEventAuditEntity> = emptyList(),
    ): SyncCycleOutcome {
        if (deviceId.isBlank()) {
            return SyncCycleOutcome(
                result = SyncResult.PermanentFailure(
                    code = ERROR_CODE_IDENTITY_CORRUPTED,
                    message = "Valid localInstallationDeviceId is required for synchronization",
                ),
            )
        }
        val nowMs = clock()
        val pullResult = pullLatestSnapshot(accessToken = accessToken, syncDek = syncDek)

        val remoteBundle: VaultBackupBundle? = when (pullResult) {
            is PullSnapshotResult.EmptyVault -> null
            is PullSnapshotResult.Loaded -> pullResult.bundle
            is PullSnapshotResult.AuthRequired -> return SyncCycleOutcome(
                result = SyncResult.AuthRequired(
                    httpCode = pullResult.httpCode,
                    message = pullResult.message,
                ),
            )
            is PullSnapshotResult.TransientError -> return SyncCycleOutcome(
                result = SyncResult.TransientFailure(message = pullResult.message, retryable = true),
            )
            is PullSnapshotResult.PermanentError -> return SyncCycleOutcome(
                result = SyncResult.PermanentFailure(code = pullResult.code, message = pullResult.message),
            )
        }

        val validationToday = dateProvider()
        val remoteProfile = remoteBundle?.profile
            ?.takeIf { it.validateForImport(today = validationToday).isValid }
            ?.let { record -> runCatching { record.toEntity() }.getOrNull() }
        val remoteExams = remoteBundle?.psaExams
            ?.filter { it.validateForImport(today = validationToday).isValid }
            ?.mapNotNull { record -> runCatching { record.toEntity() }.getOrNull() }
            .orEmpty()
        val remoteLaboratories = remoteBundle?.laboratories?.map { it.toEntity() }.orEmpty()
        val remoteMedications = remoteBundle?.medications?.map { it.toEntity() }.orEmpty()
        val remoteConditions = remoteBundle?.conditions?.map { it.toEntity() }.orEmpty()
        val remoteInterferences = remoteBundle?.interferences?.map { it.toEntity() }.orEmpty()
        val remoteComplementaryExams = remoteBundle?.complementaryExams?.map { it.toEntity() }.orEmpty()
        val oversizedRemoteAgendaRecord = remoteBundle?.agendaEvents?.firstOrNull {
            it.versionVector.size > VersionVector.MAX_ENTRIES
        }
        if (oversizedRemoteAgendaRecord != null) {
            return SyncCycleOutcome(
                result = SyncResult.PermanentFailure(
                    code = ERROR_CODE_VERSION_VECTOR_LIMIT_EXCEEDED,
                    message = "Remote agenda event exceeded VersionVector limit (${oversizedRemoteAgendaRecord.versionVector.size} > ${VersionVector.MAX_ENTRIES})",
                ),
            )
        }
        val remoteAgendaEvents = remoteBundle?.agendaEvents
            ?.filter { it.validateForImport() }
            ?.mapNotNull { record -> runCatching { record.toEntity() }.getOrNull() }
            .orEmpty()
        val remoteAgendaAuditEntries = remoteBundle?.agendaAuditEntries
            ?.filter { it.validateForImport() }
            ?.mapNotNull { record -> runCatching { record.toEntity() }.getOrNull() }
            .orEmpty()

        val sameSourceBundleDevice = remoteBundle != null &&
            remoteBundle.deviceId.isNotBlank() &&
            remoteBundle.deviceId == deviceId

        // Quando o app teve dados limpos (ou foi instalado em um novo dispositivo) e passou apenas
        // pelo onboarding vazio antes de conectar o Google Drive, o perfil remoto do cofre deve
        // prevalecer nos campos descritivos (mantendo o Fail-Safe Oncológico local || remote).
        val isFreshOnboardingLocalProfile = localProfile != null &&
            remoteProfile != null &&
            localProfile.id != remoteProfile.id &&
            localProfile.revision <= 1L &&
            localExams.isEmpty() &&
            localMedications.isEmpty() &&
            localConditions.isEmpty() &&
            localComplementaryExams.isEmpty() &&
            localAgendaEvents.isEmpty()

        // Resolve o perfil canônico primeiro para garantir integridade referencial (FK patient_id)
        // quando localProfile.id != remoteProfile.id (ex.: reinstalação / limpeza de dados / 2º aparelho).
        val resolvedProfileDecision = conflictResolver.resolvePatientProfile(
            local = localProfile,
            remote = remoteProfile,
            preferRemoteDescriptive = isFreshOnboardingLocalProfile,
        )
        val canonicalPatientId = resolvedProfileDecision?.mergedProfile?.id

        fun String.rebindPatientId(): String = canonicalPatientId ?: this

        val normalizedLocalExams = localExams.map { exam ->
            val withDevice = if (exam.originDeviceId.isBlank()) exam.copy(originDeviceId = deviceId) else exam
            if (canonicalPatientId != null && withDevice.patientId != canonicalPatientId) {
                withDevice.copy(patientId = canonicalPatientId)
            } else {
                withDevice
            }
        }
        val normalizedRemoteExams = remoteExams.map { exam ->
            if (canonicalPatientId != null && exam.patientId != canonicalPatientId) {
                exam.copy(patientId = canonicalPatientId)
            } else {
                exam
            }
        }
        val normalizedLocalAgendaEvents = localAgendaEvents.map { event ->
            val withDevice = if (event.originDeviceId.isBlank()) event.copy(originDeviceId = deviceId) else event
            if (canonicalPatientId != null && withDevice.patientId != canonicalPatientId) {
                withDevice.copy(patientId = canonicalPatientId)
            } else {
                withDevice
            }
        }
        val normalizedRemoteAgendaEvents = remoteAgendaEvents.map { event ->
            if (canonicalPatientId != null && event.patientId != canonicalPatientId) {
                event.copy(patientId = canonicalPatientId)
            } else {
                event
            }
        }

        val baseMergeResult = conflictResolver.mergeBundles(
            localProfile = localProfile,
            remoteProfile = remoteProfile,
            localExams = normalizedLocalExams,
            remoteExams = normalizedRemoteExams,
            nowEpochMs = nowMs,
            sameSourceBundleDevice = sameSourceBundleDevice,
            preferRemoteDescriptiveProfile = isFreshOnboardingLocalProfile,
        )

        val agendaMergeResult = try {
            conflictResolver.mergeAgendaEvents(
                local = normalizedLocalAgendaEvents,
                remote = normalizedRemoteAgendaEvents,
                remoteSchemaVersion = remoteBundle?.schemaVersion ?: SCHEMA_VERSION,
                nowEpochMs = nowMs,
                sameSourceBundleDevice = sameSourceBundleDevice,
                localDeviceId = deviceId,
            )
        } catch (e: VersionVectorLimitExceededException) {
            return SyncCycleOutcome(
                result = SyncResult.PermanentFailure(
                    code = ERROR_CODE_VERSION_VECTOR_LIMIT_EXCEEDED,
                    message = e.message ?: "VersionVector entry limit exceeded",
                ),
            )
        }
        val validAgendaEventIds = agendaMergeResult.resolvedEvents.mapTo(HashSet()) { it.id }
        val resolvedAgendaAuditEntries = conflictResolver.mergeAgendaAuditEntries(
            local = localAgendaAuditEntries,
            remote = remoteAgendaAuditEntries +
                agendaMergeResult.deduplicationAudits +
                agendaMergeResult.conflictAudits,
        ).filter { it.eventId in validAgendaEventIds }

        val resolvedLaboratories = mergeAuxiliaryEntities(
            local = localLaboratories,
            remote = remoteLaboratories,
            idOf = { it.id },
            hlcOf = { it.hlcTimestamp },
            revisionOf = { it.revision },
            updatedAtOf = { it.updatedAt },
        )
        val validLaboratoryIds = resolvedLaboratories.mapTo(HashSet()) { it.id }
        val fkSafeResolvedExams = baseMergeResult.resolvedExams.map { exam ->
            if (exam.laboratoryId != null && exam.laboratoryId !in validLaboratoryIds) {
                exam.copy(laboratoryId = null)
            } else {
                exam
            }
        }
        val validExamIds = fkSafeResolvedExams.mapTo(HashSet()) { it.id }

        val resolvedMedications = mergeAuxiliaryEntities(
            local = localMedications.map { it.copy(patientId = it.patientId.rebindPatientId()) },
            remote = remoteMedications.map { it.copy(patientId = it.patientId.rebindPatientId()) },
            idOf = { it.id },
            hlcOf = { it.hlcTimestamp },
            revisionOf = { it.revision },
            updatedAtOf = { it.updatedAt },
        )
        val resolvedConditions = mergeAuxiliaryEntities(
            local = localConditions.map { it.copy(patientId = it.patientId.rebindPatientId()) },
            remote = remoteConditions.map { it.copy(patientId = it.patientId.rebindPatientId()) },
            idOf = { it.id },
            hlcOf = { it.hlcTimestamp },
            revisionOf = { it.revision },
            updatedAtOf = { it.updatedAt },
        )
        val resolvedInterferences = mergeAuxiliaryEntities(
            local = localInterferences,
            remote = remoteInterferences,
            idOf = { it.id },
            hlcOf = { it.hlcTimestamp },
            revisionOf = { it.revision },
            updatedAtOf = { it.updatedAt },
        ).filter { it.examId in validExamIds }
        val resolvedComplementaryExams = mergeAuxiliaryEntities(
            local = localComplementaryExams.map { it.copy(patientId = it.patientId.rebindPatientId()) },
            remote = remoteComplementaryExams.map { it.copy(patientId = it.patientId.rebindPatientId()) },
            idOf = { it.id },
            hlcOf = { it.hlcTimestamp },
            revisionOf = { it.revision },
            updatedAtOf = { it.updatedAt },
        )

        val mergeResult = baseMergeResult.copy(
            resolvedExams = fkSafeResolvedExams,
            conflicts = baseMergeResult.conflicts + agendaMergeResult.conflicts,
            resolvedLaboratories = resolvedLaboratories,
            resolvedMedications = resolvedMedications,
            resolvedConditions = resolvedConditions,
            resolvedInterferences = resolvedInterferences,
            resolvedComplementaryExams = resolvedComplementaryExams,
            resolvedAgendaEvents = agendaMergeResult.resolvedEvents,
            resolvedAgendaAuditEntries = resolvedAgendaAuditEntries,
        )

        val effectiveProfileUuid = mergeResult.mergedProfile?.id
            ?: remoteBundle?.profileUuid
            ?: return SyncCycleOutcome(
                result = SyncResult.OfflineSkipped("No patient profile available to synchronize"),
                mergeResult = mergeResult,
            )

        val consolidatedBundle = VaultBackupBundle(
            schemaVersion = SCHEMA_VERSION,
            profileUuid = effectiveProfileUuid,
            exportedAt = nowMs,
            deviceId = deviceId,
            profile = mergeResult.mergedProfile?.toSyncRecord(),
            psaExams = mergeResult.resolvedExams.map { it.toSyncRecord() },
            laboratories = resolvedLaboratories.map { it.toSyncRecord() },
            medications = resolvedMedications.map { it.toSyncRecord() },
            conditions = resolvedConditions.map { it.toSyncRecord() },
            interferences = resolvedInterferences.map { it.toSyncRecord() },
            complementaryExams = resolvedComplementaryExams.map { it.toSyncRecord() },
            agendaEvents = agendaMergeResult.resolvedEvents.map { it.toSyncRecord() },
            agendaAuditEntries = resolvedAgendaAuditEntries.map { it.toSyncRecord() },
        )

        val pushResult = pushSnapshot(
            accessToken = accessToken,
            syncDek = syncDek,
            bundle = consolidatedBundle,
            keyVersion = keyVersion,
        )

        val enrichedResult = when (pushResult) {
            is SyncResult.Success -> pushResult.copy(
                mergedExamsCount = mergeResult.resolvedExams.size,
                conflictsDetected = mergeResult.conflicts.size,
            )
            else -> pushResult
        }

        return SyncCycleOutcome(
            result = enrichedResult,
            mergeResult = mergeResult,
        )
    }

    private fun <T> mergeAuxiliaryEntities(
        local: List<T>,
        remote: List<T>,
        idOf: (T) -> String,
        hlcOf: (T) -> String,
        revisionOf: (T) -> Long,
        updatedAtOf: (T) -> Long,
    ): List<T> {
        val localById = local.associateBy(idOf)
        val remoteById = remote.associateBy(idOf)
        val allIds = (localById.keys + remoteById.keys).sorted()
        return allIds.map { id ->
            val l = localById[id]
            val r = remoteById[id]
            when {
                l == null -> r!!
                r == null -> l
                else -> {
                    val hlcL = hlcOf(l)
                    val hlcR = hlcOf(r)
                    val remoteWins = when {
                        hlcR.isNotBlank() && hlcL.isNotBlank() && hlcR != hlcL -> hlcR > hlcL
                        revisionOf(r) != revisionOf(l) -> revisionOf(r) > revisionOf(l)
                        else -> updatedAtOf(r) > updatedAtOf(l)
                    }
                    if (remoteWins) r else l
                }
            }
        }
    }

    private fun encryptToEnvelopeBytes(
        syncDek: ByteArray,
        plaintext: ByteArray,
        profileUuid: String,
        keyVersion: Int,
        uploadTimestamp: Long,
        fileRole: String,
    ): ByteArray {
        val aad = VaultAad(
            formatVersion = FORMAT_VERSION,
            profileUuid = profileUuid,
            keyVersion = keyVersion,
            uploadTimestamp = uploadTimestamp,
            fileRole = fileRole,
        )
        val encrypted = vaultCryptoEngine.encryptPayload(
            syncDek = syncDek,
            plaintext = plaintext,
            aad = aad,
        )
        val encoder = Base64.getEncoder()
        val envelope = EncryptedVaultEnvelope(
            formatVersion = FORMAT_VERSION,
            profileUuid = profileUuid,
            keyVersion = keyVersion,
            uploadTimestamp = uploadTimestamp,
            ivBase64 = encoder.encodeToString(encrypted.iv),
            ciphertextBase64 = encoder.encodeToString(encrypted.ciphertext),
        )
        return json.encodeToString(envelope).toByteArray(StandardCharsets.UTF_8)
    }

    private inline fun <reified T> decryptEnvelopeAs(
        syncDek: ByteArray,
        rawEnvelopeBytes: ByteArray,
        expectedFileRole: String,
    ): T {
        val plaintext = decryptEnvelopeRaw(
            syncDek = syncDek,
            rawEnvelopeBytes = rawEnvelopeBytes,
            expectedFileRole = expectedFileRole,
        )
        return json.decodeFromString(String(plaintext, StandardCharsets.UTF_8))
    }

    private fun decryptEnvelopeRaw(
        syncDek: ByteArray,
        rawEnvelopeBytes: ByteArray,
        expectedFileRole: String,
    ): ByteArray {
        val envelope = json.decodeFromString<EncryptedVaultEnvelope>(
            String(rawEnvelopeBytes, StandardCharsets.UTF_8),
        )
        val decoder = Base64.getDecoder()
        val payload = EncryptedPayload(
            iv = decoder.decode(envelope.ivBase64),
            ciphertext = decoder.decode(envelope.ciphertextBase64),
        )
        val aad = VaultAad(
            formatVersion = envelope.formatVersion,
            profileUuid = envelope.profileUuid,
            keyVersion = envelope.keyVersion,
            uploadTimestamp = envelope.uploadTimestamp,
            fileRole = expectedFileRole,
        )
        return vaultCryptoEngine.decryptPayload(
            syncDek = syncDek,
            payload = payload,
            aad = aad,
        )
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    companion object {
        const val FORMAT_VERSION = 1
        const val SCHEMA_VERSION = 3
        const val VAULT_HEADER_FILE_NAME = "vault_header.json"
        const val MANIFEST_FILE_NAME = "sync_manifest.json.enc"
        const val SNAPSHOT_FILE_PREFIX = "vault_snapshot_v"
        const val ENCRYPTED_SUFFIX = ".enc"
        const val FILE_ROLE_MANIFEST = "sync_manifest"
        const val FILE_ROLE_SNAPSHOT = "vault_snapshot"

        const val ERROR_CODE_AEAD_TAMPERED = "AEAD_BAD_TAG"
        const val ERROR_CODE_CHECKSUM_MISMATCH = "SNAPSHOT_SHA256_MISMATCH"
        const val ERROR_CODE_INVALID_PAYLOAD = "INVALID_SYNC_PAYLOAD"
        const val ERROR_CODE_IDENTITY_CORRUPTED = "IDENTITY_CORRUPTED"
        const val ERROR_CODE_VERSION_VECTOR_LIMIT_EXCEEDED = "VERSION_VECTOR_LIMIT_EXCEEDED"
    }
}
