package com.prostatetracker.app.di

import com.prostatetracker.app.agenda.AgendaNotificationScheduler
import com.prostatetracker.core.sync.PostSyncAgendaReconciler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Bindings Hilt da camada `:app` para integrar componentes de `:app` com interfaces neutras
 * expostas pelos módulos `:core:*` (ex.: `PostSyncAgendaReconciler`).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindPostSyncAgendaReconciler(
        scheduler: AgendaNotificationScheduler,
    ): PostSyncAgendaReconciler
}
