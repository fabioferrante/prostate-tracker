package com.prostatetracker.core.sync.di

import android.content.Context
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.security.VaultCryptoEngine
import com.prostatetracker.core.sync.DriveAppDataClient
import com.prostatetracker.core.sync.DriveAuthorizationProvider
import com.prostatetracker.core.sync.DriveSyncOrchestrator
import com.prostatetracker.core.sync.GoogleDriveAuthorizationBridge
import com.prostatetracker.core.sync.PostSyncAgendaReconciler
import com.prostatetracker.core.sync.SyncConflictResolver
import com.prostatetracker.core.sync.SyncKeySessionProvider
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Sessão de chave de sincronização em memória (opt-in).
 * Mantém uma cópia defensiva da `SYNC_DEK` apenas enquanto o usuário ativou o sync
 * e limpa com `.fill(0)` ao bloquear ou desconectar.
 */
@Singleton
class InMemorySyncKeySession : SyncKeySessionProvider {
    @Volatile
    private var activeDek: ByteArray? = null

    @Synchronized
    fun setSyncDek(dek: ByteArray) {
        clear()
        activeDek = dek.copyOf()
    }

    override suspend fun getActiveSyncDek(): ByteArray? = synchronized(this) {
        activeDek?.copyOf()
    }

    @Synchronized
    fun clear() {
        activeDek?.fill(0)
        activeDek = null
    }
}

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {

    @Provides
    @Singleton
    fun provideSyncOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideDriveAppDataClient(okHttpClient: OkHttpClient): DriveAppDataClient =
        DriveAppDataClient(okHttpClient = okHttpClient)

    @Provides
    @Singleton
    fun provideSyncConflictResolver(): SyncConflictResolver = SyncConflictResolver()

    @Provides
    @Singleton
    fun provideDriveAuthorizationProvider(
        @ApplicationContext context: Context,
        securePreferencesStore: SecurePreferencesStore,
    ): DriveAuthorizationProvider = GoogleDriveAuthorizationBridge(
        context = context,
        securePreferencesStore = securePreferencesStore,
    )

    @Provides
    @Singleton
    fun provideInMemorySyncKeySession(): InMemorySyncKeySession = InMemorySyncKeySession()

    @Provides
    @Singleton
    fun provideSyncKeySessionProvider(
        session: InMemorySyncKeySession,
    ): SyncKeySessionProvider = session

    @Provides
    @Singleton
    fun provideDriveSyncOrchestrator(
        driveClient: DriveAppDataClient,
        vaultCryptoEngine: VaultCryptoEngine,
        conflictResolver: SyncConflictResolver,
    ): DriveSyncOrchestrator = DriveSyncOrchestrator(
        driveClient = driveClient,
        vaultCryptoEngine = vaultCryptoEngine,
        conflictResolver = conflictResolver,
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncOptionalBindsModule {
    @BindsOptionalOf
    abstract fun bindOptionalPostSyncAgendaReconciler(): PostSyncAgendaReconciler
}
