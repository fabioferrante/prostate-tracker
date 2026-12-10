package com.prostatetracker.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.database.dao.ClinicalConditionDao
import com.prostatetracker.core.database.dao.ClinicalInterpretationSnapshotDao
import com.prostatetracker.core.database.dao.ComplementaryExamDao
import com.prostatetracker.core.database.dao.LaboratoryDao
import com.prostatetracker.core.database.dao.MedicationRecordDao
import com.prostatetracker.core.database.dao.PatientProfileDao
import com.prostatetracker.core.database.dao.PreAnalyticalInterferenceDao
import com.prostatetracker.core.database.dao.PsaExamDao
import com.prostatetracker.core.database.dao.RuleCatalogSnapshotDao
import com.prostatetracker.core.database.dao.SyncDao
import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.AgendaLocalDispatchEntity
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

/**
 * Banco relacional criptografado (Room + SQLCipher 4) do Prostate Tracker.
 * - `exportSchema = true` (versionado em `core/database/schemas/`).
 * - Proibição absoluta de `fallbackToDestructiveMigration()` (`modelo-dados.md` §4).
 */
@Database(
    entities = [
        PatientProfileEntity::class,
        LaboratoryEntity::class,
        PsaExamEntity::class,
        MedicationRecordEntity::class,
        ClinicalConditionEntity::class,
        PreAnalyticalInterferenceEntity::class,
        ComplementaryExamEntity::class,
        RuleCatalogSnapshotEntity::class,
        ClinicalInterpretationSnapshotEntity::class,
        SyncMetadataEntity::class,
        SyncOutboxEntity::class,
        SyncConflictLogEntity::class,
        AgendaEventEntity::class,
        AgendaEventAuditEntity::class,
        AgendaLocalDispatchEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(ProstateTrackerTypeConverters::class)
abstract class ProstateTrackerDatabase : RoomDatabase() {

    abstract fun patientProfileDao(): PatientProfileDao
    abstract fun laboratoryDao(): LaboratoryDao
    abstract fun psaExamDao(): PsaExamDao
    abstract fun medicationRecordDao(): MedicationRecordDao
    abstract fun clinicalConditionDao(): ClinicalConditionDao
    abstract fun preAnalyticalInterferenceDao(): PreAnalyticalInterferenceDao
    abstract fun complementaryExamDao(): ComplementaryExamDao
    abstract fun ruleCatalogSnapshotDao(): RuleCatalogSnapshotDao
    abstract fun clinicalInterpretationSnapshotDao(): ClinicalInterpretationSnapshotDao
    abstract fun syncDao(): SyncDao
    abstract fun agendaDao(): AgendaDao

    companion object {
        const val DATABASE_NAME = "prostate_tracker_vault.db"

        /**
         * Migração v1 -> v2 (Bloco A.2 / D7):
         * Adiciona suporte opcional a `event_date` e `resolved_date` (ISO-8601 TEXT) em
         * `pre_analytical_interference_event`, preservando integralmente registros antigos com NULL.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `pre_analytical_interference_event` ADD COLUMN `event_date` TEXT DEFAULT NULL",
                )
                db.execSQL(
                    "ALTER TABLE `pre_analytical_interference_event` ADD COLUMN `resolved_date` TEXT DEFAULT NULL",
                )
            }
        }

        /**
         * Migração v2 -> v3 (Bloco B.2 — Agenda e Notificações):
         * 100% não destrutiva (exclusivamente CREATE TABLE IF NOT EXISTS e CREATE INDEX IF NOT EXISTS),
         * preservando integralmente todas as 12 tabelas existentes.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agenda_event` (
                        `id` TEXT NOT NULL,
                        `patient_id` TEXT NOT NULL,
                        `origin` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `clinical_priority` TEXT,
                        `clinical_window_min_date` TEXT,
                        `clinical_window_max_date` TEXT,
                        `clinical_window_min_amount` INTEGER,
                        `clinical_window_max_amount` INTEGER,
                        `clinical_window_unit` TEXT,
                        `clinical_anchor_type` TEXT,
                        `clinical_anchor_date` TEXT,
                        `scheduled_date` TEXT,
                        `snoozed_until_ms` INTEGER,
                        `completed_at_ms` INTEGER,
                        `completion_outcome` TEXT,
                        `source_rule_id` TEXT,
                        `guideline_profile` TEXT,
                        `guideline_version` TEXT,
                        `rule_catalog_version` TEXT,
                        `evaluation_snapshot_id` TEXT,
                        `evaluation_date` TEXT,
                        `justification_key` TEXT,
                        `conditions_summary_json` TEXT NOT NULL,
                        `reference_ids_json` TEXT NOT NULL,
                        `suggestion_fingerprint_sha256` TEXT,
                        `guideline_review_acknowledged_at_epoch_ms` INTEGER,
                        `title` TEXT,
                        `notes` TEXT,
                        `linked_exam_id` TEXT,
                        `superseded_by_snapshot_id` TEXT,
                        `superseded_by_event_id` TEXT,
                        `status_change_reason` TEXT,
                        `notification_enabled` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `deleted_at` INTEGER,
                        `revision` INTEGER NOT NULL,
                        `hlc_timestamp` TEXT NOT NULL,
                        `origin_device_id` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`patient_id`) REFERENCES `patient_profile`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_agenda_event_patient_status_date` " +
                        "ON `agenda_event` (`patient_id`, `status`, `scheduled_date`, `deleted_at`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_agenda_event_patient_fingerprint` " +
                        "ON `agenda_event` (`patient_id`, `suggestion_fingerprint_sha256`)",
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agenda_event_audit` (
                        `id` TEXT NOT NULL,
                        `event_id` TEXT NOT NULL,
                        `from_status` TEXT,
                        `to_status` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `actor` TEXT NOT NULL,
                        `related_snapshot_id` TEXT,
                        `related_exam_id` TEXT,
                        `previous_scheduled_date` TEXT,
                        `new_scheduled_date` TEXT,
                        `occurred_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`event_id`) REFERENCES `agenda_event`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_agenda_event_audit_event_time` " +
                        "ON `agenda_event_audit` (`event_id`, `occurred_at_ms`)",
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agenda_local_dispatch` (
                        `event_id` TEXT NOT NULL,
                        `last_notified_trigger_key` TEXT,
                        `last_notified_at_ms` INTEGER,
                        PRIMARY KEY(`event_id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * Migração v3 -> v4 (Bloco B.3.2 — Garantia G4 / Version Vector causal na Agenda):
         * Adiciona exclusivamente a coluna `version_vector_json` em `agenda_event` com default `'{}'`.
         * Nunca inventa vetores sintéticos para registros legados e não altera `psa_exam` nem `agenda_event_audit`.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `agenda_event` ADD COLUMN `version_vector_json` TEXT NOT NULL DEFAULT '{}'",
                )
            }
        }
    }
}
