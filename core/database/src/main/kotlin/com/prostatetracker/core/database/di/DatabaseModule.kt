package com.prostatetracker.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.prostatetracker.core.database.DatabaseTransactionRunner
import com.prostatetracker.core.database.ProstateTrackerDatabase
import com.prostatetracker.core.database.RoomDatabaseTransactionRunner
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
import com.prostatetracker.core.security.KeystoreManager
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.security.WrappedKeyMaterial
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

/**
 * Módulo Hilt para o banco criptografado Room + SQLCipher (`net.zetetic:sqlcipher-android`).
 * - Carrega a biblioteca nativa `sqlcipher`.
 * - Recupera ou gera a `DB_DEK` (256-bit) protegida pela `LOCAL_KEK` no Android Keystore.
 * - NUNCA utiliza `fallbackToDestructiveMigration()`.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideProstateTrackerDatabase(
        @ApplicationContext context: Context,
        keystoreManager: KeystoreManager,
        securePreferencesStore: SecurePreferencesStore,
    ): ProstateTrackerDatabase {
        System.loadLibrary("sqlcipher")

        val dbDek = resolveOrCreateDatabaseDek(keystoreManager, securePreferencesStore)
        // SupportOpenHelperFactory(byte[]) armazena a referência do array sem copiá-lo e
        // o Room abre o SQLite de forma lazy na primeira query. Passamos uma cópia dedicada
        // (`factoryKey`) para o SQLCipher e zeramos imediatamente apenas o buffer temporário `dbDek`.
        val factoryKey = dbDek.copyOf()
        val factory: SupportSQLiteOpenHelper.Factory = SupportOpenHelperFactory(factoryKey)

        return try {
            Room.databaseBuilder(
                context,
                ProstateTrackerDatabase::class.java,
                ProstateTrackerDatabase.DATABASE_NAME,
            )
                .openHelperFactory(factory)
                .addMigrations(
                    ProstateTrackerDatabase.MIGRATION_1_2,
                    ProstateTrackerDatabase.MIGRATION_2_3,
                    ProstateTrackerDatabase.MIGRATION_3_4,
                )
                .build()
        } finally {
            KeystoreManager.wipe(dbDek)
        }
    }

    private fun resolveOrCreateDatabaseDek(
        keystoreManager: KeystoreManager,
        securePreferencesStore: SecurePreferencesStore,
    ): ByteArray = runBlocking {
        val prefs = securePreferencesStore.currentPreferences()
        val existingWrapped = prefs.dbDekWrappedBase64
        if (!existingWrapped.isNullOrBlank()) {
            val wrapped = WrappedKeyMaterial.fromCompactString(existingWrapped)
            keystoreManager.unwrapDek(wrapped)
        } else {
            val freshDek = keystoreManager.generateDatabaseDek()
            val wrapped = keystoreManager.wrapDek(freshDek)
            securePreferencesStore.saveWrappedDbDek(wrapped.toCompactString())
            freshDek
        }
    }

    @Provides
    fun providePatientProfileDao(db: ProstateTrackerDatabase): PatientProfileDao = db.patientProfileDao()

    @Provides
    fun provideLaboratoryDao(db: ProstateTrackerDatabase): LaboratoryDao = db.laboratoryDao()

    @Provides
    fun providePsaExamDao(db: ProstateTrackerDatabase): PsaExamDao = db.psaExamDao()

    @Provides
    fun provideMedicationRecordDao(db: ProstateTrackerDatabase): MedicationRecordDao = db.medicationRecordDao()

    @Provides
    fun provideClinicalConditionDao(db: ProstateTrackerDatabase): ClinicalConditionDao = db.clinicalConditionDao()

    @Provides
    fun providePreAnalyticalInterferenceDao(db: ProstateTrackerDatabase): PreAnalyticalInterferenceDao =
        db.preAnalyticalInterferenceDao()

    @Provides
    fun provideComplementaryExamDao(db: ProstateTrackerDatabase): ComplementaryExamDao = db.complementaryExamDao()

    @Provides
    fun provideRuleCatalogSnapshotDao(db: ProstateTrackerDatabase): RuleCatalogSnapshotDao =
        db.ruleCatalogSnapshotDao()

    @Provides
    fun provideClinicalInterpretationSnapshotDao(db: ProstateTrackerDatabase): ClinicalInterpretationSnapshotDao =
        db.clinicalInterpretationSnapshotDao()

    @Provides
    fun provideSyncDao(db: ProstateTrackerDatabase): SyncDao = db.syncDao()

    @Provides
    fun provideAgendaDao(db: ProstateTrackerDatabase): AgendaDao = db.agendaDao()

    @Provides
    @Singleton
    fun provideDatabaseTransactionRunner(db: ProstateTrackerDatabase): DatabaseTransactionRunner =
        RoomDatabaseTransactionRunner(db)
}
