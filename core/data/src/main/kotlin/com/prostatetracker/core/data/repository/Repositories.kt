package com.prostatetracker.core.data.repository

import com.prostatetracker.core.data.mapper.toDomain
import com.prostatetracker.core.data.mapper.toEntity
import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.database.dao.ClinicalConditionDao
import com.prostatetracker.core.database.dao.ClinicalInterpretationSnapshotDao
import com.prostatetracker.core.database.dao.ComplementaryExamDao
import com.prostatetracker.core.database.dao.LaboratoryDao
import com.prostatetracker.core.database.dao.MedicationRecordDao
import com.prostatetracker.core.database.dao.PatientProfileDao
import com.prostatetracker.core.database.dao.PreAnalyticalInterferenceDao
import com.prostatetracker.core.database.dao.PsaExamDao
import com.prostatetracker.core.database.dao.RuleCatalogSnapshotDao
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.RuleCatalogSnapshotEntity
import com.prostatetracker.core.model.ClinicalCondition
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PreAnalyticalInterferenceEvent
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.security.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

// ============================================================================
// PatientRepository
// ============================================================================

interface PatientRepository {
    fun observePrimaryProfile(): Flow<PatientProfile?>
    suspend fun getPrimaryProfile(): PatientProfile?
    suspend fun saveProfile(profile: PatientProfile, displayName: String? = null)
    suspend fun softDeleteProfile(patientId: String)
}

@Singleton
class DefaultPatientRepository @Inject constructor(
    private val patientProfileDao: PatientProfileDao,
) : PatientRepository {

    override fun observePrimaryProfile(): Flow<PatientProfile?> =
        patientProfileDao.observePrimaryProfile().map { it?.toDomain() }

    override suspend fun getPrimaryProfile(): PatientProfile? =
        patientProfileDao.getPrimaryProfile()?.toDomain()

    override suspend fun saveProfile(profile: PatientProfile, displayName: String?) {
        val existing = patientProfileDao.getById(profile.id)
        val entity = profile.toEntity(displayName = displayName, existing = existing)
        patientProfileDao.upsert(entity)
    }

    override suspend fun softDeleteProfile(patientId: String) {
        patientProfileDao.softDelete(patientId, System.currentTimeMillis())
    }
}

// ============================================================================
// ExamRepository
// ============================================================================

interface ExamRepository {
    fun observePsaExams(patientId: String): Flow<List<PsaExam>>
    suspend fun getChronologicalPsaExams(patientId: String): List<PsaExam>
    suspend fun getPsaExamById(examId: String): PsaExam?
    suspend fun savePsaExam(
        patientId: String,
        exam: PsaExam,
        notes: String? = null,
        labProtocolCode: String? = null,
    ): String

    suspend fun softDeletePsaExam(examId: String)

    fun observeLaboratories(): Flow<List<LaboratoryEntity>>
    suspend fun saveLaboratory(laboratory: LaboratoryEntity)

    fun observeMedications(patientId: String): Flow<List<MedicationRecord>>
    suspend fun getMedications(patientId: String): List<MedicationRecord>
    suspend fun saveMedication(patientId: String, record: MedicationRecord, medicationName: String = record.type.name)

    fun observeConditions(patientId: String): Flow<List<ClinicalCondition>>
    suspend fun getConditions(patientId: String): List<ClinicalCondition>
    suspend fun saveCondition(patientId: String, condition: ClinicalCondition)

    suspend fun getInterferenceEvents(patientId: String): List<PreAnalyticalInterferenceEvent>

    fun observeComplementaryExams(patientId: String): Flow<List<ComplementaryExam>>
    suspend fun getComplementaryExams(patientId: String): List<ComplementaryExam>
    suspend fun saveComplementaryExam(patientId: String, exam: ComplementaryExam)
}

@Singleton
class DefaultExamRepository @Inject constructor(
    private val psaExamDao: PsaExamDao,
    private val laboratoryDao: LaboratoryDao,
    private val interferenceDao: PreAnalyticalInterferenceDao,
    private val medicationDao: MedicationRecordDao,
    private val conditionDao: ClinicalConditionDao,
    private val complementaryExamDao: ComplementaryExamDao,
) : ExamRepository {

    override fun observePsaExams(patientId: String): Flow<List<PsaExam>> =
        combine(
            psaExamDao.observeByPatient(patientId),
            laboratoryDao.observeAll(),
        ) { exams, labs ->
            val labById = labs.associateBy { it.id }
            exams.map { entity ->
                val interferences = interferenceDao.getByExam(entity.id)
                entity.toDomain(laboratory = entity.laboratoryId?.let(labById::get), interferences = interferences)
            }
        }

    override suspend fun getChronologicalPsaExams(patientId: String): List<PsaExam> {
        val labs = laboratoryDao.getAll().associateBy { it.id }
        val allInterferences = interferenceDao.getByPatient(patientId).groupBy { it.examId }
        return psaExamDao.getChronologicalByPatient(patientId).map { entity ->
            entity.toDomain(
                laboratory = entity.laboratoryId?.let(labs::get),
                interferences = allInterferences[entity.id].orEmpty(),
            )
        }
    }

    override suspend fun getPsaExamById(examId: String): PsaExam? {
        val entity = psaExamDao.getById(examId) ?: return null
        val lab = entity.laboratoryId?.let { laboratoryDao.getById(it) }
        val interferences = interferenceDao.getByExam(entity.id)
        return entity.toDomain(laboratory = lab, interferences = interferences)
    }

    override suspend fun savePsaExam(
        patientId: String,
        exam: PsaExam,
        notes: String?,
        labProtocolCode: String?,
    ): String {
        val now = System.currentTimeMillis()
        val existing = exam.id.takeIf { it.isNotBlank() }?.let { psaExamDao.getById(it) }
        val entity = exam.toEntity(
            patientId = patientId,
            notes = notes,
            labProtocolCode = labProtocolCode,
            nowEpochMs = now,
            existing = existing,
        )
        psaExamDao.upsert(entity)
        interferenceDao.softDeleteByExam(entity.id, now)
        if (exam.interferences.isNotEmpty()) {
            val events = exam.interferences.map { type ->
                PreAnalyticalInterferenceEvent(
                    id = UuidV7Generator.generate(now),
                    examId = entity.id,
                    type = type,
                ).toEntity(examId = entity.id, nowEpochMs = now)
            }
            interferenceDao.upsertAll(events)
        }
        return entity.id
    }

    override suspend fun softDeletePsaExam(examId: String) {
        val now = System.currentTimeMillis()
        interferenceDao.softDeleteByExam(examId, now)
        psaExamDao.softDelete(examId, now)
    }

    override fun observeLaboratories(): Flow<List<LaboratoryEntity>> = laboratoryDao.observeAll()

    override suspend fun saveLaboratory(laboratory: LaboratoryEntity) {
        laboratoryDao.upsert(laboratory)
    }

    override fun observeMedications(patientId: String): Flow<List<MedicationRecord>> =
        medicationDao.observeByPatient(patientId).map { list -> list.map { it.toDomain() } }

    override suspend fun getMedications(patientId: String): List<MedicationRecord> =
        medicationDao.getByPatient(patientId).map { it.toDomain() }

    override suspend fun saveMedication(patientId: String, record: MedicationRecord, medicationName: String) {
        medicationDao.upsert(record.toEntity(patientId = patientId, medicationName = medicationName))
    }

    override fun observeConditions(patientId: String): Flow<List<ClinicalCondition>> =
        conditionDao.observeByPatient(patientId).map { list -> list.map { it.toDomain() } }

    override suspend fun getConditions(patientId: String): List<ClinicalCondition> =
        conditionDao.getByPatient(patientId).map { it.toDomain() }

    override suspend fun saveCondition(patientId: String, condition: ClinicalCondition) {
        conditionDao.upsert(condition.toEntity(patientId = patientId))
    }

    override suspend fun getInterferenceEvents(patientId: String): List<PreAnalyticalInterferenceEvent> =
        interferenceDao.getByPatient(patientId).map { it.toDomain() }

    override fun observeComplementaryExams(patientId: String): Flow<List<ComplementaryExam>> =
        complementaryExamDao.observeByPatient(patientId).map { list -> list.map { it.toDomain() } }

    override suspend fun getComplementaryExams(patientId: String): List<ComplementaryExam> =
        complementaryExamDao.getByPatient(patientId).map { it.toDomain() }

    override suspend fun saveComplementaryExam(patientId: String, exam: ComplementaryExam) {
        complementaryExamDao.upsert(exam.toEntity(patientId = patientId))
    }
}

// ============================================================================
// InterpretationRepository (Append-Only)
// ============================================================================

interface InterpretationRepository {
    suspend fun ensureRuleCatalogSnapshot(entity: RuleCatalogSnapshotEntity)
    suspend fun appendInterpretationSnapshot(entity: ClinicalInterpretationSnapshotEntity)
    fun observeLatestSnapshot(patientId: String): Flow<ClinicalInterpretationSnapshotEntity?>
    suspend fun getLatestSnapshot(patientId: String): ClinicalInterpretationSnapshotEntity?
    fun observeSnapshotHistory(patientId: String): Flow<List<ClinicalInterpretationSnapshotEntity>>
}

@Singleton
class DefaultInterpretationRepository @Inject constructor(
    private val ruleCatalogSnapshotDao: RuleCatalogSnapshotDao,
    private val interpretationSnapshotDao: ClinicalInterpretationSnapshotDao,
) : InterpretationRepository {

    override suspend fun ensureRuleCatalogSnapshot(entity: RuleCatalogSnapshotEntity) {
        ruleCatalogSnapshotDao.insertIfAbsent(entity)
    }

    override suspend fun appendInterpretationSnapshot(entity: ClinicalInterpretationSnapshotEntity) {
        interpretationSnapshotDao.clearLatestFlagForPatient(entity.patientId)
        interpretationSnapshotDao.insert(entity.copy(isLatestForTrigger = true))
    }

    override fun observeLatestSnapshot(patientId: String): Flow<ClinicalInterpretationSnapshotEntity?> =
        interpretationSnapshotDao.observeLatestForPatient(patientId)

    override suspend fun getLatestSnapshot(patientId: String): ClinicalInterpretationSnapshotEntity? =
        interpretationSnapshotDao.getLatestForPatient(patientId)

    override fun observeSnapshotHistory(patientId: String): Flow<List<ClinicalInterpretationSnapshotEntity>> =
        interpretationSnapshotDao.observeHistoryForPatient(patientId)
}

// ============================================================================
// PreferencesRepository
// ============================================================================

interface PreferencesRepository {
    val preferences: Flow<AppPreferences>
    suspend fun currentPreferences(): AppPreferences
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setLanguageTag(languageTag: String)
    suspend fun setGuidelineProfile(guidelineProfile: String)
    suspend fun setBiometricEnabled(enabled: Boolean)
    suspend fun setLockTimeoutSeconds(seconds: Int)
    suspend fun setSyncConfiguration(syncEnabled: Boolean, googleAccountEmail: String? = null, lastSyncEpochMillis: Long? = null)
    suspend fun setPersonalIndicator(enabled: Boolean, thresholdNgMl: String?)
    suspend fun setAgendaClinicalSuggestionsEnabled(enabled: Boolean)
    suspend fun setAgendaNotificationsEnabled(enabled: Boolean)
    suspend fun setAgendaLeadDays(leadDays: Int)
    suspend fun setAgendaNotificationTime(hour: Int, minute: Int)
    suspend fun setAgendaStrictLockscreenPrivacy(strict: Boolean)
    suspend fun resetAgendaPreferences()
    suspend fun getOrCreateLocalDeviceId(): String
    suspend fun requireValidLocalDeviceId(): String
    suspend fun recoverLocalDeviceIdExplicitly(): String
}

@Singleton
class DefaultPreferencesRepository @Inject constructor(
    private val store: SecurePreferencesStore,
) : PreferencesRepository {

    override val preferences: Flow<AppPreferences> = store.preferencesFlow

    override suspend fun currentPreferences(): AppPreferences = store.currentPreferences()

    override suspend fun setThemeMode(themeMode: ThemeMode) = store.setThemeMode(themeMode)

    override suspend fun setLanguageTag(languageTag: String) = store.setLanguageTag(languageTag)

    override suspend fun setGuidelineProfile(guidelineProfile: String) = store.setGuidelineProfile(guidelineProfile)

    override suspend fun setBiometricEnabled(enabled: Boolean) = store.setBiometricEnabled(enabled)

    override suspend fun setLockTimeoutSeconds(seconds: Int) = store.setLockTimeoutSeconds(seconds)

    override suspend fun setSyncConfiguration(
        syncEnabled: Boolean,
        googleAccountEmail: String?,
        lastSyncEpochMillis: Long?,
    ) = store.setSyncConfiguration(syncEnabled, googleAccountEmail, lastSyncEpochMillis)

    override suspend fun setPersonalIndicator(enabled: Boolean, thresholdNgMl: String?) =
        store.savePersonalIndicator(enabled, thresholdNgMl)

    override suspend fun setAgendaClinicalSuggestionsEnabled(enabled: Boolean) =
        store.setAgendaClinicalSuggestionsEnabled(enabled)

    override suspend fun setAgendaNotificationsEnabled(enabled: Boolean) =
        store.setAgendaNotificationsEnabled(enabled)

    override suspend fun setAgendaLeadDays(leadDays: Int) =
        store.setAgendaLeadDays(leadDays)

    override suspend fun setAgendaNotificationTime(hour: Int, minute: Int) =
        store.setAgendaNotificationTime(hour, minute)

    override suspend fun setAgendaStrictLockscreenPrivacy(strict: Boolean) =
        store.setAgendaStrictLockscreenPrivacy(strict)

    override suspend fun resetAgendaPreferences() =
        store.resetAgendaPreferences()

    override suspend fun getOrCreateLocalDeviceId(): String =
        store.getOrCreateLocalDeviceId()

    override suspend fun requireValidLocalDeviceId(): String =
        store.requireValidLocalDeviceId()

    override suspend fun recoverLocalDeviceIdExplicitly(): String =
        store.recoverLocalDeviceIdExplicitly()
}
