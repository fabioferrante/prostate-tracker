package com.prostatetracker.app.flavor

import com.prostatetracker.app.BuildConfig
import com.prostatetracker.app.updater.AppUpdateController
import com.prostatetracker.app.updater.AppUpdateUiSection
import com.prostatetracker.app.updater.StoreNeutralNoOpAppUpdateController
import com.prostatetracker.app.updater.StoreNeutralNoOpAppUpdateUiSection
import com.prostatetracker.core.data.agenda.AgendaReconciliationOutcome
import com.prostatetracker.core.data.agenda.ClinicalSuggestionReconciler
import com.prostatetracker.core.model.ClinicalEngine
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.Period
import java.util.UUID
import javax.inject.Singleton

/**
 * Implementação neutra (No-Op) exclusiva do flavor `storeNeutral`.
 * Não importa `:core:clinical-engine`, garantindo que o bytecode do motor clínico
 * fique fisicamente ausente do APK `storeNeutral` (`A2-05`).
 */
class StoreNeutralNoOpClinicalEngine : ClinicalEngine {
    override fun evaluate(input: ClinicalEngineInput): ClinicalInterpretationSnapshot {
        val ageYears = Period.between(input.patientProfile.birthDate, input.referenceDate).years.coerceAtLeast(0)
        val snapshotId = UUID.randomUUID().toString()
        return ClinicalInterpretationSnapshot(
            snapshotId = snapshotId,
            generatedAtUtc = Instant.now(),
            referenceDate = input.referenceDate,
            engineContractVersion = "store-neutral-noop-1.0",
            ruleCatalogVersion = input.ruleCatalogVersion,
            rulesetSha256 = "store-neutral-disabled",
            guidelineProfile = input.guidelineProfile,
            engineStatus = EngineStatus.INSUFFICIENT_DATA,
            snapshotIntegrityHash = "store-neutral-noop",
            layer1Observed = ObservedLayer(
                patientAgeYears = ageYears,
                riskTier = input.patientProfile.riskTier,
                normalizedExams = emptyList(),
                latestImaging = input.complementaryExams.lastOrNull(),
                activeFiveAriSummary = null,
                reportedInterferences = emptySet(),
            ),
            layer2Calculated = null,
            layer3Interpretations = emptyList(),
            layer4FollowUp = emptyList(),
            guidelineDivergences = emptyList(),
            missingDataNotices = emptyList(),
            temporalGuidance = TemporalFollowUpGuidance(
                priority = TemporalPriority.P0_BLOCKED,
                kind = TemporalGuidanceKind.BLOCKED,
                window = null,
                allowsManualPhysicianDate = false,
                blockReason = TemporalBlockReason.DISTRIBUTION_FLAVOR_NEUTRAL,
                sourceRuleId = "STORE-NEUTRAL-NOOP",
                guidelineProfile = input.guidelineProfile,
                guidelineVersion = "store-neutral",
                ruleCatalogVersion = input.ruleCatalogVersion,
                referenceIds = emptyList(),
                justificationKey = RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION,
                evaluationSnapshotId = snapshotId,
            ),
        )
    }
}

/**
 * Implementação No-Op exclusiva do flavor `storeNeutral` (`D-B2` Opção A / `TB-047`).
 * Retorna outcome vazio, zero acesso a regras clínicas e nunca altera nem apaga
 * eventos `CLINICAL_SUGGESTION` recebidos via round-trip de sync E2EE.
 */
class NoOpClinicalSuggestionReconciler : ClinicalSuggestionReconciler {
    override suspend fun reconcileFromLatestEvaluation(
        patientId: String,
        snapshot: ClinicalInterpretationSnapshot,
    ): AgendaReconciliationOutcome = AgendaReconciliationOutcome()
}

@Module
@InstallIn(SingletonComponent::class)
object FlavorModule {

    @Provides
    @Singleton
    fun provideDistributionCapabilities(): DistributionCapabilities =
        DefaultDistributionCapabilities(
            isClinicalInterpretationEnabled = false,
            flavorLabel = BuildConfig.DISTRIBUTION_FLAVOR_LABEL,
        )

    @Provides
    @Singleton
    fun provideAgendaCapabilities(): AgendaCapabilities = AgendaCapabilities(
        isClinicalSuggestionsEnabled = false,
        isManualAgendaEnabled = true,
    )

    @Provides
    @Singleton
    fun provideClinicalEngine(): ClinicalEngine = StoreNeutralNoOpClinicalEngine()

    @Provides
    @Singleton
    fun provideClinicalSuggestionReconciler(): ClinicalSuggestionReconciler =
        NoOpClinicalSuggestionReconciler()

    @Provides
    @Singleton
    fun provideAppUpdateController(): AppUpdateController =
        StoreNeutralNoOpAppUpdateController()

    @Provides
    @Singleton
    fun provideAppUpdateUiSection(): AppUpdateUiSection =
        StoreNeutralNoOpAppUpdateUiSection()
}
