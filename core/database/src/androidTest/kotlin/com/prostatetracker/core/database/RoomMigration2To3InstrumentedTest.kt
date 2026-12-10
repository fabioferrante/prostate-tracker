package com.prostatetracker.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TB-030: Validação estrutural real da migração Room v2 -> v3 (`2.json -> 3.json`)
 * preservando integralmente as 12 tabelas anteriores e permitindo leitura/gravação nas 3 novas tabelas.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigration2To3InstrumentedTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ProstateTrackerDatabase::class.java,
    )

    @Test
    fun migrate2To3PreservesExistingTablesAndCreatesAgendaTables() {
        val dbName = "migration_2_3_test.db"

        // 1. Cria banco na versão 2 e insere um paciente de referência
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                """
                INSERT INTO patient_profile (
                    id, display_name, birth_date, guideline_profile,
                    family_history_first_degree, hereditary_mutations_json,
                    ancestry_risk_factor, has_prior_negative_biopsy,
                    has_prior_prostate_cancer_diagnosis, on_active_surveillance,
                    has_prior_radical_prostatectomy, has_prior_prostate_radiotherapy,
                    on_androgen_deprivation_therapy, lgpd_consent_version,
                    lgpd_consent_accepted_at, created_at, updated_at,
                    revision, hlc_timestamp, origin_device_id
                ) VALUES (
                    'patient-mig-1', 'Paciente Teste', '1970-01-01', 'BR_CONJUNTAS_2026',
                    'NONE', '[]', 'NOT_DECLARED', 0, 0, 0, 0, 0, 0,
                    '1.0.0', 1000, 1000, 1000, 1, '', 'dev-1'
                )
                """.trimIndent(),
            )
            close()
        }

        // 2. Aplica MIGRATION_2_3 e valida schema 3.json automaticamente
        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            ProstateTrackerDatabase.MIGRATION_2_3,
        )

        // 3. Confirma preservação do paciente anterior
        migratedDb.query("SELECT id FROM patient_profile WHERE id = 'patient-mig-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("patient-mig-1", cursor.getString(0))
        }

        // 4. Valida gravação nas 3 novas tabelas
        migratedDb.execSQL(
            """
            INSERT INTO agenda_event (
                id, patient_id, origin, category, status,
                conditions_summary_json, reference_ids_json,
                notification_enabled, created_at, updated_at,
                revision, hlc_timestamp, origin_device_id
            ) VALUES (
                'ev-1', 'patient-mig-1', 'MANUAL_REMINDER', 'OTHER_PERSONAL', 'SCHEDULED',
                '[]', '[]', 1, 2000, 2000, 1, '', 'dev-1'
            )
            """.trimIndent(),
        )
        migratedDb.execSQL(
            """
            INSERT INTO agenda_event_audit (
                id, event_id, from_status, to_status, reason, actor, occurred_at_ms
            ) VALUES (
                'aud-1', 'ev-1', NULL, 'SCHEDULED', 'CREATED_BY_USER', 'USER', 2000
            )
            """.trimIndent(),
        )
        migratedDb.execSQL(
            """
            INSERT INTO agenda_local_dispatch (
                event_id, last_notified_trigger_key, last_notified_at_ms
            ) VALUES (
                'ev-1', 'ev-1_day_2026-12-20', 2000
            )
            """.trimIndent(),
        )

        migratedDb.query("SELECT COUNT(*) FROM agenda_event").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        migratedDb.query("SELECT COUNT(*) FROM agenda_event_audit").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        migratedDb.query("SELECT COUNT(*) FROM agenda_local_dispatch").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        migratedDb.close()
    }
}
