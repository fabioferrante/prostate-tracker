package com.prostatetracker.core.data.agenda

import com.prostatetracker.core.model.ClinicalInterpretationSnapshot

/**
 * Resumo dos IDs afetados por uma reconciliação da Agenda.
 */
data class AgendaReconciliationOutcome(
    val updatedEventIds: Set<String> = emptySet(),
    val createdEventIds: Set<String> = emptySet(),
    val cancelledEventIds: Set<String> = emptySet(),
) {
    val hasChanges: Boolean
        get() = updatedEventIds.isNotEmpty() || createdEventIds.isNotEmpty() || cancelledEventIds.isNotEmpty()
}

/**
 * Interface neutra para reconciliação de sugestões clínicas a partir de um snapshot avaliado.
 * - Flavor `personal` vincula `DefaultClinicalSuggestionReconciler` (delega a `AgendaLifecycleCoordinator`).
 * - Flavor `storeNeutral` vincula `NoOpClinicalSuggestionReconciler` (sem dependência do motor clínico).
 */
interface ClinicalSuggestionReconciler {
    suspend fun reconcileFromLatestEvaluation(
        patientId: String,
        snapshot: ClinicalInterpretationSnapshot,
    ): AgendaReconciliationOutcome
}
