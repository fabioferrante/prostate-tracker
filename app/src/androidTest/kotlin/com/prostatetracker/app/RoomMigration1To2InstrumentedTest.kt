package com.prostatetracker.app

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prostatetracker.core.database.ProstateTrackerDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Teste instrumentado oficial com `MigrationTestHelper` (`room-testing`) da migração Room v1 -> v2:
 * - Cria o banco completo (12 tabelas) a partir do schema exportado `1.json`.
 * - Insere registros legados representativos respeitando FKs (`patient_profile`, `psa_exam`,
 *   `pre_analytical_interference_event` sem `event_date`/`resolved_date`).
 * - Executa `runMigrationsAndValidate(..., 2, true, MIGRATION_1_2)` validando estruturalmente
 *   colunas, tipos, nulabilidade, chaves, índices e FKs contra `2.json` gerado pelo KSP.
 * - Comprova preservação dos dados legados (`event_date IS NULL`, `resolved_date IS NULL`)
 *   e compatibilidade de leitura/escrita com novos registros contendo `event_date` e `resolved_date`.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigration1To2InstrumentedTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ProstateTrackerDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migration1To2ValidatesFullSchemaAndPreservesLegacyData() {
        val dbName = "migration_1_2_helper_test.db"

        // 1. Cria banco completo na versão 1 a partir de 1.json e insere dados legados
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO `patient_profile` (
                    `id`, `display_name`, `birth_date`, `guideline_profile`,
                    `family_history_first_degree`, `family_history_min_age_at_dx`,
                    `hereditary_mutations_json`, `high_polygenic_risk_score`,
                    `ancestry_risk_factor`, `has_luts`, `has_visible_hematuria`, `has_suspicious_dre`,
                    `has_prior_negative_biopsy`, `uses_5_ari_status`,
                    `has_prior_prostate_cancer_diagnosis`, `on_active_surveillance`,
                    `has_prior_radical_prostatectomy`, `has_prior_prostate_radiotherapy`,
                    `on_androgen_deprivation_therapy`, `prior_cancer_diagnosis_date`,
                    `lgpd_consent_version`, `lgpd_consent_accepted_at`,
                    `created_at`, `updated_at`, `deleted_at`, `revision`, `hlc_timestamp`, `origin_device_id`
                ) VALUES (
                    'patient-legacy', 'Synthetic User', '1966-05-01', 'BR_CONJUNTAS_2026',
                    'NONE', NULL, '[]', NULL, 'NOT_DECLARED', 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, NULL,
                    '1.0.0', 1000, 1000, 1000, NULL, 1, '', 'dev-test'
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO `psa_exam` (
                    `id`, `patient_id`, `laboratory_id`, `collection_date`, `original_unit`,
                    `is_undetectable`, `detection_limit_ng_ml`, `psa_total_original`, `psa_total_ng_ml`,
                    `psa_free_original`, `psa_free_ng_ml`, `psa_free_unit`,
                    `assay_method_snapshot`, `calibration_standard`,
                    `lab_ref_range_min_ng_ml`, `lab_ref_range_max_ng_ml`, `lab_protocol_code`,
                    `clinical_event_tag`, `notes`, `attachment_ref_id`, `attachment_sha256`,
                    `created_at`, `updated_at`, `deleted_at`, `revision`, `hlc_timestamp`, `origin_device_id`
                ) VALUES (
                    'exam-legacy', 'patient-legacy', NULL, '2026-11-15', 'NG_ML',
                    0, NULL, '3.60', '3.60', NULL, NULL, NULL,
                    'UNKNOWN', 'UNKNOWN', NULL, NULL, NULL, NULL, NULL, NULL, NULL,
                    1000, 1000, NULL, 1, '', 'dev-test'
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO `pre_analytical_interference_event` (
                    `id`, `exam_id`, `interference_type`, `hours_before_collection`, `notes`,
                    `created_at`, `updated_at`, `deleted_at`, `revision`, `hlc_timestamp`, `origin_device_id`
                ) VALUES (
                    'legacy-int-1', 'exam-legacy', 'UTI_ACTIVE_OR_LT_6W', NULL, 'legacy row',
                    1000, 1000, NULL, 1, '', 'dev-test'
                )
                """.trimIndent(),
            )
            close()
        }

        // 2. Executa migração v1 -> v2 e valida integralmente contra 2.json (Room TableInfo completo)
        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            ProstateTrackerDatabase.MIGRATION_1_2,
        )

        // 3. Confirma preservação de todos os registros legados e NULL nos novos campos
        migratedDb.query("SELECT id, birth_date FROM patient_profile WHERE id = 'patient-legacy'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("1966-05-01", c.getString(1))
        }
        migratedDb.query("SELECT id, psa_total_ng_ml FROM psa_exam WHERE id = 'exam-legacy'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("3.60", c.getString(1))
        }
        migratedDb.query(
            "SELECT id, interference_type, event_date, resolved_date FROM pre_analytical_interference_event WHERE id = 'legacy-int-1'",
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("legacy-int-1", c.getString(0))
            assertEquals("UTI_ACTIVE_OR_LT_6W", c.getString(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }

        // 4. Confirma compatibilidade de escrita e leitura com event_date e resolved_date
        migratedDb.execSQL(
            """
            INSERT INTO `pre_analytical_interference_event` (
                `id`, `exam_id`, `interference_type`, `event_date`, `resolved_date`,
                `hours_before_collection`, `notes`,
                `created_at`, `updated_at`, `deleted_at`, `revision`, `hlc_timestamp`, `origin_device_id`
            ) VALUES (
                'new-int-2', 'exam-legacy', 'ACUTE_OR_RECENT_PROSTATITIS_LT_6W', '2026-11-01', '2026-11-18',
                NULL, 'resolved event', 2000, 2000, NULL, 1, '', 'dev-test'
            )
            """.trimIndent(),
        )
        migratedDb.query(
            "SELECT event_date, resolved_date FROM pre_analytical_interference_event WHERE id = 'new-int-2'",
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("2026-11-01", c.getString(0))
            assertEquals("2026-11-18", c.getString(1))
        }

        migratedDb.close()
    }
}
