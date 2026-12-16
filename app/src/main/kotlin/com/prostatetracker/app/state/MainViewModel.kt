package com.prostatetracker.app.state

import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.prostatetracker.app.R
import com.prostatetracker.app.agenda.AgendaNotificationScheduler
import com.prostatetracker.app.analytics.AllowedScreenKey
import com.prostatetracker.app.analytics.AnalyticsTracker
import com.prostatetracker.app.updater.AppUpdateController
import com.prostatetracker.app.updater.AppUpdateUiSection
import com.prostatetracker.app.updater.AppUpdateUiState
import com.prostatetracker.app.updater.InstallLaunchOutcome
import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.app.flavor.DistributionCapabilities
import com.prostatetracker.core.data.agenda.AgendaRepository
import com.prostatetracker.core.data.agenda.ClinicalSuggestionReconciler
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationCoordinator
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationResult
import com.prostatetracker.core.data.mapper.toDomain
import com.prostatetracker.core.data.repository.ExamRepository
import com.prostatetracker.core.data.repository.InterpretationRepository
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.database.ProstateTrackerDatabase
import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.database.dao.SyncDao
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.SyncConflictLogEntity
import com.prostatetracker.core.database.entity.SyncMetadataEntity
import com.prostatetracker.core.designsystem.components.PtSyncState
import com.prostatetracker.core.guidelines.GuidelineProfileSpec
import com.prostatetracker.core.guidelines.GuidelineReference
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GermlineMutation
import com.prostatetracker.core.model.GuidelineDefaults
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventAuditEntry
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.personal.PersonalAttentionConfig
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluation
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluator
import com.prostatetracker.core.model.personal.PersonalThresholdValidationError
import com.prostatetracker.core.model.personal.PersonalThresholdValidationResult
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.security.DualWrapHeader
import com.prostatetracker.core.security.KeystoreManager
import com.prostatetracker.core.security.LockState
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.security.SessionLockManager
import com.prostatetracker.core.security.SessionLockSnapshot
import com.prostatetracker.core.security.ThemeMode as SecurityThemeMode
import com.prostatetracker.core.security.VaultCryptoEngine
import com.prostatetracker.core.security.WrappedKeyMaterial
import com.prostatetracker.core.sync.DriveAuthState
import com.prostatetracker.core.sync.DriveAuthorizationProvider
import com.prostatetracker.core.sync.DriveSyncOrchestrator
import com.prostatetracker.core.sync.DriveSyncWorker
import com.prostatetracker.core.sync.RemoteVaultInspection
import com.prostatetracker.core.sync.SyncConflictResolver
import com.prostatetracker.core.sync.SyncResult
import com.prostatetracker.core.sync.SyncStatus
import com.prostatetracker.core.sync.VaultBackupBundle
import com.prostatetracker.core.sync.di.InMemorySyncKeySession
import com.prostatetracker.core.sync.toSyncRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.AEADBadTagException
import javax.inject.Inject

enum class PendingSyncAuthAction {
    CONNECT_AND_SYNC,
    MANUAL_SYNC,
    ENABLE_SYNC,
    UNLOCK_OR_SETUP_VAULT,
    RESET_REMOTE_VAULT,
}

/**
 * Estado do diálogo de confirmação explícita pós-exame (`D-B3` Opção B).
 */
data class PendingExamLinkConfirmation(
    val exam: PsaExam,
    val candidateEvents: List<AgendaEvent>,
)

/**
 * Estado dos modais de proteção e recuperação Zero-Knowledge (`DualWrapHeader` / `vault_header.json`).
 */
sealed interface VaultPassphrasePromptState {
    data class CreateNewVault(
        val isReplacingLegacy: Boolean,
        val isBusy: Boolean = false,
        val errorMessage: String? = null,
    ) : VaultPassphrasePromptState

    data class UnlockExistingVault(
        val header: DualWrapHeader,
        val isBusy: Boolean = false,
        val errorMessage: String? = null,
    ) : VaultPassphrasePromptState

    data class ShowRecoveryKeyOnce(
        val recoveryKey: String,
    ) : VaultPassphrasePromptState
}

data class MainUiState(
    val isLoading: Boolean = true,
    val preferencesLoaded: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val lockSnapshot: SessionLockSnapshot = SessionLockSnapshot(state = LockState.UNLOCKED),
    val capabilities: DistributionCapabilities,
    val agendaCapabilities: AgendaCapabilities = AgendaCapabilities(
        isClinicalSuggestionsEnabled = capabilities.isClinicalInterpretationEnabled,
        isManualAgendaEnabled = true,
    ),
    val profile: PatientProfile? = null,
    val exams: List<PsaExam> = emptyList(),
    val medications: List<MedicationRecord> = emptyList(),
    val complementaryExams: List<ComplementaryExam> = emptyList(),
    val laboratories: List<LaboratoryEntity> = emptyList(),
    val latestSnapshot: ClinicalInterpretationSnapshot? = null,
    val agendaEvents: List<AgendaEvent> = emptyList(),
    val agendaAuditByEventId: Map<String, List<AgendaEventAuditEntry>> = emptyMap(),
    val pendingExamLinkConfirmation: PendingExamLinkConfirmation? = null,
    val pendingAgendaConflicts: List<SyncConflictLogEntity> = emptyList(),
    val pendingOpenAgendaFromNotification: Boolean = false,
    val pendingGoogleAuthResolution: PendingIntent? = null,
    val personalAttentionEvaluation: PersonalAttentionEvaluation = PersonalAttentionEvaluation(
        isActive = false,
        configuredThresholdNgMl = null,
    ),
    val oncologyGateAcknowledged: Boolean = false,
    val syncState: PtSyncState = PtSyncState.Offline,
    val ruleCatalogVersion: String = "1.0.0-v1-2026.12",
    val references: List<GuidelineReference> = emptyList(),
    val profileSpecs: List<GuidelineProfileSpec> = emptyList(),
    val statusMessage: String? = null,
    val syncErrorMessage: String? = null,
    val clinicalEvaluationError: String? = null,
    val isEvaluatingClinical: Boolean = false,
    val vaultPassphrasePrompt: VaultPassphrasePromptState? = null,
) {
    val isOncologyBlocked: Boolean
        get() = profile?.hasAnyOncologyTrigger == true ||
            latestSnapshot?.engineStatus == EngineStatus.ONCOLOGY_BLOCKED

    val isClinicalInterpretationAvailable: Boolean
        get() = capabilities.isClinicalInterpretationEnabled &&
            !isOncologyBlocked &&
            clinicalEvaluationError == null

    val needsOnboarding: Boolean
        get() = !isLoading && profile == null

    val needsOncologyGateScreen: Boolean
        get() = !isLoading && profile != null && isOncologyBlocked && !oncologyGateAcknowledged

    val isBiometricLocked: Boolean
        get() = preferencesLoaded &&
            preferences.biometricEnabled &&
            (lockSnapshot.state == LockState.LOCKED ||
                lockSnapshot.state == LockState.AUTHENTICATING ||
                lockSnapshot.state == LockState.RECOVERY_REQUIRED)

    val canConsumeAgendaDeepLink: Boolean
        get() = pendingOpenAgendaFromNotification &&
            !isBiometricLocked &&
            !needsOnboarding &&
            !needsOncologyGateScreen &&
            !isLoading

    fun agendaBadgeCount(
        today: LocalDate = LocalDate.now(),
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Int {
        val pendingSuggestions = if (agendaCapabilities.isClinicalSuggestionsEnabled && !isOncologyBlocked) {
            agendaEvents.count {
                it.status == AgendaEventStatus.PENDING_REVIEW && !it.isExpired(today, nowEpochMs)
            }
        } else {
            0
        }
        val overdueScheduled = agendaEvents.count {
            (it.status == AgendaEventStatus.SCHEDULED || it.status == AgendaEventStatus.SNOOZED) &&
                it.isExpired(today, nowEpochMs)
        }
        return pendingSuggestions + overdueScheduled
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val patientRepository: PatientRepository,
    private val examRepository: ExamRepository,
    private val interpretationRepository: InterpretationRepository,
    private val preferencesRepository: PreferencesRepository,
    private val sessionLockManager: SessionLockManager,
    private val clinicalEvaluationCoordinator: ClinicalEvaluationCoordinator,
    private val distributionCapabilities: DistributionCapabilities,
    private val agendaCapabilities: AgendaCapabilities,
    private val agendaRepository: AgendaRepository,
    private val clinicalSuggestionReconciler: ClinicalSuggestionReconciler,
    private val agendaNotificationScheduler: AgendaNotificationScheduler,
    private val syncConflictResolver: SyncConflictResolver,
    private val ruleCatalogProvider: RuleCatalogProvider,
    private val driveAuthorizationProvider: DriveAuthorizationProvider,
    private val driveSyncOrchestrator: DriveSyncOrchestrator,
    private val database: ProstateTrackerDatabase,
    private val syncDao: SyncDao,
    private val keystoreManager: KeystoreManager,
    private val securePreferencesStore: SecurePreferencesStore,
    private val vaultCryptoEngine: VaultCryptoEngine,
    private val inMemorySyncKeySession: InMemorySyncKeySession,
    private val analyticsTracker: AnalyticsTracker,
    private val appUpdateController: AppUpdateController,
    val appUpdateUiSection: AppUpdateUiSection,
) : ViewModel() {

    val appUpdateState: StateFlow<AppUpdateUiState> = appUpdateController.uiState

    fun checkForAppUpdates() = appUpdateController.checkForUpdates()
    fun startAppUpdateDownload() = appUpdateController.startDownload()
    fun cancelAppUpdateDownload() = appUpdateController.cancelDownload()
    fun requestAppUpdateInstall(context: Context): InstallLaunchOutcome = appUpdateController.requestInstall(context)
    fun clearAppUpdateError() = appUpdateController.clearError()

    private val clinicalEvaluationMutex = Mutex()
    private val syncAuthContinuationMutex = Mutex()
    private val suppressObserveRecalcCount = AtomicInteger(0)

    @Volatile
    private var pendingSyncAuthAction: PendingSyncAuthAction = PendingSyncAuthAction.CONNECT_AND_SYNC

    private val _uiState = MutableStateFlow(
        MainUiState(
            capabilities = distributionCapabilities,
            agendaCapabilities = agendaCapabilities,
            ruleCatalogVersion = ruleCatalogProvider.catalogVersion,
            references = ruleCatalogProvider.references,
            profileSpecs = ruleCatalogProvider.profileSpecs,
        ),
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { preferencesRepository.getOrCreateLocalDeviceId() }
        }
        observePreferencesAndLock()
        observeSyncMetadata()
        observePendingConflicts()
        observeClinicalData()
        observeLatestSnapshot()
        observeAgendaData()
    }

    private fun observePreferencesAndLock() {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                sessionLockManager.updateBiometricEnabled(prefs.biometricEnabled)
                sessionLockManager.updateLockTimeoutSeconds(prefs.lockTimeoutSeconds)
                analyticsTracker.applyOptInState(true)
                val derivedSync = when {
                    !prefs.syncEnabled -> PtSyncState.Offline
                    prefs.lastSyncEpochMillis != null -> PtSyncState.Synced(
                        formatSyncTime(prefs.lastSyncEpochMillis!!),
                    )
                    else -> PtSyncState.Offline
                }
                _uiState.update { state ->
                    state.copy(
                        preferencesLoaded = true,
                        preferences = prefs,
                        personalAttentionEvaluation = evaluatePersonalAttention(prefs, state.exams),
                        syncState = if (state.syncState == PtSyncState.Syncing || state.syncState == PtSyncState.Error) {
                            state.syncState
                        } else {
                            derivedSync
                        },
                    )
                }
            }
        }

        viewModelScope.launch {
            sessionLockManager.snapshot.collect { lockSnap ->
                _uiState.update { it.copy(lockSnapshot = lockSnap) }
            }
        }
    }

    private fun observeSyncMetadata() {
        viewModelScope.launch {
            syncDao.observeSyncMetadata().collect { meta ->
                if (meta == null) return@collect
                when (meta.syncStatus) {
                    SyncStatus.DISABLED.name -> {
                        val prefs = withContext(Dispatchers.IO) { preferencesRepository.currentPreferences() }
                        if (!prefs.syncEnabled) {
                            _uiState.update { it.copy(syncState = PtSyncState.Offline, syncErrorMessage = null) }
                        }
                    }

                    SyncStatus.SYNCING.name -> {
                        _uiState.update { it.copy(syncState = PtSyncState.Syncing, syncErrorMessage = null) }
                    }

                    SyncStatus.IDLE_SYNCED.name -> {
                        val lastSyncAt = meta.lastSyncAt
                        val prefs = withContext(Dispatchers.IO) { preferencesRepository.currentPreferences() }
                        if (lastSyncAt != null && prefs.syncEnabled) {
                            val savedLastSync = prefs.lastSyncEpochMillis
                            if (savedLastSync == null || lastSyncAt > savedLastSync) {
                                withContext(Dispatchers.IO) {
                                    preferencesRepository.setSyncConfiguration(
                                        syncEnabled = true,
                                        googleAccountEmail = prefs.googleAccountEmail,
                                        lastSyncEpochMillis = lastSyncAt,
                                    )
                                }
                            }
                            _uiState.update {
                                it.copy(
                                    syncState = PtSyncState.Synced(formatSyncTime(lastSyncAt)),
                                    syncErrorMessage = null,
                                )
                            }
                        } else if (!prefs.syncEnabled) {
                            _uiState.update { it.copy(syncState = PtSyncState.Offline, syncErrorMessage = null) }
                        }
                    }

                    SyncStatus.OFFLINE_PENDING.name -> {
                        val prefs = withContext(Dispatchers.IO) { preferencesRepository.currentPreferences() }
                        val lastSyncAt = meta.lastSyncAt
                        val fallback = if (lastSyncAt != null && prefs.syncEnabled) {
                            PtSyncState.Synced(formatSyncTime(lastSyncAt))
                        } else {
                            PtSyncState.Offline
                        }
                        _uiState.update { it.copy(syncState = fallback, syncErrorMessage = null) }
                    }

                    SyncStatus.CONFLICT_PENDING.name -> {
                        val conflictMsg = meta.lastErrorCode?.takeIf { it.isNotBlank() }
                            ?: "CONFLICT_PENDING"
                        _uiState.update {
                            it.copy(
                                syncState = PtSyncState.Error,
                                syncErrorMessage = conflictMsg,
                            )
                        }
                    }

                    SyncStatus.ERROR_AUTH_REQUIRED.name,
                    SyncStatus.ERROR_TRANSIENT.name,
                    SyncStatus.ERROR_PERMANENT.name -> {
                        val errorMsg = meta.lastErrorCode?.takeIf { it.isNotBlank() } ?: meta.syncStatus
                        _uiState.update {
                            it.copy(
                                syncState = PtSyncState.Error,
                                syncErrorMessage = errorMsg,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun observePendingConflicts() {
        viewModelScope.launch {
            syncDao.observePendingConflicts().collect { conflicts ->
                val agendaConflicts = conflicts.filter {
                    it.entityType == SyncConflictResolver.ENTITY_TYPE_AGENDA_EVENT
                }
                _uiState.update { it.copy(pendingAgendaConflicts = agendaConflicts) }
            }
        }
    }

    private fun observeAgendaData() {
        viewModelScope.launch {
            patientRepository.observePrimaryProfile()
                .flatMapLatest { profile ->
                    if (profile == null) {
                        flowOf(emptyList())
                    } else {
                        agendaRepository.observeEvents(profile.id)
                    }
                }
                .collect { rawEvents ->
                    // TB-047: No storeNeutral, oculta CLINICAL_SUGGESTION na UI sem apagar do Room
                    val visibleEvents = agendaCapabilities.filterVisibleEvents(rawEvents)
                    _uiState.update { it.copy(agendaEvents = visibleEvents) }
                }
        }
    }

    private fun observeClinicalData() {
        viewModelScope.launch {
            patientRepository.observePrimaryProfile()
                .flatMapLatest { profile ->
                    if (profile == null) {
                        flowOf(ClinicalBundle(profile = null))
                    } else {
                        // A2-02: observeLatestSnapshot removido deste combine para eliminar qualquer
                        // loop de escrita no Room; ele é observado em fluxo read-only separado.
                        combine(
                            examRepository.observePsaExams(profile.id),
                            examRepository.observeMedications(profile.id),
                            examRepository.observeComplementaryExams(profile.id),
                            examRepository.observeLaboratories(),
                        ) { exams, meds, comp, labs ->
                            ClinicalBundle(
                                profile = profile,
                                exams = exams.sortedBy { it.collectionDate },
                                medications = meds,
                                complementaryExams = comp,
                                laboratories = labs,
                            )
                        }
                    }
                }
                .collect { bundle ->
                    _uiState.update { current ->
                        current.copy(
                            isLoading = false,
                            profile = bundle.profile,
                            exams = bundle.exams,
                            medications = bundle.medications,
                            complementaryExams = bundle.complementaryExams,
                            laboratories = bundle.laboratories,
                            latestSnapshot = if (bundle.profile == null) null else current.latestSnapshot,
                            personalAttentionEvaluation = evaluatePersonalAttention(current.preferences, bundle.exams),
                        )
                    }
                    // MÉDIO-03: evita disparo paralelo duplicado sem triggerExamId enquanto savePsaExam() executa
                    if (bundle.profile != null &&
                        distributionCapabilities.isClinicalInterpretationEnabled &&
                        suppressObserveRecalcCount.get() == 0
                    ) {
                        recalculateClinicalSnapshot(bundle.profile.id)
                    }
                }
        }
    }

    /**
     * A2-02: Observador dedicado (somente leitura) do último snapshot clínico persistido,
     * totalmente desacoplado do gatilho de escrita `recalculateClinicalSnapshot`.
     */
    private fun observeLatestSnapshot() {
        viewModelScope.launch {
            patientRepository.observePrimaryProfile()
                .flatMapLatest { profile ->
                    if (profile == null || !distributionCapabilities.isClinicalInterpretationEnabled) {
                        flowOf(null)
                    } else {
                        interpretationRepository.observeLatestSnapshot(profile.id)
                    }
                }
                .collect { snapshotEntity ->
                    _uiState.update { current ->
                        ClinicalEvaluationStateReducer.onPersistedSnapshotObserved(
                            current = current,
                            persistedEntity = snapshotEntity,
                            rulesetSha256 = ruleCatalogProvider.rulesetSha256,
                        )
                    }
                }
        }
    }

    private fun recalculateClinicalSnapshot(patientId: String, triggerExamId: String? = null) {
        // A2-05: Nunca executa nem persiste snapshot interpretativo no flavor storeNeutral
        if (!distributionCapabilities.isClinicalInterpretationEnabled) return
        viewModelScope.launch {
            recalculateClinicalSnapshotSuspending(patientId, triggerExamId)
        }
    }

    private suspend fun recalculateClinicalSnapshotSuspending(
        patientId: String,
        triggerExamId: String? = null,
    ) {
        if (!distributionCapabilities.isClinicalInterpretationEnabled) return
        clinicalEvaluationMutex.withLock {
            _uiState.update { ClinicalEvaluationStateReducer.onEvaluationStarted(it) }
            val result = withContext(Dispatchers.IO) {
                clinicalEvaluationCoordinator.evaluateAndPersistResult(
                    patientId = patientId,
                    triggerExamId = triggerExamId,
                )
            }
            _uiState.update { current ->
                ClinicalEvaluationStateReducer.onEvaluationFinished(current, result)
            }
            // M-01: SOMENTE reconcilia sugestões clínicas quando avaliação clínica foi bem-sucedida
            if (result is ClinicalEvaluationResult.Success && _uiState.value.clinicalEvaluationError == null) {
                withContext(Dispatchers.IO) {
                    clinicalSuggestionReconciler.reconcileFromLatestEvaluation(
                        patientId = patientId,
                        snapshot = result.snapshot,
                    )
                    agendaNotificationScheduler.reconcileAllFromDatabase()
                }
            }
        }
    }

    fun completeOnboarding(
        birthDate: LocalDate,
        hasPriorProstateCancerDiagnosis: Boolean,
        onActiveSurveillance: Boolean,
        hasPriorRadicalProstatectomy: Boolean,
        hasPriorProstateRadiotherapy: Boolean,
        onAndrogenDeprivationTherapy: Boolean,
        hasFamilyHistory: Boolean?,
        isBlackOrAfricanAncestry: Boolean?,
        uses5AriStatus: Boolean?,
    ) {
        viewModelScope.launch {
            val langTag = _uiState.value.preferences.languageTag
            val defaultGuideline = GuidelineDefaults.defaultForLanguageTag(langTag)
            val newProfile = PatientProfile(
                id = UuidV7Generator.generate(),
                birthDate = birthDate,
                guidelineProfile = defaultGuideline,
                hasPriorProstateCancerDiagnosis = hasPriorProstateCancerDiagnosis,
                onActiveSurveillance = onActiveSurveillance,
                hasPriorRadicalProstatectomy = hasPriorRadicalProstatectomy,
                hasPriorProstateRadiotherapy = hasPriorProstateRadiotherapy,
                onAndrogenDeprivationTherapy = onAndrogenDeprivationTherapy,
                hasFamilyHistoryProstateCancer = hasFamilyHistory,
                isBlackOrAfricanAncestry = isBlackOrAfricanAncestry,
                uses5AriStatus = uses5AriStatus,
            )
            withContext(Dispatchers.IO) {
                patientRepository.saveProfile(newProfile)
                preferencesRepository.setGuidelineProfile(defaultGuideline.name)
            }
            _uiState.update {
                it.copy(
                    oncologyGateAcknowledged = !newProfile.hasAnyOncologyTrigger,
                )
            }
            recalculateClinicalSnapshot(newProfile.id)
        }
    }

    fun acknowledgeOncologyBlockedMode() {
        _uiState.update { it.copy(oncologyGateAcknowledged = true) }
    }

    fun saveProfile(
        birthDate: LocalDate,
        guidelineProfile: GuidelineProfile,
        hasPriorProstateCancerDiagnosis: Boolean,
        onActiveSurveillance: Boolean,
        hasPriorRadicalProstatectomy: Boolean,
        hasPriorProstateRadiotherapy: Boolean,
        onAndrogenDeprivationTherapy: Boolean,
        hasFamilyHistory: Boolean?,
        hasFirstDegreeUnder65: Boolean?,
        hasMultipleFirstDegree: Boolean?,
        isBlackOrAfricanAncestry: Boolean?,
        germlineMutations: Set<GermlineMutation>,
        hasHighPolygenicRiskScore: Boolean,
        hasLuts: Boolean,
        hasVisibleHematuria: Boolean,
        hasSuspiciousDre: Boolean,
        uses5AriStatus: Boolean?,
        fiveAriType: MedicationType? = null,
        fiveAriDosage: FiveAriDosage? = null,
        fiveAriStartDate: LocalDate? = null,
    ) {
        viewModelScope.launch {
            val existing = _uiState.value.profile
            val wasBlocked = existing?.hasAnyOncologyTrigger == true
            val updated = PatientProfile(
                id = existing?.id ?: UuidV7Generator.generate(),
                birthDate = birthDate,
                guidelineProfile = guidelineProfile,
                hasPriorProstateCancerDiagnosis = hasPriorProstateCancerDiagnosis,
                onActiveSurveillance = onActiveSurveillance,
                hasPriorRadicalProstatectomy = hasPriorRadicalProstatectomy,
                hasPriorProstateRadiotherapy = hasPriorProstateRadiotherapy,
                onAndrogenDeprivationTherapy = onAndrogenDeprivationTherapy,
                hasFamilyHistoryProstateCancer = hasFamilyHistory,
                hasFirstDegreeRelativeDiagnosedUnder65 = hasFirstDegreeUnder65,
                hasMultipleFirstDegreeRelatives = hasMultipleFirstDegree,
                isBlackOrAfricanAncestry = isBlackOrAfricanAncestry,
                hasBrcaOrHereditaryMutation = germlineMutations.isNotEmpty(),
                germlineMutations = germlineMutations,
                hasHighPolygenicRiskScore = hasHighPolygenicRiskScore,
                hasLuts = hasLuts,
                hasVisibleHematuria = hasVisibleHematuria,
                hasSuspiciousDre = hasSuspiciousDre,
                uses5AriStatus = uses5AriStatus,
            )
            withContext(Dispatchers.IO) {
                patientRepository.saveProfile(updated)
                preferencesRepository.setGuidelineProfile(guidelineProfile.name)
                if (uses5AriStatus == true && fiveAriType != null &&
                    (fiveAriType == MedicationType.FINASTERIDE || fiveAriType == MedicationType.DUTASTERIDE) &&
                    fiveAriStartDate != null && !fiveAriStartDate.isAfter(LocalDate.now())
                ) {
                    val med = MedicationRecord(
                        id = UuidV7Generator.generate(),
                        type = fiveAriType,
                        dosage = fiveAriDosage,
                        startDate = fiveAriStartDate,
                        isContinuousUse = true,
                        isActive = true,
                    )
                    examRepository.saveMedication(updated.id, med)
                }
            }
            if (updated.hasAnyOncologyTrigger && !wasBlocked) {
                _uiState.update { it.copy(oncologyGateAcknowledged = false) }
            }
            recalculateClinicalSnapshot(updated.id)
        }
    }

    fun savePsaExam(
        existingExamId: String?,
        psaTotalOriginal: BigDecimal?,
        psaFreeOriginal: BigDecimal?,
        originalUnit: PsaUnit,
        isUndetectable: Boolean,
        detectionLimitNgMl: BigDecimal?,
        collectionDate: LocalDate,
        laboratoryName: String?,
        assayMethod: String?,
        calibrationStandard: CalibrationStandard,
        interferences: Set<InterferenceType>,
        notes: String?,
        labProtocolCode: String?,
        prostateVolumeCc: BigDecimal?,
        lengthCm: BigDecimal?,
        widthCm: BigDecimal?,
        heightCm: BigDecimal?,
        imagingModality: ImagingModality,
        piradsScore: Int?,
        onSaved: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            val profile = _uiState.value.profile ?: return@launch
            val isNewExam = existingExamId.isNullOrBlank()
            suppressObserveRecalcCount.incrementAndGet()
            try {
                val (savedExamId, savedExam) = withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val normalizedLabName = laboratoryName?.trim()?.takeIf { it.isNotEmpty() }
                    val labId = if (normalizedLabName != null) {
                        val existingLab = _uiState.value.laboratories.firstOrNull {
                            it.normalizedName.equals(normalizedLabName.lowercase(), ignoreCase = true)
                        }
                        if (existingLab != null) {
                            existingLab.id
                        } else {
                            val newLabId = UuidV7Generator.generate(now)
                            examRepository.saveLaboratory(
                                LaboratoryEntity(
                                    id = newLabId,
                                    name = normalizedLabName,
                                    normalizedName = normalizedLabName.lowercase(),
                                    defaultAssayMethod = assayMethod?.takeIf { it.isNotBlank() } ?: "UNKNOWN",
                                    calibrationStandard = calibrationStandard,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            newLabId
                        }
                    } else {
                        null
                    }

                    val exam = PsaExam(
                        id = existingExamId?.takeIf { it.isNotBlank() } ?: UuidV7Generator.generate(now),
                        psaTotalOriginal = if (isUndetectable) null else psaTotalOriginal,
                        psaFreeOriginal = psaFreeOriginal,
                        originalUnit = originalUnit,
                        psaFreeUnit = if (psaFreeOriginal != null) originalUnit else null,
                        isUndetectable = isUndetectable,
                        detectionLimitNgMl = if (isUndetectable) detectionLimitNgMl else null,
                        collectionDate = collectionDate,
                        laboratoryId = labId,
                        laboratoryName = normalizedLabName,
                        assayMethod = assayMethod?.trim()?.takeIf { it.isNotEmpty() },
                        calibrationStandard = calibrationStandard,
                        interferences = interferences,
                    )

                    val examId = examRepository.savePsaExam(
                        patientId = profile.id,
                        exam = exam,
                        notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                        labProtocolCode = labProtocolCode?.trim()?.takeIf { it.isNotEmpty() },
                    )

                    val hasImaging = prostateVolumeCc != null ||
                        (lengthCm != null && widthCm != null && heightCm != null) ||
                        piradsScore != null
                    if (hasImaging) {
                        examRepository.saveComplementaryExam(
                            patientId = profile.id,
                            exam = ComplementaryExam(
                                id = UuidV7Generator.generate(now + 1),
                                prostateVolumeCc = prostateVolumeCc,
                                lengthCm = lengthCm,
                                widthCm = widthCm,
                                heightCm = heightCm,
                                modality = imagingModality,
                                examDate = collectionDate,
                                piradsScore = piradsScore,
                            ),
                        )
                    }

                    examId to exam.copy(id = examId)
                }

                // D-B3 Opção B: Confirmação explícita pós-exame (nunca conclui automaticamente)
                if (isNewExam) {
                    val eligibleCandidates = withContext(Dispatchers.IO) {
                        agendaRepository.findEligiblePsaEventsForExamConfirmation(
                            patientId = profile.id,
                            exam = savedExam,
                        )
                    }
                    val visibleCandidates = agendaCapabilities.filterVisibleEvents(eligibleCandidates)
                    if (visibleCandidates.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                pendingExamLinkConfirmation = PendingExamLinkConfirmation(
                                    exam = savedExam,
                                    candidateEvents = visibleCandidates,
                                ),
                            )
                        }
                    }
                }

                recalculateClinicalSnapshotSuspending(profile.id, triggerExamId = savedExamId)
                onSaved(savedExamId)
            } finally {
                suppressObserveRecalcCount.decrementAndGet()
            }
        }
    }

    fun deletePsaExam(examId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val profile = _uiState.value.profile ?: return@launch
            withContext(Dispatchers.IO) {
                examRepository.softDeletePsaExam(examId)
            }
            recalculateClinicalSnapshot(profile.id)
            onDeleted()
        }
    }

    fun setThemeMode(themeMode: SecurityThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setThemeMode(themeMode)
        }
        analyticsTracker.trackThemeChanged(themeMode.name.lowercase())
    }

    fun setLanguageTag(languageTag: String) {
        if (languageTag !in ALLOWED_LANGUAGE_TAGS) return
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setLanguageTag(languageTag)
        }
        analyticsTracker.trackLanguageChanged(languageTag)
    }

    fun setAnalyticsOptInEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            securePreferencesStore.setAnalyticsOptInEnabled(enabled)
        }
        analyticsTracker.applyOptInState(enabled)
    }

    fun trackGenericScreenOpen(screen: AllowedScreenKey) {
        analyticsTracker.trackScreenOpen(screen)
    }

    fun trackExportPdfTriggered() {
        analyticsTracker.trackExportPdfTriggered()
    }

    fun setGuidelineProfile(guidelineProfile: GuidelineProfile) {
        viewModelScope.launch {
            val profile = _uiState.value.profile
            withContext(Dispatchers.IO) {
                preferencesRepository.setGuidelineProfile(guidelineProfile.name)
                if (profile != null) {
                    patientRepository.saveProfile(profile.copy(guidelineProfile = guidelineProfile))
                }
            }
            if (profile != null) {
                recalculateClinicalSnapshot(profile.id)
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setBiometricEnabled(enabled)
            sessionLockManager.updateBiometricEnabled(enabled)
        }
    }

    fun setLockTimeoutSeconds(seconds: Int) {
        if (seconds !in ALLOWED_LOCK_TIMEOUT_SECONDS) return
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setLockTimeoutSeconds(seconds)
            sessionLockManager.updateLockTimeoutSeconds(seconds)
        }
    }

    fun savePersonalAttentionIndicator(
        enabled: Boolean,
        rawThreshold: String,
        locale: Locale,
    ): PersonalThresholdValidationError? {
        if (!enabled) {
            val trimmed = rawThreshold.trim()
            if (trimmed.isEmpty()) {
                disablePersonalAttentionIndicator()
                return null
            }
            return when (val validation = PersonalAttentionEvaluator.validateThresholdInput(trimmed, locale)) {
                is PersonalThresholdValidationResult.Invalid -> validation.error
                is PersonalThresholdValidationResult.Valid -> {
                    viewModelScope.launch(Dispatchers.IO) {
                        preferencesRepository.setPersonalIndicator(
                            enabled = false,
                            thresholdNgMl = validation.thresholdNgMl.toPlainString(),
                        )
                    }
                    null
                }
            }
        }

        return when (val validation = PersonalAttentionEvaluator.validateThresholdInput(rawThreshold.trim(), locale)) {
            is PersonalThresholdValidationResult.Invalid -> validation.error
            is PersonalThresholdValidationResult.Valid -> {
                viewModelScope.launch(Dispatchers.IO) {
                    preferencesRepository.setPersonalIndicator(
                        enabled = true,
                        thresholdNgMl = validation.thresholdNgMl.toPlainString(),
                    )
                }
                null
            }
        }
    }

    fun disablePersonalAttentionIndicator() {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setPersonalIndicator(enabled = false, thresholdNgMl = null)
        }
    }

    fun lockNow() {
        sessionLockManager.lockNow()
    }

    // =========================================================================
    // Agenda e Notificações (Bloco B.2)
    // =========================================================================

    fun requestOpenAgendaFromNotification() {
        _uiState.update { it.copy(pendingOpenAgendaFromNotification = true) }
    }

    fun consumeOpenAgendaFromNotification() {
        _uiState.update { it.copy(pendingOpenAgendaFromNotification = false) }
    }

    fun loadAuditForEvent(eventId: String) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                agendaRepository.getAudit(eventId)
            }
            _uiState.update { current ->
                current.copy(
                    agendaAuditByEventId = current.agendaAuditByEventId + (eventId to entries),
                )
            }
        }
    }

    fun createManualReminder(
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String? = null,
        notificationEnabled: Boolean = true,
        onCreated: (AgendaEvent) -> Unit = {},
    ) {
        viewModelScope.launch {
            val profile = _uiState.value.profile ?: return@launch
            val created = withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext null }
                agendaRepository.createManualReminder(
                    patientId = profile.id,
                    category = category,
                    scheduledDate = scheduledDate,
                    title = title,
                    notes = notes,
                    notificationEnabled = notificationEnabled,
                    deviceId = deviceId,
                ).also {
                    agendaNotificationScheduler.reconcileAllFromDatabase()
                }
            } ?: return@launch
            onCreated(created)
        }
    }

    fun createPhysicianDefinedDate(
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String? = null,
        notificationEnabled: Boolean = true,
        onCreated: (AgendaEvent) -> Unit = {},
    ) {
        viewModelScope.launch {
            val profile = _uiState.value.profile ?: return@launch
            val created = withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext null }
                agendaRepository.createPhysicianDefinedDate(
                    patientId = profile.id,
                    category = category,
                    scheduledDate = scheduledDate,
                    title = title,
                    notes = notes,
                    notificationEnabled = notificationEnabled,
                    deviceId = deviceId,
                ).also {
                    agendaNotificationScheduler.reconcileAllFromDatabase()
                }
            } ?: return@launch
            onCreated(created)
        }
    }

    fun acceptClinicalSuggestion(
        eventId: String,
        chosenDate: LocalDate,
        notificationEnabled: Boolean = true,
        notes: String? = null,
        onAccepted: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val accepted = withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext false }
                agendaRepository.acceptSuggestion(
                    eventId = eventId,
                    scheduledDate = chosenDate,
                    notes = notes,
                    notificationEnabled = notificationEnabled,
                    deviceId = deviceId,
                )
                agendaNotificationScheduler.reconcileAllFromDatabase()
                true
            }
            if (accepted) onAccepted()
        }
    }

    fun declineClinicalSuggestion(
        eventId: String,
        onDeclined: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val declined = withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext false }
                agendaRepository.declineSuggestion(
                    eventId = eventId,
                    deviceId = deviceId,
                )
                agendaNotificationScheduler.reconcileAllFromDatabase()
                true
            }
            if (declined) onDeclined()
        }
    }

    fun snoozeAgendaEvent(
        eventId: String,
        snoozedUntilEpochMs: Long,
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                agendaRepository.snoozeEvent(
                    eventId = eventId,
                    snoozedUntilEpochMs = snoozedUntilEpochMs,
                    deviceId = deviceId,
                )
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
        }
    }

    fun rescheduleAgendaEvent(
        eventId: String,
        newDate: LocalDate,
        notes: String? = null,
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                agendaRepository.rescheduleEvent(
                    eventId = eventId,
                    newScheduledDate = newDate,
                    notes = notes,
                    deviceId = deviceId,
                )
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
        }
    }

    fun completeAgendaEventManually(
        eventId: String,
        outcome: AgendaCompletionOutcome,
        linkedExamId: String? = null,
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                if (outcome == AgendaCompletionOutcome.COMPLETED_EXAM_LINKED && !linkedExamId.isNullOrBlank()) {
                    val exam = examRepository.getPsaExamById(linkedExamId)
                    if (exam != null) {
                        runCatching {
                            agendaRepository.confirmExamLinkAndComplete(
                                eventId = eventId,
                                exam = exam,
                                deviceId = deviceId,
                            )
                        }.onFailure {
                            _uiState.update { state ->
                                state.copy(
                                    statusMessage = appContext.getString(R.string.agenda_link_exam_invalid_error),
                                )
                            }
                        }
                    } else {
                        agendaRepository.completeManual(
                            eventId = eventId,
                            outcome = AgendaCompletionOutcome.COMPLETED_MANUAL,
                            deviceId = deviceId,
                        )
                    }
                } else {
                    val safeOutcome = if (outcome == AgendaCompletionOutcome.COMPLETED_EXAM_LINKED) {
                        AgendaCompletionOutcome.COMPLETED_MANUAL
                    } else {
                        outcome
                    }
                    agendaRepository.completeManual(
                        eventId = eventId,
                        outcome = safeOutcome,
                        deviceId = deviceId,
                    )
                }
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
        }
    }

    fun confirmExamLinkToAgendaEvent(eventId: String, examId: String) {
        viewModelScope.launch {
            val pendingExam = _uiState.value.pendingExamLinkConfirmation?.exam
                ?.takeIf { it.id == examId }
            withContext(Dispatchers.IO) {
                val exam = pendingExam ?: examRepository.getPsaExamById(examId) ?: return@withContext
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                runCatching {
                    agendaRepository.confirmExamLinkAndComplete(
                        eventId = eventId,
                        exam = exam,
                        deviceId = deviceId,
                    )
                }
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
            _uiState.update { it.copy(pendingExamLinkConfirmation = null) }
        }
    }

    fun dismissExamLinkConfirmation() {
        _uiState.update { it.copy(pendingExamLinkConfirmation = null) }
    }

    fun cancelAgendaEvent(eventId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                agendaRepository.cancelEvent(
                    eventId = eventId,
                    deviceId = deviceId,
                )
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
        }
    }

    fun acknowledgeGuidelineReview(eventId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                agendaRepository.acknowledgeGuidelineReview(
                    eventId = eventId,
                    deviceId = deviceId,
                )
            }
        }
    }

    fun updateAgendaClinicalSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                preferencesRepository.setAgendaClinicalSuggestionsEnabled(enabled)
                val profile = _uiState.value.profile
                val snapshot = _uiState.value.latestSnapshot
                if (enabled && profile != null && snapshot != null && _uiState.value.clinicalEvaluationError == null) {
                    clinicalSuggestionReconciler.reconcileFromLatestEvaluation(
                        patientId = profile.id,
                        snapshot = snapshot,
                    )
                }
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
        }
    }

    fun updateAgendaNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAgendaNotificationsEnabled(enabled)
            agendaNotificationScheduler.reconcileAllFromDatabase()
        }
    }

    fun updateAgendaLeadDays(leadDays: Int) {
        if (leadDays !in ALLOWED_AGENDA_LEAD_DAYS) return
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAgendaLeadDays(leadDays)
            agendaNotificationScheduler.reconcileAllFromDatabase()
        }
    }

    fun updateAgendaNotificationTime(hour: Int, minute: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAgendaNotificationTime(
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
            )
            agendaNotificationScheduler.reconcileAllFromDatabase()
        }
    }

    fun updateAgendaStrictLockscreenPrivacy(strict: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setAgendaStrictLockscreenPrivacy(strict)
            agendaNotificationScheduler.reconcileAllFromDatabase()
        }
    }

    fun resolveSyncConflict(conflictId: String, keepLocal: Boolean) {
        viewModelScope.launch {
            val conflict = _uiState.value.pendingAgendaConflicts.firstOrNull { it.id == conflictId }
                ?: return@launch
            withContext(Dispatchers.IO) {
                val localDeviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                    .getOrElse { return@withContext }
                val now = System.currentTimeMillis()
                runCatching {
                    database.withTransaction {
                        if (conflict.entityType == SyncConflictResolver.ENTITY_TYPE_AGENDA_EVENT) {
                            val (resolvedEntity, auditEntry) = syncConflictResolver.resolveAgendaConflictSelection(
                                conflictLog = conflict,
                                keepLocal = keepLocal,
                                resolvedAtEpochMs = now,
                                localDeviceId = localDeviceId,
                            )
                            database.agendaDao().upsertEvent(resolvedEntity)
                            database.agendaDao().appendAudit(auditEntry)
                        }
                        syncDao.upsertConflict(
                            conflict.copy(
                                resolutionStatus = if (keepLocal) "RESOLVED_KEEP_LOCAL" else "RESOLVED_KEEP_REMOTE",
                                resolvedAt = now,
                            ),
                        )
                    }
                }.onFailure {
                    return@withContext
                }
                val remainingConflicts = syncDao.observePendingConflicts().first()
                if (remainingConflicts.isEmpty()) {
                    val metadata = syncDao.getSyncMetadata()
                    if (metadata != null && metadata.syncStatus == SyncStatus.CONFLICT_PENDING.name) {
                        syncDao.upsertSyncMetadata(
                            metadata.copy(
                                syncStatus = SyncStatus.IDLE_SYNCED.name,
                                lastErrorCode = null,
                            ),
                        )
                    }
                    if (_uiState.value.preferences.syncEnabled) {
                        enqueueDriveSyncWorker()
                    }
                }
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
        }
    }

    fun prepareConnectGoogleAccount() {
        pendingSyncAuthAction = PendingSyncAuthAction.CONNECT_AND_SYNC
    }

    fun onGoogleAccountAuthorized(
        accountLabel: String?,
        accessToken: String? = null,
    ) {
        viewModelScope.launch {
            syncAuthContinuationMutex.withLock {
                val actionToResume = pendingSyncAuthAction
                pendingSyncAuthAction = PendingSyncAuthAction.CONNECT_AND_SYNC
                Log.i(
                    TAG_SYNC_AUTH,
                    "step=8_vm_authorized action=$actionToResume hasToken=${!accessToken.isNullOrBlank()} hasLabel=${!accountLabel.isNullOrBlank()}",
                )

                _uiState.update {
                    it.copy(
                        syncState = PtSyncState.Syncing,
                        syncErrorMessage = null,
                        statusMessage = appContext.getString(R.string.sync_work_enqueued),
                    )
                }

                val label = accountLabel?.trim()?.takeIf { it.isNotEmpty() }
                    ?: _uiState.value.preferences.googleAccountEmail?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.sync_account_connected_fallback)

                withContext(Dispatchers.IO) {
                    preferencesRepository.setSyncConfiguration(
                        syncEnabled = true,
                        googleAccountEmail = label,
                        lastSyncEpochMillis = _uiState.value.preferences.lastSyncEpochMillis,
                    )
                }

                if (!accessToken.isNullOrBlank()) {
                    driveAuthorizationProvider.cacheSessionAccessToken(accessToken)
                }
                val resolvedToken = accessToken?.takeIf { it.isNotBlank() } ?: run {
                    when (val authState = withContext(Dispatchers.IO) { driveAuthorizationProvider.getAuthorizationState() }) {
                        is DriveAuthState.Authorized -> authState.accessToken
                        is DriveAuthState.ResolutionRequired -> {
                            handleAuthResolutionRequired(authState.pendingIntent, actionToResume)
                            return@withLock
                        }
                        is DriveAuthState.Unauthorized -> {
                            val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                            _uiState.update { it.copy(syncState = PtSyncState.Error, syncErrorMessage = msg, statusMessage = msg) }
                            return@withLock
                        }
                        is DriveAuthState.NotConfigured -> {
                            val msg = appContext.getString(R.string.sync_oauth_not_configured)
                            _uiState.update { it.copy(syncState = PtSyncState.Offline, syncErrorMessage = null, statusMessage = msg) }
                            return@withLock
                        }
                    }
                }

                when (actionToResume) {
                    PendingSyncAuthAction.RESET_REMOTE_VAULT -> {
                        Log.i(TAG_SYNC_AUTH, "step=9_resume_reset_remote_vault")
                        resetRemoteVaultAndResync()
                        return@withLock
                    }
                    PendingSyncAuthAction.UNLOCK_OR_SETUP_VAULT -> {
                        Log.i(TAG_SYNC_AUTH, "step=9_resume_unlock_or_setup_vault")
                        requestUnlockOrSetupVault()
                        return@withLock
                    }
                    PendingSyncAuthAction.CONNECT_AND_SYNC,
                    PendingSyncAuthAction.MANUAL_SYNC,
                    PendingSyncAuthAction.ENABLE_SYNC,
                    -> {
                        Log.i(TAG_SYNC_AUTH, "step=9_inspect_and_prepare_vault action=$actionToResume")
                        if (!inspectAndPrepareVaultForSync(resolvedToken)) {
                            Log.i(TAG_SYNC_AUTH, "step=9_vault_prompt_or_error_displayed")
                            return@withLock
                        }
                        if (!enqueueDriveSyncWorker()) return@withLock
                        _uiState.update {
                            it.copy(
                                syncState = PtSyncState.Syncing,
                                syncErrorMessage = null,
                                statusMessage = appContext.getString(R.string.sync_work_enqueued),
                            )
                        }
                    }
                }
            }
        }
    }

    fun onGoogleAuthorizationFailed(errorDetail: String) {
        pendingSyncAuthAction = PendingSyncAuthAction.CONNECT_AND_SYNC
        Log.w(TAG_SYNC_AUTH, "step=8_vm_auth_failed")
        _uiState.update {
            it.copy(
                syncState = PtSyncState.Error,
                syncErrorMessage = errorDetail,
                statusMessage = errorDetail,
            )
        }
    }

    fun onGoogleAuthorizationCancelled() {
        pendingSyncAuthAction = PendingSyncAuthAction.CONNECT_AND_SYNC
        Log.i(TAG_SYNC_AUTH, "step=8_vm_auth_cancelled")
        val prefs = _uiState.value.preferences
        val fallbackState = if (prefs.syncEnabled && prefs.lastSyncEpochMillis != null) {
            PtSyncState.Synced(formatSyncTime(prefs.lastSyncEpochMillis!!))
        } else {
            PtSyncState.Offline
        }
        _uiState.update {
            it.copy(
                syncState = fallbackState,
                syncErrorMessage = null,
                statusMessage = appContext.getString(R.string.sync_auth_cancelled),
            )
        }
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val wm = WorkManager.getInstance(appContext)
                    wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_MANUAL)
                    wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_REACTIVE)
                    wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_PERIODIC)
                }
                inMemorySyncKeySession.clear()
                driveAuthorizationProvider.clearSessionAccessToken()
                syncDao.getSyncMetadata()?.let { existing ->
                    syncDao.upsertSyncMetadata(
                        existing.copy(
                            syncStatus = SyncStatus.DISABLED.name,
                            lastErrorCode = null,
                        ),
                    )
                }
                securePreferencesStore.update { current ->
                    current.copy(
                        syncEnabled = false,
                        googleAccountEmail = null,
                        lastSyncEpochMillis = null,
                    )
                }
            }
            _uiState.update {
                it.copy(
                    syncState = PtSyncState.Offline,
                    syncErrorMessage = null,
                    statusMessage = null,
                    vaultPassphrasePrompt = null,
                )
            }
        }
    }

    fun setSyncEnabled(enabled: Boolean, accountEmail: String? = null) {
        viewModelScope.launch {
            if (!enabled) {
                val existingAccount = _uiState.value.preferences.googleAccountEmail
                withContext(Dispatchers.IO) {
                    runCatching {
                        val wm = WorkManager.getInstance(appContext)
                        wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_MANUAL)
                        wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_REACTIVE)
                        wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_PERIODIC)
                    }
                    syncDao.getSyncMetadata()?.let { existing ->
                        syncDao.upsertSyncMetadata(
                            existing.copy(
                                syncStatus = SyncStatus.DISABLED.name,
                                lastErrorCode = null,
                            ),
                        )
                    }
                    preferencesRepository.setSyncConfiguration(
                        syncEnabled = false,
                        googleAccountEmail = existingAccount,
                        lastSyncEpochMillis = _uiState.value.preferences.lastSyncEpochMillis,
                    )
                }
                _uiState.update {
                    it.copy(
                        syncState = PtSyncState.Offline,
                        syncErrorMessage = null,
                        statusMessage = null,
                    )
                }
                return@launch
            }

            // A2-03: Verifica autorização OAuth real via DriveAuthorizationProvider sem inventar e-mail falso
            val authState = withContext(Dispatchers.IO) {
                driveAuthorizationProvider.getAuthorizationState()
            }
            val verifiedEmail = accountEmail?.takeIf { it.isNotBlank() }
                ?: _uiState.value.preferences.googleAccountEmail?.takeIf { it.isNotBlank() }

            withContext(Dispatchers.IO) {
                preferencesRepository.setSyncConfiguration(
                    syncEnabled = true,
                    googleAccountEmail = verifiedEmail,
                    lastSyncEpochMillis = _uiState.value.preferences.lastSyncEpochMillis,
                )
            }

            when (authState) {
                is DriveAuthState.Authorized -> {
                    _uiState.update { it.copy(syncState = PtSyncState.Syncing, syncErrorMessage = null) }
                    if (!inspectAndPrepareVaultForSync(authState.accessToken)) return@launch
                    if (!enqueueDriveSyncWorker()) return@launch
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Syncing,
                            syncErrorMessage = null,
                            statusMessage = appContext.getString(R.string.sync_work_enqueued),
                        )
                    }
                }
                is DriveAuthState.ResolutionRequired -> {
                    handleAuthResolutionRequired(authState.pendingIntent, PendingSyncAuthAction.ENABLE_SYNC)
                }
                is DriveAuthState.Unauthorized -> {
                    val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Error,
                            syncErrorMessage = msg,
                            statusMessage = msg,
                        )
                    }
                }
                is DriveAuthState.NotConfigured -> {
                    val msg = appContext.getString(R.string.sync_oauth_not_configured)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Offline,
                            syncErrorMessage = null,
                            statusMessage = msg,
                        )
                    }
                }
            }
        }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            if (!_uiState.value.preferences.syncEnabled && _uiState.value.preferences.googleAccountEmail.isNullOrBlank()) {
                val msg = appContext.getString(R.string.sync_oauth_not_configured)
                _uiState.update {
                    it.copy(
                        syncState = PtSyncState.Offline,
                        syncErrorMessage = null,
                        statusMessage = msg,
                    )
                }
                return@launch
            }

            val authState = withContext(Dispatchers.IO) {
                driveAuthorizationProvider.getAuthorizationState()
            }
            when (authState) {
                is DriveAuthState.Authorized -> {
                    _uiState.update { it.copy(syncState = PtSyncState.Syncing, syncErrorMessage = null) }
                    if (!inspectAndPrepareVaultForSync(authState.accessToken)) return@launch
                    if (!enqueueDriveSyncWorker()) return@launch
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Syncing,
                            syncErrorMessage = null,
                            statusMessage = appContext.getString(R.string.sync_work_enqueued),
                        )
                    }
                }
                is DriveAuthState.ResolutionRequired -> {
                    handleAuthResolutionRequired(authState.pendingIntent, PendingSyncAuthAction.MANUAL_SYNC)
                }
                is DriveAuthState.Unauthorized -> {
                    val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Error,
                            syncErrorMessage = msg,
                            statusMessage = msg,
                        )
                    }
                }
                is DriveAuthState.NotConfigured -> {
                    // Preserva 100% do modo offline e informa honestamente a ausência de OAuth configurado
                    val msg = appContext.getString(R.string.sync_oauth_not_configured)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Offline,
                            syncErrorMessage = null,
                            statusMessage = msg,
                        )
                    }
                }
            }
        }
    }

    private suspend fun hasValidLocalSyncDek(): Boolean = withContext(Dispatchers.IO) {
        val activeDek = inMemorySyncKeySession.getActiveSyncDek()
        if (activeDek != null) {
            KeystoreManager.wipe(activeDek)
            return@withContext true
        }
        val wrappedCompact = securePreferencesStore.currentPreferences().syncDekWrappedBase64
        if (wrappedCompact.isNullOrBlank()) return@withContext false
        val unwrapped = runCatching {
            keystoreManager.unwrapDek(WrappedKeyMaterial.fromCompactString(wrappedCompact))
        }.getOrNull() ?: return@withContext false
        KeystoreManager.wipe(unwrapped)
        true
    }

    private suspend fun inspectAndPrepareVaultForSync(accessToken: String): Boolean {
        val hasLocalDek = hasValidLocalSyncDek()
        val inspection = withContext(Dispatchers.IO) {
            driveSyncOrchestrator.inspectRemoteVault(accessToken)
        }
        return when (inspection) {
            is RemoteVaultInspection.HasDualWrapHeader -> {
                if (hasLocalDek) {
                    ensureSyncKeyAndMetadataReady()
                } else {
                    _uiState.update {
                        it.copy(
                            vaultPassphrasePrompt = VaultPassphrasePromptState.UnlockExistingVault(
                                header = inspection.header,
                            ),
                            syncState = PtSyncState.Offline,
                            syncErrorMessage = null,
                        )
                    }
                    false
                }
            }
            is RemoteVaultInspection.Empty -> {
                _uiState.update {
                    it.copy(
                        vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                            isReplacingLegacy = false,
                        ),
                        syncState = PtSyncState.Offline,
                        syncErrorMessage = null,
                    )
                }
                false
            }
            is RemoteVaultInspection.LegacyWithoutHeader -> {
                if (hasLocalDek) {
                    ensureSyncKeyAndMetadataReady()
                } else {
                    _uiState.update {
                        it.copy(
                            vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                                isReplacingLegacy = true,
                            ),
                            syncState = PtSyncState.Offline,
                            syncErrorMessage = null,
                        )
                    }
                    false
                }
            }
            is RemoteVaultInspection.AuthRequired -> {
                val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                _uiState.update {
                    it.copy(
                        syncState = PtSyncState.Error,
                        syncErrorMessage = msg,
                        statusMessage = msg,
                    )
                }
                false
            }
            is RemoteVaultInspection.TransientError -> {
                _uiState.update {
                    it.copy(
                        syncState = PtSyncState.Error,
                        syncErrorMessage = inspection.message,
                        statusMessage = inspection.message,
                    )
                }
                false
            }
            is RemoteVaultInspection.PermanentError -> {
                _uiState.update {
                    it.copy(
                        syncState = PtSyncState.Error,
                        syncErrorMessage = "${inspection.code}: ${inspection.message}",
                        statusMessage = inspection.message,
                    )
                }
                false
            }
        }
    }

    /**
     * Aciona explicitamente a inspeção do cofre remoto descartando a chave local antiga/incompatível,
     * permitindo desbloquear um cofre existente (`vault_header.json`) com a senha/chave de recuperação
     * ou criar um novo cofre protegido sem perda de dados locais.
     */
    fun requestUnlockOrSetupVault() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                inMemorySyncKeySession.clear()
                securePreferencesStore.saveWrappedSyncDek(null)
            }
            val authState = withContext(Dispatchers.IO) {
                driveAuthorizationProvider.getAuthorizationState()
            }
            when (authState) {
                is DriveAuthState.Authorized -> {
                    if (inspectAndPrepareVaultForSync(authState.accessToken)) {
                        if (!enqueueDriveSyncWorker()) return@launch
                        _uiState.update {
                            it.copy(
                                syncState = PtSyncState.Syncing,
                                syncErrorMessage = null,
                                statusMessage = appContext.getString(R.string.sync_work_enqueued),
                            )
                        }
                    }
                }
                is DriveAuthState.ResolutionRequired -> {
                    handleAuthResolutionRequired(authState.pendingIntent, PendingSyncAuthAction.UNLOCK_OR_SETUP_VAULT)
                }
                is DriveAuthState.Unauthorized -> {
                    val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Error,
                            syncErrorMessage = msg,
                            statusMessage = msg,
                        )
                    }
                }
                is DriveAuthState.NotConfigured -> {
                    val msg = appContext.getString(R.string.sync_oauth_not_configured)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Offline,
                            syncErrorMessage = null,
                            statusMessage = msg,
                        )
                    }
                }
            }
        }
    }

    fun createPassphraseProtectedVault(
        passphrase: String,
        confirmPassphrase: String,
        isReplacingLegacy: Boolean,
    ) {
        if (passphrase.length < MIN_VAULT_PASSPHRASE_LENGTH) {
            _uiState.update {
                it.copy(
                    vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                        isReplacingLegacy = isReplacingLegacy,
                        isBusy = false,
                        errorMessage = appContext.getString(R.string.vault_create_error_too_short),
                    ),
                )
            }
            return
        }
        if (passphrase != confirmPassphrase) {
            _uiState.update {
                it.copy(
                    vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                        isReplacingLegacy = isReplacingLegacy,
                        isBusy = false,
                        errorMessage = appContext.getString(R.string.vault_create_error_mismatch),
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                        isReplacingLegacy = isReplacingLegacy,
                        isBusy = true,
                        errorMessage = null,
                    ),
                )
            }

            val authState = withContext(Dispatchers.IO) {
                driveAuthorizationProvider.getAuthorizationState()
            }
            val accessToken = when (authState) {
                is DriveAuthState.Authorized -> authState.accessToken
                else -> {
                    val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                    _uiState.update {
                        it.copy(
                            vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                                isReplacingLegacy = isReplacingLegacy,
                                isBusy = false,
                                errorMessage = msg,
                            ),
                        )
                    }
                    return@launch
                }
            }

            val (syncDek, header, recoveryKeyDisplay) = withContext(Dispatchers.Default) {
                val passChars = passphrase.toCharArray()
                val generatedDek = vaultCryptoEngine.generateSyncDek()
                val recoveryKeyChars = vaultCryptoEngine.generateRecoveryKey()
                val recoveryDisplay = String(recoveryKeyChars)
                val dualWrapHeader = try {
                    vaultCryptoEngine.createDualWrapHeader(
                        syncDek = generatedDek,
                        passphrase = passChars,
                        recoveryKey = recoveryKeyChars,
                    )
                } finally {
                    passChars.fill('\u0000')
                    recoveryKeyChars.fill('\u0000')
                }
                Triple(generatedDek, dualWrapHeader, recoveryDisplay)
            }

            var pushedDirectly = false
            val uploadOutcome: SyncResult = try {
                withContext(Dispatchers.IO) {
                    val wrapped = keystoreManager.wrapDek(syncDek).toCompactString()
                    securePreferencesStore.saveWrappedSyncDek(wrapped)
                    inMemorySyncKeySession.setSyncDek(syncDek)

                    if (isReplacingLegacy) {
                        val localProfile = database.patientProfileDao().getPrimaryProfile()
                        if (localProfile != null) {
                            val localExams = database.psaExamDao().getChronologicalByPatient(localProfile.id)
                            val localLabs = database.laboratoryDao().getAll()
                            val localMeds = database.medicationRecordDao().getByPatient(localProfile.id)
                            val localConditions = database.clinicalConditionDao().getByPatient(localProfile.id)
                            val localInterferences =
                                database.preAnalyticalInterferenceDao().getByPatient(localProfile.id)
                            val localComplementary =
                                database.complementaryExamDao().getByPatient(localProfile.id)
                            val localAgendaEvents =
                                database.agendaDao().getAllIncludingDeletedByPatientForSync(localProfile.id)
                            val localAgendaAudits = database.agendaDao().getAllAuditForSync()
                            val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                                .getOrElse {
                                    return@withContext SyncResult.PermanentFailure(
                                        code = "IDENTITY_CORRUPTED",
                                        message = "Local installation identity is corrupted",
                                    )
                                }
                            val nowMs = System.currentTimeMillis()
                            val bundle = VaultBackupBundle(
                                schemaVersion = DriveSyncOrchestrator.SCHEMA_VERSION,
                                profileUuid = localProfile.id,
                                exportedAt = nowMs,
                                deviceId = deviceId,
                                profile = localProfile.toSyncRecord(),
                                psaExams = localExams.map { it.toSyncRecord() },
                                laboratories = localLabs.map { it.toSyncRecord() },
                                medications = localMeds.map { it.toSyncRecord() },
                                conditions = localConditions.map { it.toSyncRecord() },
                                interferences = localInterferences.map { it.toSyncRecord() },
                                complementaryExams = localComplementary.map { it.toSyncRecord() },
                                agendaEvents = localAgendaEvents.map { it.toSyncRecord() },
                                agendaAuditEntries = localAgendaAudits.map { it.toSyncRecord() },
                            )
                            val resetResult = driveSyncOrchestrator.resetRemoteVaultAndPush(
                                accessToken = accessToken,
                                syncDek = syncDek,
                                bundle = bundle,
                                header = header,
                            )
                            if (resetResult is SyncResult.Success) {
                                pushedDirectly = true
                                val syncedAt = System.currentTimeMillis()
                                val existingMeta = syncDao.getSyncMetadata()
                                syncDao.upsertSyncMetadata(
                                    (existingMeta ?: SyncMetadataEntity(deviceId = deviceId)).copy(
                                        deviceId = deviceId,
                                        lastSyncAt = syncedAt,
                                        lastErrorCode = null,
                                        syncStatus = SyncStatus.IDLE_SYNCED.name,
                                    ),
                                )
                                val currentPrefs = preferencesRepository.currentPreferences()
                                preferencesRepository.setSyncConfiguration(
                                    syncEnabled = true,
                                    googleAccountEmail = currentPrefs.googleAccountEmail,
                                    lastSyncEpochMillis = syncedAt,
                                )
                                agendaNotificationScheduler.reconcileAllFromDatabase()
                            }
                            resetResult
                        } else {
                            driveSyncOrchestrator.resetRemoteVaultWithHeaderOnly(
                                accessToken = accessToken,
                                header = header,
                            )
                        }
                    } else {
                        driveSyncOrchestrator.uploadVaultHeader(
                            accessToken = accessToken,
                            header = header,
                        )
                    }
                }
            } finally {
                KeystoreManager.wipe(syncDek)
            }

            if (uploadOutcome !is SyncResult.Success) {
                val errorText = when (uploadOutcome) {
                    is SyncResult.AuthRequired -> appContext.getString(R.string.sync_oauth_unauthorized)
                    is SyncResult.TransientFailure -> uploadOutcome.message
                    is SyncResult.PermanentFailure -> "${uploadOutcome.code}: ${uploadOutcome.message}"
                    is SyncResult.OfflineSkipped -> uploadOutcome.reason
                    is SyncResult.Success -> ""
                }
                _uiState.update {
                    it.copy(
                        vaultPassphrasePrompt = VaultPassphrasePromptState.CreateNewVault(
                            isReplacingLegacy = isReplacingLegacy,
                            isBusy = false,
                            errorMessage = errorText,
                        ),
                    )
                }
                return@launch
            }

            if (!pushedDirectly) {
                if (!ensureSyncKeyAndMetadataReady()) {
                    _uiState.update {
                        it.copy(
                            vaultPassphrasePrompt = VaultPassphrasePromptState.ShowRecoveryKeyOnce(
                                recoveryKey = recoveryKeyDisplay,
                            ),
                        )
                    }
                    return@launch
                }
                enqueueDriveSyncWorker()
                _uiState.update {
                    it.copy(
                        vaultPassphrasePrompt = VaultPassphrasePromptState.ShowRecoveryKeyOnce(
                            recoveryKey = recoveryKeyDisplay,
                        ),
                        syncState = PtSyncState.Syncing,
                        syncErrorMessage = null,
                        statusMessage = appContext.getString(R.string.sync_work_enqueued),
                    )
                }
            } else {
                val syncedAt = withContext(Dispatchers.IO) {
                    syncDao.getSyncMetadata()?.lastSyncAt ?: System.currentTimeMillis()
                }
                _uiState.update {
                    it.copy(
                        vaultPassphrasePrompt = VaultPassphrasePromptState.ShowRecoveryKeyOnce(
                            recoveryKey = recoveryKeyDisplay,
                        ),
                        syncState = PtSyncState.Synced(formatSyncTime(syncedAt)),
                        syncErrorMessage = null,
                        statusMessage = appContext.getString(R.string.sync_reset_remote_success),
                    )
                }
            }
        }
    }

    fun unlockExistingVault(
        secret: String,
        useRecoveryKey: Boolean,
    ) {
        val currentPrompt = _uiState.value.vaultPassphrasePrompt as? VaultPassphrasePromptState.UnlockExistingVault
            ?: return
        if (secret.isBlank()) {
            _uiState.update {
                it.copy(
                    vaultPassphrasePrompt = currentPrompt.copy(
                        isBusy = false,
                        errorMessage = appContext.getString(R.string.vault_unlock_error_empty),
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    vaultPassphrasePrompt = currentPrompt.copy(
                        isBusy = true,
                        errorMessage = null,
                    ),
                )
            }

            val recoveredDek: ByteArray? = withContext(Dispatchers.Default) {
                val secretChars = secret.toCharArray()
                try {
                    if (useRecoveryKey) {
                        vaultCryptoEngine.unwrapWithRecoveryKey(currentPrompt.header, secretChars)
                    } else {
                        vaultCryptoEngine.unwrapWithPassphrase(currentPrompt.header, secretChars)
                    }
                } catch (_: AEADBadTagException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                } finally {
                    secretChars.fill('\u0000')
                }
            }

            if (recoveredDek == null) {
                _uiState.update {
                    it.copy(
                        vaultPassphrasePrompt = currentPrompt.copy(
                            isBusy = false,
                            errorMessage = appContext.getString(R.string.vault_unlock_error_wrong_secret),
                        ),
                    )
                }
                return@launch
            }

            try {
                withContext(Dispatchers.IO) {
                    val wrapped = keystoreManager.wrapDek(recoveredDek).toCompactString()
                    securePreferencesStore.saveWrappedSyncDek(wrapped)
                    inMemorySyncKeySession.setSyncDek(recoveredDek)
                }
            } finally {
                KeystoreManager.wipe(recoveredDek)
            }

            if (!ensureSyncKeyAndMetadataReady()) {
                _uiState.update { it.copy(vaultPassphrasePrompt = null) }
                return@launch
            }
            enqueueDriveSyncWorker()
            _uiState.update {
                it.copy(
                    vaultPassphrasePrompt = null,
                    syncState = PtSyncState.Syncing,
                    syncErrorMessage = null,
                    statusMessage = appContext.getString(R.string.sync_work_enqueued),
                )
            }
        }
    }

    fun dismissVaultPassphrasePrompt() {
        _uiState.update { it.copy(vaultPassphrasePrompt = null) }
    }

    private suspend fun ensureSyncKeyAndMetadataReady(): Boolean =
        withContext(Dispatchers.IO) {
            val activeDek = inMemorySyncKeySession.getActiveSyncDek()
            if (activeDek != null) {
                KeystoreManager.wipe(activeDek)
            } else {
                val prefs = securePreferencesStore.currentPreferences()
                val wrappedCompact = prefs.syncDekWrappedBase64
                val dek = if (!wrappedCompact.isNullOrBlank()) {
                    runCatching {
                        keystoreManager.unwrapDek(WrappedKeyMaterial.fromCompactString(wrappedCompact))
                    }.getOrNull()
                } else {
                    null
                } ?: vaultCryptoEngine.generateSyncDek().also { freshDek ->
                    val wrapped = keystoreManager.wrapDek(freshDek).toCompactString()
                    securePreferencesStore.saveWrappedSyncDek(wrapped)
                }
                try {
                    inMemorySyncKeySession.setSyncDek(dek)
                } finally {
                    KeystoreManager.wipe(dek)
                }
            }

            val localDeviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                .onFailure {
                    _uiState.update { state ->
                        state.copy(
                            syncState = PtSyncState.Error,
                            syncErrorMessage = "IDENTITY_CORRUPTED",
                            statusMessage = "IDENTITY_CORRUPTED",
                        )
                    }
                }
                .getOrNull() ?: return@withContext false
            val existingMeta = syncDao.getSyncMetadata()
            if (existingMeta == null) {
                syncDao.upsertSyncMetadata(
                    SyncMetadataEntity(
                        deviceId = localDeviceId,
                        syncStatus = SyncStatus.SYNCING.name,
                    ),
                )
            } else {
                syncDao.upsertSyncMetadata(
                    existingMeta.copy(
                        deviceId = localDeviceId,
                        syncStatus = SyncStatus.SYNCING.name,
                        lastErrorCode = null,
                    ),
                )
            }
            true
        }

    private fun enqueueDriveSyncWorker(): Boolean {
        val outcome = runCatching {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                DriveSyncWorker.UNIQUE_WORK_MANUAL,
                ExistingWorkPolicy.REPLACE,
                DriveSyncWorker.buildManualWorkRequest(),
            )
        }
        if (outcome.isFailure) {
            val err = outcome.exceptionOrNull()
            val detail = err?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: err?.javaClass?.simpleName
                ?: "WORKMANAGER_ENQUEUE_ERROR"
            Log.w(TAG_SYNC_AUTH, "step=10_worker_enqueue_failed type=${err?.javaClass?.simpleName}")
            _uiState.update {
                it.copy(
                    syncState = PtSyncState.Error,
                    syncErrorMessage = detail,
                    statusMessage = detail,
                )
            }
            return false
        }
        Log.i(TAG_SYNC_AUTH, "step=10_worker_enqueued_ok")
        return true
    }

    fun clearSyncError() {
        val prefs = _uiState.value.preferences
        val fallback = if (prefs.syncEnabled && prefs.lastSyncEpochMillis != null) {
            PtSyncState.Synced(formatSyncTime(prefs.lastSyncEpochMillis!!))
        } else {
            PtSyncState.Offline
        }
        _uiState.update { it.copy(syncState = fallback, syncErrorMessage = null) }
    }

    fun consumePendingGoogleAuthResolution() {
        _uiState.update { it.copy(pendingGoogleAuthResolution = null) }
    }

    private fun handleAuthResolutionRequired(
        pendingIntent: PendingIntent?,
        originAction: PendingSyncAuthAction = PendingSyncAuthAction.MANUAL_SYNC,
    ) {
        if (pendingIntent != null) {
            pendingSyncAuthAction = originAction
            Log.i(TAG_SYNC_AUTH, "step=3_emit_resolution_required action=$originAction")
            _uiState.update {
                it.copy(
                    pendingGoogleAuthResolution = pendingIntent,
                    syncErrorMessage = null,
                    statusMessage = null,
                )
            }
        } else {
            val msg = appContext.getString(R.string.sync_oauth_resolution_required)
            Log.w(TAG_SYNC_AUTH, "step=3_resolution_missing_pending_intent action=$originAction")
            _uiState.update {
                it.copy(
                    syncState = PtSyncState.Error,
                    syncErrorMessage = msg,
                    statusMessage = msg,
                )
            }
        }
    }

    /**
     * Recuperação consciente de `AEAD_BAD_TAG`: remove os arquivos remotos cifrados com outra chave
     * na pasta oculta `appDataFolder` do Google Drive e reenvia o snapshot local atual.
     * Nunca altera nem apaga os dados locais do paciente.
     */
    fun resetRemoteVaultAndResync() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    syncState = PtSyncState.Syncing,
                    syncErrorMessage = null,
                    statusMessage = null,
                )
            }

            val authState = withContext(Dispatchers.IO) {
                driveAuthorizationProvider.getAuthorizationState()
            }
            when (authState) {
                is DriveAuthState.Authorized -> {
                    if (!ensureSyncKeyAndMetadataReady()) return@launch
                    val result = withContext(Dispatchers.IO) {
                        val syncDek = inMemorySyncKeySession.getActiveSyncDek()
                            ?: return@withContext SyncResult.PermanentFailure(
                                code = "SYNC_KEY_LOCKED",
                                message = "Sync encryption key unavailable",
                            )
                        try {
                            val localProfile = database.patientProfileDao().getPrimaryProfile()
                                ?: return@withContext SyncResult.OfflineSkipped(
                                    "No patient profile available to synchronize",
                                )
                            val localExams = database.psaExamDao().getChronologicalByPatient(localProfile.id)
                            val localLabs = database.laboratoryDao().getAll()
                            val localMeds = database.medicationRecordDao().getByPatient(localProfile.id)
                            val localConditions = database.clinicalConditionDao().getByPatient(localProfile.id)
                            val localInterferences =
                                database.preAnalyticalInterferenceDao().getByPatient(localProfile.id)
                            val localComplementary =
                                database.complementaryExamDao().getByPatient(localProfile.id)
                            val localAgendaEvents =
                                database.agendaDao().getAllIncludingDeletedByPatientForSync(localProfile.id)
                            val localAgendaAudits = database.agendaDao().getAllAuditForSync()

                            val meta = syncDao.getSyncMetadata()
                            val deviceId = runCatching { preferencesRepository.requireValidLocalDeviceId() }
                                .getOrElse {
                                    return@withContext SyncResult.PermanentFailure(
                                        code = "IDENTITY_CORRUPTED",
                                        message = "Local installation identity is corrupted",
                                    )
                                }
                            val nowMs = System.currentTimeMillis()
                            val bundle = VaultBackupBundle(
                                schemaVersion = DriveSyncOrchestrator.SCHEMA_VERSION,
                                profileUuid = localProfile.id,
                                exportedAt = nowMs,
                                deviceId = deviceId,
                                profile = localProfile.toSyncRecord(),
                                psaExams = localExams.map { it.toSyncRecord() },
                                laboratories = localLabs.map { it.toSyncRecord() },
                                medications = localMeds.map { it.toSyncRecord() },
                                conditions = localConditions.map { it.toSyncRecord() },
                                interferences = localInterferences.map { it.toSyncRecord() },
                                complementaryExams = localComplementary.map { it.toSyncRecord() },
                                agendaEvents = localAgendaEvents.map { it.toSyncRecord() },
                                agendaAuditEntries = localAgendaAudits.map { it.toSyncRecord() },
                            )

                            val resetOutcome = driveSyncOrchestrator.resetRemoteVaultAndPush(
                                accessToken = authState.accessToken,
                                syncDek = syncDek,
                                bundle = bundle,
                            )

                            if (resetOutcome is SyncResult.Success) {
                                val syncedAt = System.currentTimeMillis()
                                val updatedMeta = (meta ?: SyncMetadataEntity(deviceId = deviceId)).copy(
                                    deviceId = deviceId,
                                    lastSyncAt = syncedAt,
                                    lastErrorCode = null,
                                    syncStatus = SyncStatus.IDLE_SYNCED.name,
                                )
                                syncDao.upsertSyncMetadata(updatedMeta)
                                val currentPrefs = preferencesRepository.currentPreferences()
                                preferencesRepository.setSyncConfiguration(
                                    syncEnabled = true,
                                    googleAccountEmail = currentPrefs.googleAccountEmail,
                                    lastSyncEpochMillis = syncedAt,
                                )
                                agendaNotificationScheduler.reconcileAllFromDatabase()
                            } else {
                                val errorCode = when (resetOutcome) {
                                    is SyncResult.AuthRequired -> "HTTP_${resetOutcome.httpCode ?: 401}"
                                    is SyncResult.TransientFailure -> "TRANSIENT_ERROR"
                                    is SyncResult.PermanentFailure -> resetOutcome.code
                                    else -> null
                                }
                                val status = when (resetOutcome) {
                                    is SyncResult.AuthRequired -> SyncStatus.ERROR_AUTH_REQUIRED
                                    is SyncResult.TransientFailure -> SyncStatus.ERROR_TRANSIENT
                                    is SyncResult.PermanentFailure -> SyncStatus.ERROR_PERMANENT
                                    else -> SyncStatus.IDLE_SYNCED
                                }
                                meta?.let {
                                    syncDao.upsertSyncMetadata(
                                        it.copy(
                                            syncStatus = status.name,
                                            lastErrorCode = errorCode,
                                        ),
                                    )
                                }
                            }
                            resetOutcome
                        } finally {
                            KeystoreManager.wipe(syncDek)
                        }
                    }

                    when (result) {
                        is SyncResult.Success -> {
                            val syncedAt = withContext(Dispatchers.IO) {
                                syncDao.getSyncMetadata()?.lastSyncAt ?: System.currentTimeMillis()
                            }
                            _uiState.update {
                                it.copy(
                                    syncState = PtSyncState.Synced(formatSyncTime(syncedAt)),
                                    syncErrorMessage = null,
                                    statusMessage = appContext.getString(R.string.sync_reset_remote_success),
                                )
                            }
                        }
                        is SyncResult.OfflineSkipped -> {
                            _uiState.update {
                                it.copy(
                                    syncState = PtSyncState.Offline,
                                    syncErrorMessage = null,
                                    statusMessage = result.reason,
                                )
                            }
                        }
                        is SyncResult.AuthRequired -> {
                            val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                            _uiState.update {
                                it.copy(
                                    syncState = PtSyncState.Error,
                                    syncErrorMessage = msg,
                                    statusMessage = msg,
                                )
                            }
                        }
                        is SyncResult.TransientFailure -> {
                            _uiState.update {
                                it.copy(
                                    syncState = PtSyncState.Error,
                                    syncErrorMessage = result.message,
                                    statusMessage = result.message,
                                )
                            }
                        }
                        is SyncResult.PermanentFailure -> {
                            _uiState.update {
                                it.copy(
                                    syncState = PtSyncState.Error,
                                    syncErrorMessage = "${result.code}: ${result.message}",
                                    statusMessage = result.message,
                                )
                            }
                        }
                    }
                }
                is DriveAuthState.ResolutionRequired -> {
                    handleAuthResolutionRequired(authState.pendingIntent, PendingSyncAuthAction.RESET_REMOTE_VAULT)
                }
                is DriveAuthState.Unauthorized -> {
                    val msg = appContext.getString(R.string.sync_oauth_unauthorized)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Error,
                            syncErrorMessage = msg,
                            statusMessage = msg,
                        )
                    }
                }
                is DriveAuthState.NotConfigured -> {
                    val msg = appContext.getString(R.string.sync_oauth_not_configured)
                    _uiState.update {
                        it.copy(
                            syncState = PtSyncState.Offline,
                            syncErrorMessage = null,
                            statusMessage = msg,
                        )
                    }
                }
            }
        }
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val wm = WorkManager.getInstance(appContext)
                    wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_MANUAL)
                    wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_REACTIVE)
                    wm.cancelUniqueWork(DriveSyncWorker.UNIQUE_WORK_PERIODIC)
                }
                // B2-INFO-02: cancela 100% dos jobs de notificação da Agenda e limpa tabelas/preferências
                agendaNotificationScheduler.cancelAllAgendaNotifications()
                inMemorySyncKeySession.clear()
                driveAuthorizationProvider.clearSessionAccessToken()
                agendaRepository.deleteAllAgendaData()
                database.clearAllTables()
                preferencesRepository.setBiometricEnabled(false)
                preferencesRepository.resetAgendaPreferences()
                securePreferencesStore.update { current ->
                    current.copy(
                        syncEnabled = false,
                        googleAccountEmail = null,
                        lastSyncEpochMillis = null,
                        syncDekWrappedBase64 = null,
                        personalIndicatorEnabled = false,
                        personalIndicatorThresholdNgMl = null,
                        // G1 (MÉDIO-01): invalida identidade causal anterior para permitir nova inicialização segura
                        localInstallationDeviceId = null,
                        localInstallationIdentityInitialized = false,
                    )
                }
            }
            sessionLockManager.updateBiometricEnabled(false)
            _uiState.update {
                it.copy(
                    profile = null,
                    exams = emptyList(),
                    medications = emptyList(),
                    complementaryExams = emptyList(),
                    laboratories = emptyList(),
                    latestSnapshot = null,
                    agendaEvents = emptyList(),
                    agendaAuditByEventId = emptyMap(),
                    pendingExamLinkConfirmation = null,
                    pendingAgendaConflicts = emptyList(),
                    pendingOpenAgendaFromNotification = false,
                    personalAttentionEvaluation = PersonalAttentionEvaluation(
                        isActive = false,
                        configuredThresholdNgMl = null,
                    ),
                    oncologyGateAcknowledged = false,
                    syncState = PtSyncState.Offline,
                    syncErrorMessage = null,
                    statusMessage = null,
                    clinicalEvaluationError = null,
                    isEvaluatingClinical = false,
                    vaultPassphrasePrompt = null,
                )
            }
        }
    }

    private fun evaluatePersonalAttention(
        prefs: AppPreferences,
        exams: List<PsaExam>,
    ): PersonalAttentionEvaluation {
        val threshold = prefs.personalIndicatorThresholdNgMl
            ?.let { runCatching { BigDecimal(it) }.getOrNull() }
        val config = PersonalAttentionConfig(
            enabled = prefs.personalIndicatorEnabled,
            absoluteDeltaThresholdNgMl = threshold,
        )
        return PersonalAttentionEvaluator.evaluate(config, exams)
    }

    private fun formatSyncTime(epochMillis: Long): String {
        val formatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
        return formatter.format(Instant.ofEpochMilli(epochMillis))
    }

    private data class ClinicalBundle(
        val profile: PatientProfile? = null,
        val exams: List<PsaExam> = emptyList(),
        val medications: List<MedicationRecord> = emptyList(),
        val complementaryExams: List<ComplementaryExam> = emptyList(),
        val laboratories: List<LaboratoryEntity> = emptyList(),
    )

    companion object {
        private const val TAG_SYNC_AUTH = "PtSyncAuth"
        private const val MIN_VAULT_PASSPHRASE_LENGTH = 8
        private val ALLOWED_LANGUAGE_TAGS = setOf("", "pt-BR", "en")
        private val ALLOWED_LOCK_TIMEOUT_SECONDS = setOf(0, 30, 60, 300)
        private val ALLOWED_AGENDA_LEAD_DAYS = setOf(0, 1, 3, 7, 14)
    }
}
