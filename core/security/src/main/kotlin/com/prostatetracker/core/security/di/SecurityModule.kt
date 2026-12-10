package com.prostatetracker.core.security.di

import com.prostatetracker.core.security.MonotonicClock
import com.prostatetracker.core.security.SessionLockManager
import com.prostatetracker.core.security.SystemMonotonicClock
import com.prostatetracker.core.security.VaultCryptoEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {

    @Provides
    @Singleton
    fun provideMonotonicClock(): MonotonicClock = SystemMonotonicClock()

    @Provides
    @Singleton
    fun provideVaultCryptoEngine(): VaultCryptoEngine = VaultCryptoEngine()

    @Provides
    @Singleton
    fun provideSessionLockManager(clock: MonotonicClock): SessionLockManager =
        SessionLockManager(clock = clock)
}
