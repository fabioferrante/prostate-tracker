package com.prostatetracker.core.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import com.prostatetracker.core.database.DatabaseTransactionRunner
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.database.dao.ClinicalConditionDao
import com.prostatetracker.core.database.dao.ComplementaryExamDao
import com.prostatetracker.core.database.dao.LaboratoryDao
import com.prostatetracker.core.database.dao.MedicationRecordDao
import com.prostatetracker.core.database.dao.PatientProfileDao
import com.prostatetracker.core.database.dao.PreAnalyticalInterferenceDao
import com.prostatetracker.core.database.dao.PsaExamDao
import com.prostatetracker.core.database.dao.SyncDao
import com.prostatetracker.core.database.entity.SyncMetadataEntity
import com.prostatetracker.core.security.InstallationIdentityCorruptedException
import com.prostatetracker.core.security.KeystoreManager
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.security.WrappedKeyMaterial
import com.prostatetracker.core.sync.di.InMemorySyncKeySession
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import java.util.Optional
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Worker Hilt/WorkManager para sincronização E2EE assíncrona com o Google Drive `appDataFolder`.
 *
 * - Exige `Constraints(NetworkType.CONNECTED)`.
 * - Respeita integralmente o modo offline (`DISABLED` / `NotConfigured`).
 * - Em HTTP `401`/`403` (`AuthRequired`) ou adulteração criptográfica (`PermanentFailure`),
 *   retorna `Result.failure()` sem entrar em loop de retry, preservando 100% dos dados locais (`TC-060`).
 */
@HiltWorker
class DriveSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val authorizationProvider: DriveAuthorizationProvider,
    private val keySessionProvider: SyncKeySessionProvider,
    private val orchestrator: DriveSyncOrchestrator,
    private val patientProfileDao: PatientProfileDao,
    private val psaExamDao: PsaExamDao,
    private val laboratoryDao: LaboratoryDao,
    private val medicationRecordDao: MedicationRecordDao,
    private val clinicalConditionDao: ClinicalConditionDao,
    private val preAnalyticalInterferenceDao: PreAnalyticalInterferenceDao,
    private val complementaryExamDao: ComplementaryExamDao,
    private val agendaDao: AgendaDao,
    private val syncDao: SyncDao,
    private val securePreferencesStore: SecurePreferencesStore,
    private val keystoreManager: KeystoreManager,
    private val transactionRunner: DatabaseTransactionRunner,
    private val postSyncAgendaReconciler: Optional<PostSyncAgendaReconciler>,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentMeta = syncDao.getSyncMetadata()
        Log.i(TAG_SYNC_AUTH, "step=11_worker_start hasMeta=${currentMeta != null} status=${currentMeta?.syncStatus}")
        if (currentMeta == null || currentMeta.syncStatus == SyncStatus.DISABLED.name) {
            return Result.success()
        }

        val authState = authorizationProvider.getAuthorizationState()
        Log.i(TAG_SYNC_AUTH, "step=11_worker_auth state=${authState.javaClass.simpleName}")
        val accessToken = when (authState) {
            is DriveAuthState.NotConfigured -> {
                updateMetadata(
                    current = currentMeta,
                    status = SyncStatus.ERROR_AUTH_REQUIRED,
                    errorCode = "AUTH_NOT_CONFIGURED",
                )
                return Result.failure()
            }
            is DriveAuthState.Unauthorized -> {
                updateMetadata(
                    current = currentMeta,
                    status = SyncStatus.ERROR_AUTH_REQUIRED,
                    errorCode = "AUTH_UNAUTHORIZED",
                )
                return Result.failure()
            }
            is DriveAuthState.ResolutionRequired -> {
                updateMetadata(
                    current = currentMeta,
                    status = SyncStatus.ERROR_AUTH_REQUIRED,
                    errorCode = "AUTH_RESOLUTION_REQUIRED",
                )
                return Result.failure()
            }
            is DriveAuthState.Authorized -> authState.accessToken
        }

        val syncDek = resolveSyncDek()
        if (syncDek == null) {
            updateMetadata(
                current = currentMeta,
                status = SyncStatus.ERROR_PERMANENT,
                errorCode = "SYNC_KEY_LOCKED",
            )
            return Result.failure()
        }

        // Garantia G1 (fail-closed): exige identidade causal válida por instalação antes de sincronizar
        val localDeviceId = try {
            securePreferencesStore.requireValidLocalDeviceId()
        } catch (_: InstallationIdentityCorruptedException) {
            syncDek.fill(0)
            updateMetadata(
                current = currentMeta,
                status = SyncStatus.ERROR_PERMANENT,
                errorCode = DriveSyncOrchestrator.ERROR_CODE_IDENTITY_CORRUPTED,
            )
            return Result.failure()
        }

        return try {
            updateMetadata(current = currentMeta, status = SyncStatus.SYNCING, errorCode = null)

            val localProfile = patientProfileDao.getPrimaryProfile()
            val localLaboratories = laboratoryDao.getAll()
            val localExams = if (localProfile != null) {
                psaExamDao.getChronologicalByPatient(localProfile.id)
            } else {
                emptyList()
            }
            val localMedications = if (localProfile != null) {
                medicationRecordDao.getByPatient(localProfile.id)
            } else {
                emptyList()
            }
            val localConditions = if (localProfile != null) {
                clinicalConditionDao.getByPatient(localProfile.id)
            } else {
                emptyList()
            }
            val localInterferences = if (localProfile != null) {
                preAnalyticalInterferenceDao.getByPatient(localProfile.id)
            } else {
                emptyList()
            }
            val localComplementaryExams = if (localProfile != null) {
                complementaryExamDao.getByPatient(localProfile.id)
            } else {
                emptyList()
            }
            val localAgendaEvents = agendaDao.getAllIncludingDeletedForSync()
            val localAgendaAuditEntries = agendaDao.getAllAuditForSync()

            val pendingOutbox = syncDao.getPendingOutbox()
            val outcome = orchestrator.synchronize(
                accessToken = accessToken,
                syncDek = syncDek,
                localProfile = localProfile,
                localExams = localExams,
                deviceId = localDeviceId,
                localLaboratories = localLaboratories,
                localMedications = localMedications,
                localConditions = localConditions,
                localInterferences = localInterferences,
                localComplementaryExams = localComplementaryExams,
                localAgendaEvents = localAgendaEvents,
                localAgendaAuditEntries = localAgendaAuditEntries,
            )

            when (val result = outcome.result) {
                is SyncResult.Success -> {
                    val finalStatus = if (result.conflictsDetected > 0) {
                        SyncStatus.CONFLICT_PENDING
                    } else {
                        SyncStatus.IDLE_SYNCED
                    }
                    transactionRunner.runInTransaction {
                        outcome.mergeResult?.let { merged ->
                            merged.resolvedLaboratories.forEach { laboratoryDao.upsert(it) }
                            merged.mergedProfile?.let { canonicalProfile ->
                                patientProfileDao.upsert(canonicalProfile)
                                // Se o perfil local de onboarding tinha UUID diferente do perfil canônico
                                // restaurado do cofre, faz soft-delete do placeholder para que
                                // observePrimaryProfile() aponte exclusivamente para o perfil unificado.
                                if (localProfile != null && localProfile.id != canonicalProfile.id) {
                                    patientProfileDao.softDelete(localProfile.id, System.currentTimeMillis())
                                }
                            }
                            merged.resolvedExams.forEach { psaExamDao.upsert(it) }
                            if (merged.resolvedInterferences.isNotEmpty()) {
                                preAnalyticalInterferenceDao.upsertAll(merged.resolvedInterferences)
                            }
                            merged.resolvedMedications.forEach { medicationRecordDao.upsert(it) }
                            merged.resolvedConditions.forEach { clinicalConditionDao.upsert(it) }
                            merged.resolvedComplementaryExams.forEach { complementaryExamDao.upsert(it) }
                            if (merged.resolvedAgendaEvents.isNotEmpty()) {
                                agendaDao.upsertEvents(merged.resolvedAgendaEvents)
                            }
                            if (merged.resolvedAgendaAuditEntries.isNotEmpty()) {
                                agendaDao.appendAudits(merged.resolvedAgendaAuditEntries)
                            }
                            merged.conflicts.forEach { syncDao.upsertConflict(it) }
                        }
                        if (pendingOutbox.isNotEmpty()) {
                            syncDao.clearOutbox(pendingOutbox.map { it.id })
                        }
                        syncDao.upsertSyncMetadata(
                            currentMeta.copy(
                                deviceId = localDeviceId,
                                lastSyncAt = System.currentTimeMillis(),
                                lastErrorCode = null,
                                syncStatus = finalStatus.name,
                            ),
                        )
                    }
                    postSyncAgendaReconciler.orElse(NoOpPostSyncAgendaReconciler).onPostSyncReconcile()
                    Result.success()
                }

                is SyncResult.OfflineSkipped -> {
                    syncDao.upsertSyncMetadata(
                        currentMeta.copy(
                            lastSyncAt = currentMeta.lastSyncAt ?: System.currentTimeMillis(),
                            lastErrorCode = null,
                            syncStatus = SyncStatus.IDLE_SYNCED.name,
                        ),
                    )
                    Result.success()
                }

                is SyncResult.AuthRequired -> {
                    // TC-060: preserva 100% dos dados locais, descarta token de sessão expirado/revogado e interrompe retries
                    authorizationProvider.clearSessionAccessToken()
                    updateMetadata(
                        current = currentMeta,
                        status = SyncStatus.ERROR_AUTH_REQUIRED,
                        errorCode = "HTTP_${result.httpCode ?: 401}",
                    )
                    Result.failure()
                }

                is SyncResult.TransientFailure -> {
                    updateMetadata(
                        current = currentMeta,
                        status = SyncStatus.ERROR_TRANSIENT,
                        errorCode = "TRANSIENT_ERROR",
                    )
                    if (result.retryable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                }

                is SyncResult.PermanentFailure -> {
                    updateMetadata(
                        current = currentMeta,
                        status = SyncStatus.ERROR_PERMANENT,
                        errorCode = result.code,
                    )
                    Result.failure()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateMetadata(
                current = currentMeta,
                status = SyncStatus.ERROR_TRANSIENT,
                errorCode = e.javaClass.simpleName,
            )
            Result.failure()
        } finally {
            syncDek.fill(0)
        }
    }

    private suspend fun resolveSyncDek(): ByteArray? {
        keySessionProvider.getActiveSyncDek()?.let { return it }
        val wrappedCompact = runCatching {
            securePreferencesStore.currentPreferences().syncDekWrappedBase64
        }.getOrNull() ?: return null
        if (wrappedCompact.isBlank()) return null

        val unwrapped = runCatching {
            keystoreManager.unwrapDek(WrappedKeyMaterial.fromCompactString(wrappedCompact))
        }.getOrNull() ?: return null

        if (keySessionProvider is InMemorySyncKeySession) {
            keySessionProvider.setSyncDek(unwrapped)
        }
        return unwrapped
    }

    private suspend fun updateMetadata(
        current: SyncMetadataEntity,
        status: SyncStatus,
        errorCode: String?,
    ) {
        syncDao.upsertSyncMetadata(
            current.copy(
                syncStatus = status.name,
                lastErrorCode = errorCode,
            ),
        )
    }

    companion object {
        private const val TAG_SYNC_AUTH = "PtSyncAuth"
        const val UNIQUE_WORK_REACTIVE = "pt_sync_reactive"
        const val UNIQUE_WORK_PERIODIC = "pt_sync_periodic"
        const val UNIQUE_WORK_MANUAL = "pt_sync_manual"
        const val MAX_RETRY_ATTEMPTS = 5
        private const val REACTIVE_DEBOUNCE_SECONDS = 15L
        private const val INITIAL_BACKOFF_SECONDS = 30L

        fun connectedConstraints(requireBatteryNotLow: Boolean = false): Constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(requireBatteryNotLow)
                .build()

        fun buildReactiveWorkRequest(): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<DriveSyncWorker>()
                .setConstraints(connectedConstraints())
                .setInitialDelay(REACTIVE_DEBOUNCE_SECONDS, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()

        fun buildManualWorkRequest(): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<DriveSyncWorker>()
                .setConstraints(connectedConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()

        fun buildPeriodicWorkRequest(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<DriveSyncWorker>(12, TimeUnit.HOURS, 2, TimeUnit.HOURS)
                .setConstraints(connectedConstraints(requireBatteryNotLow = true))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
    }
}
