package com.prostatetracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.prostatetracker.core.database.entity.ClinicalConditionEntity
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.database.entity.ComplementaryExamEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.MedicationRecordEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PreAnalyticalInterferenceEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.database.entity.RuleCatalogSnapshotEntity
import com.prostatetracker.core.database.entity.SyncConflictLogEntity
import com.prostatetracker.core.database.entity.SyncMetadataEntity
import com.prostatetracker.core.database.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PatientProfileDao {

    @Query("SELECT * FROM patient_profile WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")
    fun observePrimaryProfile(): Flow<PatientProfileEntity?>

    @Query("SELECT * FROM patient_profile WHERE deleted_at IS NULL ORDER BY created_at ASC LIMIT 1")
    suspend fun getPrimaryProfile(): PatientProfileEntity?

    @Query("SELECT * FROM patient_profile WHERE id = :id AND deleted_at IS NULL LIMIT 1")
    suspend fun getById(id: String): PatientProfileEntity?

    @Upsert
    suspend fun upsert(entity: PatientProfileEntity)

    @Query(
        "UPDATE patient_profile SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun softDelete(id: String, deletedAt: Long)
}

@Dao
interface LaboratoryDao {

    @Query("SELECT * FROM laboratory WHERE deleted_at IS NULL ORDER BY name ASC")
    fun observeAll(): Flow<List<LaboratoryEntity>>

    @Query("SELECT * FROM laboratory WHERE deleted_at IS NULL ORDER BY name ASC")
    suspend fun getAll(): List<LaboratoryEntity>

    @Query("SELECT * FROM laboratory WHERE id = :id AND deleted_at IS NULL LIMIT 1")
    suspend fun getById(id: String): LaboratoryEntity?

    @Query("SELECT * FROM laboratory WHERE normalized_name = :normalizedName AND deleted_at IS NULL LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): LaboratoryEntity?

    @Upsert
    suspend fun upsert(entity: LaboratoryEntity)

    @Query(
        "UPDATE laboratory SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun softDelete(id: String, deletedAt: Long)
}

@Dao
interface PsaExamDao {

    @Query(
        "SELECT * FROM psa_exam WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY collection_date DESC, created_at DESC",
    )
    fun observeByPatient(patientId: String): Flow<List<PsaExamEntity>>

    @Query(
        "SELECT * FROM psa_exam WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY collection_date ASC, created_at ASC",
    )
    suspend fun getChronologicalByPatient(patientId: String): List<PsaExamEntity>

    @Query("SELECT * FROM psa_exam WHERE id = :examId AND deleted_at IS NULL LIMIT 1")
    suspend fun getById(examId: String): PsaExamEntity?

    @Query("SELECT * FROM psa_exam WHERE id = :examId AND deleted_at IS NULL LIMIT 1")
    fun observeById(examId: String): Flow<PsaExamEntity?>

    @Upsert
    suspend fun upsert(entity: PsaExamEntity)

    @Query(
        "UPDATE psa_exam SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE id = :examId AND deleted_at IS NULL",
    )
    suspend fun softDelete(examId: String, deletedAt: Long)
}

@Dao
interface MedicationRecordDao {

    @Query(
        "SELECT * FROM medication_record WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY start_date DESC",
    )
    fun observeByPatient(patientId: String): Flow<List<MedicationRecordEntity>>

    @Query(
        "SELECT * FROM medication_record WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY start_date ASC",
    )
    suspend fun getByPatient(patientId: String): List<MedicationRecordEntity>

    @Upsert
    suspend fun upsert(entity: MedicationRecordEntity)

    @Query(
        "UPDATE medication_record SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun softDelete(id: String, deletedAt: Long)
}

@Dao
interface ClinicalConditionDao {

    @Query(
        "SELECT * FROM clinical_condition WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY onset_date DESC",
    )
    fun observeByPatient(patientId: String): Flow<List<ClinicalConditionEntity>>

    @Query(
        "SELECT * FROM clinical_condition WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY onset_date ASC",
    )
    suspend fun getByPatient(patientId: String): List<ClinicalConditionEntity>

    @Upsert
    suspend fun upsert(entity: ClinicalConditionEntity)

    @Query(
        "UPDATE clinical_condition SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun softDelete(id: String, deletedAt: Long)
}

@Dao
interface PreAnalyticalInterferenceDao {

    @Query("SELECT * FROM pre_analytical_interference_event WHERE exam_id = :examId AND deleted_at IS NULL")
    suspend fun getByExam(examId: String): List<PreAnalyticalInterferenceEntity>

    @Query(
        "SELECT e.* FROM pre_analytical_interference_event e " +
            "INNER JOIN psa_exam p ON e.exam_id = p.id " +
            "WHERE p.patient_id = :patientId AND e.deleted_at IS NULL AND p.deleted_at IS NULL",
    )
    suspend fun getByPatient(patientId: String): List<PreAnalyticalInterferenceEntity>

    @Query("SELECT * FROM pre_analytical_interference_event WHERE exam_id = :examId AND deleted_at IS NULL")
    fun observeByExam(examId: String): Flow<List<PreAnalyticalInterferenceEntity>>

    @Upsert
    suspend fun upsertAll(entities: List<PreAnalyticalInterferenceEntity>)

    @Query(
        "UPDATE pre_analytical_interference_event SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE exam_id = :examId AND deleted_at IS NULL",
    )
    suspend fun softDeleteByExam(examId: String, deletedAt: Long)
}

@Dao
interface ComplementaryExamDao {

    @Query(
        "SELECT * FROM complementary_exam WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY exam_date DESC",
    )
    fun observeByPatient(patientId: String): Flow<List<ComplementaryExamEntity>>

    @Query(
        "SELECT * FROM complementary_exam WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY exam_date ASC",
    )
    suspend fun getByPatient(patientId: String): List<ComplementaryExamEntity>

    @Upsert
    suspend fun upsert(entity: ComplementaryExamEntity)

    @Query(
        "UPDATE complementary_exam SET deleted_at = :deletedAt, updated_at = :deletedAt, " +
            "revision = revision + 1 WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun softDelete(id: String, deletedAt: Long)
}

/**
 * DAO estritamente APPEND-ONLY para `rule_catalog_snapshot` (`modelo-dados.md` §1 #5).
 * Proibido UPDATE ou DELETE.
 */
@Dao
interface RuleCatalogSnapshotDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: RuleCatalogSnapshotEntity): Long

    @Query("SELECT * FROM rule_catalog_snapshot WHERE catalog_version_id = :catalogVersionId LIMIT 1")
    suspend fun getByVersion(catalogVersionId: String): RuleCatalogSnapshotEntity?

    @Query("SELECT * FROM rule_catalog_snapshot ORDER BY created_at DESC")
    suspend fun getAll(): List<RuleCatalogSnapshotEntity>
}

/**
 * DAO estritamente APPEND-ONLY para `clinical_interpretation_snapshot` (`modelo-dados.md` §3.9).
 * Nunca altera colunas clínicas de snapshots existentes; apenas insere novas linhas imutáveis.
 */
@Dao
interface ClinicalInterpretationSnapshotDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ClinicalInterpretationSnapshotEntity)

    @Query(
        "UPDATE clinical_interpretation_snapshot SET is_latest_for_trigger = 0 " +
            "WHERE patient_id = :patientId AND is_latest_for_trigger = 1",
    )
    suspend fun clearLatestFlagForPatient(patientId: String)

    @Query(
        "SELECT * FROM clinical_interpretation_snapshot " +
            "WHERE patient_id = :patientId AND is_latest_for_trigger = 1 " +
            "ORDER BY evaluated_at DESC LIMIT 1",
    )
    fun observeLatestForPatient(patientId: String): Flow<ClinicalInterpretationSnapshotEntity?>

    @Query(
        "SELECT * FROM clinical_interpretation_snapshot " +
            "WHERE patient_id = :patientId AND is_latest_for_trigger = 1 " +
            "ORDER BY evaluated_at DESC LIMIT 1",
    )
    suspend fun getLatestForPatient(patientId: String): ClinicalInterpretationSnapshotEntity?

    @Query(
        "SELECT * FROM clinical_interpretation_snapshot " +
            "WHERE patient_id = :patientId ORDER BY evaluated_at DESC",
    )
    fun observeHistoryForPatient(patientId: String): Flow<List<ClinicalInterpretationSnapshotEntity>>

    @Query(
        "SELECT * FROM clinical_interpretation_snapshot " +
            "WHERE patient_id = :patientId AND input_digest_sha256 = :inputDigestSha256 " +
            "ORDER BY evaluated_at DESC LIMIT 1",
    )
    suspend fun findByInputDigest(
        patientId: String,
        inputDigestSha256: String,
    ): ClinicalInterpretationSnapshotEntity?
}

@Dao
interface SyncDao {

    @Query("SELECT * FROM sync_metadata WHERE key = 'primary' LIMIT 1")
    fun observeSyncMetadata(): Flow<SyncMetadataEntity?>

    @Query("SELECT * FROM sync_metadata WHERE key = 'primary' LIMIT 1")
    suspend fun getSyncMetadata(): SyncMetadataEntity?

    @Upsert
    suspend fun upsertSyncMetadata(entity: SyncMetadataEntity)

    @Query("SELECT * FROM sync_outbox ORDER BY created_at ASC")
    suspend fun getPendingOutbox(): List<SyncOutboxEntity>

    @Upsert
    suspend fun enqueueOutbox(entity: SyncOutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE id IN (:ids)")
    suspend fun clearOutbox(ids: List<String>)

    @Query("SELECT * FROM sync_conflict_log WHERE resolution_status = 'PENDING_USER_REVIEW' ORDER BY detected_at DESC")
    fun observePendingConflicts(): Flow<List<SyncConflictLogEntity>>

    @Upsert
    suspend fun upsertConflict(entity: SyncConflictLogEntity)
}
