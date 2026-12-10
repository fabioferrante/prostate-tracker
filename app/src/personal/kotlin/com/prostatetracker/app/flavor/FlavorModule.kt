package com.prostatetracker.app.flavor

import com.prostatetracker.app.BuildConfig
import com.prostatetracker.core.clinicalengine.DefaultClinicalEngine
import com.prostatetracker.core.data.agenda.AgendaLifecycleCoordinator
import com.prostatetracker.core.data.agenda.AgendaReconciliationOutcome
import com.prostatetracker.core.data.agenda.ClinicalSuggestionReconciler
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.ClinicalEngine
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Implementação exclusiva do flavor `personal` que delega a reconciliação
 * de sugestões clínicas passivas para `AgendaLifecycleCoordinator`.
 */
class DefaultClinicalSuggestionReconciler(
    private val lifecycleCoordinator: AgendaLifecycleCoordinator,
) : ClinicalSuggestionReconciler {
    override suspend fun reconcileFromLatestEvaluation(
        patientId: String,
        snapshot: ClinicalInterpretationSnapshot,
    ): AgendaReconciliationOutcome = lifecycleCoordinator.reconcileWithSnapshot(
        patientId = patientId,
        snapshot = snapshot,
    )
}

@Module
@InstallIn(SingletonComponent::class)
object FlavorModule {

    @Provides
    @Singleton
    fun provideDistributionCapabilities(): DistributionCapabilities =
        DefaultDistributionCapabilities(
            isClinicalInterpretationEnabled = BuildConfig.CLINICAL_ENGINE_ENABLED,
            flavorLabel = BuildConfig.DISTRIBUTION_FLAVOR_LABEL,
        )

    @Provides
    @Singleton
    fun provideAgendaCapabilities(): AgendaCapabilities = AgendaCapabilities(
        isClinicalSuggestionsEnabled = true,
        isManualAgendaEnabled = true,
    )

    @Provides
    @Singleton
    fun provideClinicalEngine(catalogProvider: RuleCatalogProvider): ClinicalEngine =
        DefaultClinicalEngine(catalogProvider = catalogProvider)

    @Provides
    @Singleton
    fun provideClinicalSuggestionReconciler(
        lifecycleCoordinator: AgendaLifecycleCoordinator,
    ): ClinicalSuggestionReconciler = DefaultClinicalSuggestionReconciler(
        lifecycleCoordinator = lifecycleCoordinator,
    )
}
