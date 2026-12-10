package com.prostatetracker.app.state

import com.prostatetracker.core.data.coordinator.ClinicalEvaluationResult
import com.prostatetracker.core.data.mapper.toDomain
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity

/**
 * Redutor determinístico de estado da avaliação clínica na camada de UI (`M-01` — Bloco A.2.1).
 *
 * Invariantes de integridade clínica:
 * 1. Enquanto `clinicalEvaluationError != null`, nenhuma emissão do Flow do Room pode re-hidratar
 *    um snapshot histórico anterior como se fosse a avaliação atual.
 * 2. Enquanto uma avaliação está em andamento (`isEvaluatingClinical = true`), emissões do Room
 *    não sobrescrevem o estado vigente.
 * 3. Uma falha limpa `latestSnapshot = null` e expõe `clinicalEvaluationError`, sem apagar o
 *    snapshot histórico persistido no Room.
 * 4. Uma nova avaliação bem-sucedida limpa `clinicalEvaluationError = null` e restaura `latestSnapshot`.
 */
internal object ClinicalEvaluationStateReducer {

    fun onEvaluationStarted(current: MainUiState): MainUiState =
        current.copy(isEvaluatingClinical = true)

    fun onEvaluationFinished(
        current: MainUiState,
        result: ClinicalEvaluationResult,
    ): MainUiState = when (result) {
        is ClinicalEvaluationResult.Success -> current.copy(
            latestSnapshot = result.snapshot,
            clinicalEvaluationError = null,
            isEvaluatingClinical = false,
        )
        is ClinicalEvaluationResult.Failure -> current.copy(
            latestSnapshot = null,
            clinicalEvaluationError = result.reason,
            isEvaluatingClinical = false,
        )
    }

    fun onPersistedSnapshotObserved(
        current: MainUiState,
        persistedEntity: ClinicalInterpretationSnapshotEntity?,
        rulesetSha256: String,
    ): MainUiState {
        // Guarda obrigatória M-01: jamais reapresentar snapshot anterior enquanto houver erro ativo
        if (current.clinicalEvaluationError != null) {
            return current.copy(latestSnapshot = null)
        }
        if (current.isEvaluatingClinical) {
            return current
        }
        if (persistedEntity == null) {
            return current.copy(latestSnapshot = null)
        }
        if (current.latestSnapshot != null) {
            return current
        }
        val hydrated = runCatching { persistedEntity.toDomain(rulesetSha256) }.getOrNull()
        return current.copy(latestSnapshot = hydrated)
    }
}
