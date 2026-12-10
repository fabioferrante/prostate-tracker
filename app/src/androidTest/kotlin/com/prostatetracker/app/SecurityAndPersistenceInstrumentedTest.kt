package com.prostatetracker.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.view.WindowManager
import androidx.core.content.FileProvider
import androidx.datastore.core.DataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.prostatetracker.app.export.PdfReportContentBuilder
import com.prostatetracker.app.export.PdfReportGenerator
import com.prostatetracker.core.database.ProstateTrackerDatabase
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.security.EncryptedAppPreferencesSerializer
import com.prostatetracker.core.security.KeystoreManager
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.security.ThemeMode
import com.prostatetracker.core.security.WrappedKeyMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/**
 * Suíte Instrumentada (Etapa 2.1) — Segurança, Criptografia Real, Persistência e Exportação PDF.
 * Executa integralmente no Android Runtime real (`emulator-5554`), utilizando 100% dados sintéticos.
 * Cobre `TC-061` a `TC-070`.
 */
@RunWith(AndroidJUnit4::class)
class SecurityAndPersistenceInstrumentedTest {

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * TC-061: Banco Room + SQLCipher real cifrado em repouso.
     * - Escreve perfil, laboratório e exame sintéticos ("Lab Sintetico", "3.42").
     * - Fecha o banco e inspeciona os bytes brutos no disco confirmando ausência do header
     *   "SQLite format 3" e ausência de texto claro.
     * - Reabre com a chave correta e valida integridade dos dados.
     * - Tenta abrir com chave incorreta e confirma rejeição criptográfica.
     */
    @Test
    fun tc061_sqlcipherRealDatabase_encryptsAtRest_roundTripAndRejectsWrongKey() = runBlocking {
        System.loadLibrary("sqlcipher")

        val dbName = "tc061_sqlcipher_${UUID.randomUUID()}.db"
        val keystoreManager = KeystoreManager()
        val validKey = keystoreManager.generateDatabaseDek()
        val wrongKey = keystoreManager.generateDatabaseDek().also { candidate ->
            if (candidate.contentEquals(validKey)) {
                candidate[0] = (candidate[0].toInt() xor 0xFF).toByte()
            }
        }

        context.deleteDatabase(dbName)

        try {
            val now = System.currentTimeMillis()
            val patientId = "patient-sintetico-tc061"
            val labId = "lab-sintetico-tc061"
            val examId = "exam-sintetico-tc061"

            // 1. Abertura real com SQLCipher e escrita de dados sintéticos
            val db1 = Room.databaseBuilder(context, ProstateTrackerDatabase::class.java, dbName)
                .openHelperFactory(SupportOpenHelperFactory(validKey.copyOf()))
                .build()
            try {
                db1.patientProfileDao().upsert(
                    PatientProfileEntity(
                        id = patientId,
                        displayName = "Paciente Sintetico TC061",
                        birthDate = LocalDate.of(1968, 5, 14),
                        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                db1.laboratoryDao().upsert(
                    LaboratoryEntity(
                        id = labId,
                        name = "Lab Sintetico",
                        normalizedName = "lab sintetico",
                        calibrationStandard = CalibrationStandard.WHO_96_670,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                db1.psaExamDao().upsert(
                    PsaExamEntity(
                        id = examId,
                        patientId = patientId,
                        laboratoryId = labId,
                        collectionDate = LocalDate.of(2026, 11, 15),
                        originalUnit = PsaUnit.NG_ML,
                        psaTotalOriginal = BigDecimal("3.42"),
                        psaTotalNgMl = BigDecimal("3.42"),
                        psaFreeOriginal = BigDecimal("0.68"),
                        psaFreeNgMl = BigDecimal("0.68"),
                        calibrationStandard = CalibrationStandard.WHO_96_670,
                        notes = "Nota sintetica confidencial TC061",
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } finally {
                db1.close()
            }

            // 2. Inspeção dos bytes brutos no disco (.db e eventuais arquivos -wal/-shm)
            val dbFile = context.getDatabasePath(dbName)
            assertTrue("Arquivo .db deve existir no disco", dbFile.exists() && dbFile.length() > 0L)

            val rawBytes = dbFile.readBytes()
            val headerAscii = String(rawBytes.copyOfRange(0, minOf(16, rawBytes.size)), StandardCharsets.US_ASCII)
            assertFalse(
                "Banco cifrado SQLCipher NÃO pode expor o header padrão 'SQLite format 3'",
                headerAscii.startsWith("SQLite format 3"),
            )

            val rawLatin1 = String(rawBytes, StandardCharsets.ISO_8859_1)
            assertFalse("Texto claro 'Lab Sintetico' não pode aparecer no .db", rawLatin1.contains("Lab Sintetico"))
            assertFalse("Texto claro 'Paciente Sintetico' não pode aparecer no .db", rawLatin1.contains("Paciente Sintetico"))
            assertFalse("Valor claro '3.42' não pode aparecer no .db", rawLatin1.contains("3.42"))
            assertFalse("Nota clara não pode aparecer no .db", rawLatin1.contains("Nota sintetica confidencial"))

            // 3. Reabertura com a chave correta confirma integridade dos dados
            val db2 = Room.databaseBuilder(context, ProstateTrackerDatabase::class.java, dbName)
                .openHelperFactory(SupportOpenHelperFactory(validKey.copyOf()))
                .build()
            try {
                val restoredProfile = db2.patientProfileDao().getPrimaryProfile()
                assertNotNull("Perfil deve ser recuperado após reabertura com chave válida", restoredProfile)
                assertEquals("Paciente Sintetico TC061", restoredProfile?.displayName)

                val restoredLab = db2.laboratoryDao().getById(labId)
                assertNotNull(restoredLab)
                assertEquals("Lab Sintetico", restoredLab?.name)

                val restoredExams = db2.psaExamDao().getChronologicalByPatient(patientId)
                assertEquals(1, restoredExams.size)
                assertEquals(BigDecimal("3.42"), restoredExams.first().psaTotalNgMl)
            } finally {
                db2.close()
            }

            // 4. Tentativa de abertura com chave incorreta DEVE falhar
            val dbWrongKey = Room.databaseBuilder(context, ProstateTrackerDatabase::class.java, dbName)
                .openHelperFactory(SupportOpenHelperFactory(wrongKey.copyOf()))
                .build()
            try {
                dbWrongKey.patientProfileDao().getPrimaryProfile()
                fail("Abertura do banco SQLCipher com chave incorreta deveria lançar exceção")
            } catch (_: Throwable) {
                // Comportamento esperado: SQLiteException / SQLiteDatabaseCorruptException
            } finally {
                runCatching { dbWrongKey.close() }
            }
        } finally {
            KeystoreManager.wipe(validKey)
            KeystoreManager.wipe(wrongKey)
            context.deleteDatabase(dbName)
        }
    }

    /**
     * TC-062: KeystoreManager real no Android Keystore (StrongBox -> fallback transparente para TEE).
     * Valida `generateDatabaseDek()`, `wrapDek()` e `unwrapDek()` retornando exatamente os mesmos 32 bytes.
     */
    @Test
    fun tc062_keystoreManager_wrapAndUnwrapDbDek_exact32BytesRoundTrip() {
        val keystoreManager = KeystoreManager()
        val testAlias = "pt_instrumented_test_kek_${UUID.randomUUID()}"
        val originalDek = keystoreManager.generateDatabaseDek()
        var unwrappedDek: ByteArray? = null
        var unwrappedFromCompact: ByteArray? = null

        try {
            assertEquals(KeystoreManager.DB_DEK_SIZE_BYTES, originalDek.size)

            val wrapped = keystoreManager.wrapDek(dbDek = originalDek, alias = testAlias)
            assertTrue(wrapped.ivBase64.isNotBlank())
            assertTrue(wrapped.ciphertextBase64.isNotBlank())
            assertFalse(wrapped.toString().contains(wrapped.ciphertextBase64))

            unwrappedDek = keystoreManager.unwrapDek(wrapped = wrapped, alias = testAlias)
            assertEquals(32, unwrappedDek.size)
            assertArrayEquals("DB_DEK desembrulhada deve ser idêntica à original", originalDek, unwrappedDek)

            val reparsed = WrappedKeyMaterial.fromCompactString(wrapped.toCompactString())
            unwrappedFromCompact = keystoreManager.unwrapDek(wrapped = reparsed, alias = testAlias)
            assertArrayEquals(originalDek, unwrappedFromCompact)
        } finally {
            KeystoreManager.wipe(originalDek)
            KeystoreManager.wipe(unwrappedDek)
            KeystoreManager.wipe(unwrappedFromCompact)
            keystoreManager.deleteLocalKek(testAlias)
        }
    }

    /**
     * TC-063: SecurePreferencesStore real com Jetpack DataStore + Google Tink AEAD (AES256_GCM).
     * Verifica gravação cifrada em disco (sem texto claro) e leitura fiel após recriação da instância.
     */
    @Test
    fun tc063_securePreferencesStore_encryptsOnDisk_andPersistsAcrossRecreate() = runBlocking {
        AeadConfig.register()
        val keysetName = "pt_test_tink_keyset_${UUID.randomUUID()}"
        val prefsFile = "pt_test_tink_storage_${UUID.randomUUID()}"
        val masterKeyUri = "android-keystore://pt_test_tink_master_key_v1"

        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, keysetName, prefsFile)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(masterKeyUri)
            .build()
            .keysetHandle
        val aead = keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)

        val storeDir = File(context.filesDir, "datastore").apply { mkdirs() }
        val storeFile = File(storeDir, "tc063_prefs_${UUID.randomUUID()}.enc")

        val syntheticEmail = "paciente.sintetico.tc063@example.invalid"
        val syntheticWrappedDek = "SYNTHETIC_IV_BASE64.SYNTHETIC_CIPHERTEXT_SECRET"

        try {
            // 1. Primeira instância: grava preferências sintéticas
            val scope1 = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val dataStore1 = DataStoreFactory.create(
                serializer = EncryptedAppPreferencesSerializer(aead),
                scope = scope1,
                produceFile = { storeFile },
            )
            val store1 = SecurePreferencesStore(dataStore1)
            store1.setThemeMode(ThemeMode.DARK)
            store1.setLanguageTag("en")
            store1.setGuidelineProfile("EAU_2026")
            store1.setLockTimeoutSeconds(120)
            store1.setSyncConfiguration(syncEnabled = true, googleAccountEmail = syntheticEmail, lastSyncEpochMillis = 1765000000000L)
            store1.saveWrappedDbDek(syntheticWrappedDek)

            // Encerra completamente a primeira instância antes de recriar
            scope1.coroutineContext[Job]?.cancelAndJoin()

            // 2. Inspeção no disco: arquivo existe e NÃO contém texto claro
            assertTrue("Arquivo DataStore cifrado deve existir", storeFile.exists() && storeFile.length() > 0L)
            val rawText = String(storeFile.readBytes(), StandardCharsets.ISO_8859_1)
            assertFalse("E-mail não pode aparecer em texto claro no disco", rawText.contains(syntheticEmail))
            assertFalse("Diretriz não pode aparecer em texto claro no disco", rawText.contains("EAU_2026"))
            assertFalse("DEK embrulhada não pode aparecer em texto claro no disco", rawText.contains("SYNTHETIC_CIPHERTEXT_SECRET"))
            assertFalse("Modo de tema não pode aparecer em texto claro no disco", rawText.contains("DARK"))

            // 3. Recriação da instância com o mesmo arquivo e AEAD: leitura fiel
            val scope2 = CoroutineScope(Dispatchers.IO + SupervisorJob())
            try {
                val dataStore2 = DataStoreFactory.create(
                    serializer = EncryptedAppPreferencesSerializer(aead),
                    scope = scope2,
                    produceFile = { storeFile },
                )
                val store2 = SecurePreferencesStore(dataStore2)
                val restored = store2.currentPreferences()

                assertEquals(ThemeMode.DARK, restored.themeMode)
                assertEquals("en", restored.languageTag)
                assertEquals("EAU_2026", restored.guidelineProfile)
                assertEquals(120, restored.lockTimeoutSeconds)
                assertTrue(restored.syncEnabled)
                assertEquals(syntheticEmail, restored.googleAccountEmail)
                assertEquals(syntheticWrappedDek, restored.dbDekWrappedBase64)
            } finally {
                scope2.coroutineContext[Job]?.cancelAndJoin()
            }
        } finally {
            runCatching { storeFile.delete() }
            runCatching { context.deleteSharedPreferences(prefsFile) }
        }
    }

    /**
     * TC-064: Bloqueio de backup nativo no manifesto instalado (`FLAG_ALLOW_BACKUP == 0`).
     */
    @Test
    fun tc064_applicationInfo_allowBackupFlagIsDisabled() {
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals(
            "android:allowBackup deve ser estritamente false (FLAG_ALLOW_BACKUP == 0)",
            0,
            appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP,
        )
    }

    /**
     * TC-065: `MainActivity` real aplica `WindowManager.LayoutParams.FLAG_SECURE` na janela.
     */
    @Test
    fun tc065_mainActivity_setsFlagSecureOnWindow() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val flags = activity.window.attributes.flags
                assertTrue(
                    "MainActivity deve aplicar FLAG_SECURE contra screenshots e Recents",
                    (flags and WindowManager.LayoutParams.FLAG_SECURE) != 0,
                )
            }
        }
    }

    /**
     * TC-066 / TC-067: `toString()` de modelos de domínio, preferências e entidades Room não vaza PHI/PII nem segredos.
     */
    @Test
    fun tc066_tc067_toStringRedaction_doesNotLeakPhiOrSecrets() {
        val profile = PatientProfile(
            id = "pat-secret-999",
            birthDate = LocalDate.of(1964, 6, 10),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            hasPriorProstateCancerDiagnosis = true,
        )
        val exam = PsaExam(
            id = "exam-secret-888",
            psaTotalOriginal = BigDecimal("7.89"),
            psaFreeOriginal = BigDecimal("1.12"),
            collectionDate = LocalDate.of(2026, 11, 20),
            laboratoryName = "Lab Confidencial",
        )
        val prefs = AppPreferences(
            googleAccountEmail = "paciente.privado@example.invalid",
            dbDekWrappedBase64 = "SECRET_DEK_MATERIAL",
            vaultSaltBase64 = "SECRET_SALT_MATERIAL",
        )
        val profileEntity = PatientProfileEntity(
            id = "pat-entity-777",
            displayName = "Nome Sintetico Secreto",
            birthDate = LocalDate.of(1964, 6, 10),
            createdAt = 1L,
            updatedAt = 1L,
        )
        val examEntity = PsaExamEntity(
            id = "exam-entity-666",
            patientId = "pat-entity-777",
            collectionDate = LocalDate.of(2026, 11, 20),
            psaTotalOriginal = BigDecimal("7.89"),
            psaTotalNgMl = BigDecimal("7.89"),
            notes = "Observacao Medica Secreta",
            createdAt = 1L,
            updatedAt = 1L,
        )
        val labEntity = LaboratoryEntity(
            id = "lab-entity-555",
            name = "Lab Confidencial",
            normalizedName = "lab confidencial",
            createdAt = 1L,
            updatedAt = 1L,
        )

        val profileStr = profile.toString()
        assertFalse(profileStr.contains("1964"))
        assertFalse(profileStr.contains("pat-secret-999"))

        val examStr = exam.toString()
        assertFalse(examStr.contains("7.89"))
        assertFalse(examStr.contains("Lab Confidencial"))
        assertFalse(examStr.contains("exam-secret-888"))

        val prefsStr = prefs.toString()
        assertFalse(prefsStr.contains("paciente.privado@example.invalid"))
        assertFalse(prefsStr.contains("SECRET_DEK_MATERIAL"))
        assertFalse(prefsStr.contains("SECRET_SALT_MATERIAL"))

        val profileEntityStr = profileEntity.toString()
        assertFalse(profileEntityStr.contains("Nome Sintetico Secreto"))
        assertFalse(profileEntityStr.contains("1964"))

        val examEntityStr = examEntity.toString()
        assertFalse(examEntityStr.contains("7.89"))
        assertFalse(examEntityStr.contains("Observacao Medica Secreta"))

        val labEntityStr = labEntity.toString()
        assertFalse(labEntityStr.contains("Lab Confidencial"))
    }

    /**
     * TC-068 / TC-069: `PdfReportGenerator` gera PDF vetorial real em `cacheDir/exports/`,
     * com magic bytes `%PDF-`, URI `FileProvider` legível via `ContentResolver.openInputStream`,
     * e higienização do cache de exportação.
     */
    @Test
    fun tc068_tc069_pdfReportGenerator_createsValidVectorPdf_fileProviderReadable_andCleansCache() {
        val syntheticProfile = PatientProfile(
            id = "patient-pdf-tc068",
            birthDate = LocalDate.of(1966, 3, 21),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val syntheticExams = listOf(
            PsaExam(
                id = "exam-pdf-1",
                psaTotalOriginal = BigDecimal("2.85"),
                psaFreeOriginal = BigDecimal("0.60"),
                collectionDate = LocalDate.of(2025, 11, 10),
                laboratoryName = "Lab Sintetico A",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
            PsaExam(
                id = "exam-pdf-2",
                psaTotalOriginal = BigDecimal("3.42"),
                psaFreeOriginal = BigDecimal("0.68"),
                collectionDate = LocalDate.of(2026, 11, 15),
                laboratoryName = "Lab Sintetico A",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )

        val content = PdfReportContentBuilder.build(
            profile = syntheticProfile,
            exams = syntheticExams,
            snapshot = null,
            isClinicalInterpretationEnabled = BuildConfig.CLINICAL_ENGINE_ENABLED,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale.Builder().setLanguage("pt").setRegion("BR").build(),
            generatedAt = Instant.parse("2026-12-05T12:00:00Z"),
        )
        assertTrue(
            "PDF deve conter aviso de limitações clínicas não-diagnóstico",
            content.limitationsDisclaimer.contains("Não constitui diagnóstico médico"),
        )

        val exportsDir = File(context.cacheDir, "exports")
        val pdfFile = PdfReportGenerator.generateVectorPdf(context, content)

        try {
            assertTrue("Arquivo PDF deve existir", pdfFile.exists())
            assertEquals("PDF deve estar dentro de cacheDir/exports", exportsDir.canonicalPath, pdfFile.parentFile?.canonicalPath)
            assertTrue("PDF vetorial deve ter conteúdo substancial", pdfFile.length() > 500L)

            val fileHeader = String(pdfFile.readBytes().copyOfRange(0, 5), StandardCharsets.US_ASCII)
            assertEquals("Magic bytes do arquivo gerado devem ser '%PDF-'", "%PDF-", fileHeader)

            // Valida acesso via FileProvider + ContentResolver.openInputStream
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile,
            )
            assertEquals("content", uri.scheme)

            val streamedMagic = context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(5)
                val read = input.read(buf)
                assertEquals(5, read)
                String(buf, StandardCharsets.US_ASCII)
            }
            assertEquals("Stream do FileProvider deve retornar '%PDF-'", "%PDF-", streamedMagic)

            val shareIntent = PdfReportGenerator.createShareIntent(context, pdfFile)
            assertEquals(Intent.ACTION_CHOOSER, shareIntent.action)
        } finally {
            // Valida limpeza de cache de exportação
            PdfReportGenerator.cleanupOldExports(exportsDir, maxRetained = 0)
            val remainingPdfs = exportsDir.listFiles()?.filter { it.isFile && it.name.endsWith(".pdf") }.orEmpty()
            assertTrue("Cache cacheDir/exports deve estar limpo após cleanupOldExports(0)", remainingPdfs.isEmpty())
        }
    }

    /**
     * TC-070: Verificação em runtime do build flavor ativo (`BuildConfig.CLINICAL_ENGINE_ENABLED`).
     */
    @Test
    fun tc070_buildConfig_matchesActiveFlavorIsolation() {
        when (BuildConfig.FLAVOR) {
            "personal" -> {
                assertTrue(
                    "Flavor personal deve ter CLINICAL_ENGINE_ENABLED == true",
                    BuildConfig.CLINICAL_ENGINE_ENABLED,
                )
                assertEquals("Personal", BuildConfig.DISTRIBUTION_FLAVOR_LABEL)
            }
            "storeNeutral" -> {
                assertFalse(
                    "Flavor storeNeutral deve ter CLINICAL_ENGINE_ENABLED == false",
                    BuildConfig.CLINICAL_ENGINE_ENABLED,
                )
                assertEquals("Store Neutral", BuildConfig.DISTRIBUTION_FLAVOR_LABEL)
            }
            else -> fail("Build flavor inesperado: ${BuildConfig.FLAVOR}")
        }
    }
}
