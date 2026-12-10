package com.prostatetracker.core.data.di

import com.prostatetracker.core.data.agenda.AgendaRepository
import com.prostatetracker.core.data.agenda.DefaultAgendaRepository
import com.prostatetracker.core.data.repository.DefaultExamRepository
import com.prostatetracker.core.data.repository.DefaultInterpretationRepository
import com.prostatetracker.core.data.repository.DefaultPatientRepository
import com.prostatetracker.core.data.repository.DefaultPreferencesRepository
import com.prostatetracker.core.data.repository.ExamRepository
import com.prostatetracker.core.data.repository.InterpretationRepository
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

/**
 * Módulo Hilt do `:core:data`.
 * Faz o binding dos repositórios e fornece `Clock` e `RuleCatalogProvider`.
 * O binding de `ClinicalEngine` é fornecido por flavor no módulo `:app`
 * (`personal` usa `:core:clinical-engine`; `storeNeutral` fornece implementação neutra sem importar o motor).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindsModule {

    @Binds
    @Singleton
    abstract fun bindPatientRepository(impl: DefaultPatientRepository): PatientRepository

    @Binds
    @Singleton
    abstract fun bindExamRepository(impl: DefaultExamRepository): ExamRepository

    @Binds
    @Singleton
    abstract fun bindInterpretationRepository(impl: DefaultInterpretationRepository): InterpretationRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(impl: DefaultPreferencesRepository): PreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAgendaRepository(impl: DefaultAgendaRepository): AgendaRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DataProvidesModule {

    @Provides
    @Singleton
    fun provideUtcClock(): Clock = Clock.systemUTC()

    @Provides
    @Singleton
    fun provideRuleCatalogProvider(): RuleCatalogProvider = RuleCatalogProvider()
}
