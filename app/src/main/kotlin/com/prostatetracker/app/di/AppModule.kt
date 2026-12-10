package com.prostatetracker.app.di

import com.prostatetracker.app.agenda.AgendaNotificationScheduler
import com.prostatetracker.app.analytics.AnalyticsBackend
import com.prostatetracker.app.analytics.FirebaseAnalyticsBackend
import com.prostatetracker.core.sync.PostSyncAgendaReconciler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Bindings Hilt da camada `:app` para integrar componentes de `:app` com interfaces neutras
 * expostas pelos módulos `:core:*` (ex.: `PostSyncAgendaReconciler`) e o backend opt-in de Analytics.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindPostSyncAgendaReconciler(
        scheduler: AgendaNotificationScheduler,
    ): PostSyncAgendaReconciler

    @Binds
    @Singleton
    abstract fun bindAnalyticsBackend(
        backend: FirebaseAnalyticsBackend,
    ): AnalyticsBackend
}
