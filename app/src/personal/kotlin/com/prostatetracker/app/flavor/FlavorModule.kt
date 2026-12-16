package com.prostatetracker.app.flavor

import android.content.Context
import com.prostatetracker.app.BuildConfig
import com.prostatetracker.app.updater.AndroidApkIdentityInspector
import com.prostatetracker.app.updater.ApkDownloader
import com.prostatetracker.app.updater.ApkIntegrityVerifier
import com.prostatetracker.app.updater.AppUpdateController
import com.prostatetracker.app.updater.AppUpdateUiSection
import com.prostatetracker.app.updater.GitHubReleaseClient
import com.prostatetracker.app.updater.PersonalAppUpdateController
import com.prostatetracker.app.updater.PersonalAppUpdateUiSection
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
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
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

    @Provides
    @Singleton
    fun provideAppUpdateController(
        @ApplicationContext context: Context,
    ): AppUpdateController = PersonalAppUpdateController(
        appContext = context,
        releaseClient = GitHubReleaseClient(),
        downloader = ApkDownloader(updatesDir = File(context.cacheDir, "updates")),
        integrityVerifier = ApkIntegrityVerifier(AndroidApkIdentityInspector(context)),
    )

    @Provides
    @Singleton
    fun provideAppUpdateUiSection(): AppUpdateUiSection = PersonalAppUpdateUiSection()
}
