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
 * TC-CONC-016 (Garantia G4 — Bloco B.3.2):
 * Validação estrutural real da migração Room v3 -> v4 (`3.json -> 4.json`)
 * preservando 100% dos registros legados com `version_vector_json = '{}'`
 * (sem inventar vetores sintéticos) e permitindo novos registros com JSON causal válido.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigration3To4InstrumentedTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ProstateTrackerDatabase::class.java,
    )

    @Test
    fun migrate3To4PreservesLegacyAgendaEventsWithEmptyVectorAndAcceptsNewVectors() {
        val dbName = "migration_3_4_test.db"

        // 1. Cria banco na versão 3 e popula paciente + exame + evento legado da agenda + auditoria
        helper.createDatabase(dbName, 3).apply {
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
                    'patient-v3-1', 'Paciente Legado v3', '1965-05-10', 'BR_CONJUNTAS_2026',
                    'NONE', '[]', 'NOT_DECLARED', 0, 0, 0, 0, 0, 0,
                    '1.0.0', 1000, 1000, 1000, 1, '', 'dev-legacy'
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO agenda_event (
                    id, patient_id, origin, category, status,
                    scheduled_date, conditions_summary_json, reference_ids_json,
                    title, notification_enabled, created_at, updated_at,
                    revision, hlc_timestamp, origin_device_id
                ) VALUES (
                    'ev-legacy-1', 'patient-v3-1', 'MANUAL_REMINDER', 'OTHER_PERSONAL', 'SCHEDULED',
                    '2026-12-20', '[]', '[]', 'Consulta Urologista', 1, 2000, 2000,
                    2, '', 'dev-legacy'
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO agenda_event_audit (
                    id, event_id, from_status, to_status, reason, actor, occurred_at_ms
                ) VALUES (
                    'aud-legacy-1', 'ev-legacy-1', NULL, 'SCHEDULED', 'CREATED_BY_USER', 'USER', 2000
                )
                """.trimIndent(),
            )
            close()
        }

        // 2. Executa MIGRATION_3_4 e valida schema 4.json automaticamente
        val migratedDb = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            ProstateTrackerDatabase.MIGRATION_3_4,
        )

        // 3. Registro legado preservado integralmente com version_vector_json = '{}'
        migratedDb.query(
            "SELECT id, title, revision, version_vector_json FROM agenda_event WHERE id = 'ev-legacy-1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ev-legacy-1", cursor.getString(0))
            assertEquals("Consulta Urologista", cursor.getString(1))
            assertEquals(2L, cursor.getLong(2))
            assertEquals("{}", cursor.getString(3))
        }

        // 4. Novo registro grava version_vector_json válido normalmente
        migratedDb.execSQL(
            """
            INSERT INTO agenda_event (
                id, patient_id, origin, category, status,
                scheduled_date, conditions_summary_json, reference_ids_json,
                title, notification_enabled, created_at, updated_at,
                revision, hlc_timestamp, origin_device_id, version_vector_json
            ) VALUES (
                'ev-v4-1', 'patient-v3-1', 'PHYSICIAN_DEFINED_DATE', 'PSA_ROUTINE_FOLLOW_UP', 'SCHEDULED',
                '2027-01-15', '[]', '[]', 'PSA de controle', 1, 3000, 3000,
                1, '', '11111111-1111-4111-8111-111111111111',
                '{"11111111-1111-4111-8111-111111111111":1}'
            )
            """.trimIndent(),
        )

        migratedDb.query(
            "SELECT version_vector_json FROM agenda_event WHERE id = 'ev-v4-1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("""{"11111111-1111-4111-8111-111111111111":1}""", cursor.getString(0))
        }

        // 5. Auditoria intacta
        migratedDb.query("SELECT COUNT(*) FROM agenda_event_audit WHERE id = 'aud-legacy-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        migratedDb.close()
    }
}
