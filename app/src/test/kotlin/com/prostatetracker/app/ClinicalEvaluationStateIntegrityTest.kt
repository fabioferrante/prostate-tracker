package com.prostatetracker.app

import com.prostatetracker.app.flavor.DefaultDistributionCapabilities
import com.prostatetracker.app.state.ClinicalEvaluationStateReducer
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationResult
import com.prostatetracker.core.data.mapper.toEntity
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.RiskTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Testes unitários de integridade do fluxo M-01 (Bloco A.2.1):
 * reproduzem o cenário exato em que um snapshot anterior persistido no Room
 * não pode reaparecer como avaliação atual após falha na avaliação vigente.
 */
class ClinicalEvaluationStateIntegrityTest {

    private val personalCapabilities = DefaultDistributionCapabilities(
        isClinicalInterpretationEnabled = true,
        flavorLabel = "Personal",
    )

    private fun sampleSnapshot(id: String, hash: String): ClinicalInterpretationSnapshot =
        ClinicalInterpretationSnapshot(
            snapshotId = id,
            generatedAtUtc = Instant.parse("2026-12-09T12:00:00Z"),
            referenceDate = LocalDate.of(2026, 12, 9),
            engineContractVersion = "1.0.0",
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            rulesetSha256 = "ruleset-hash",
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            engineStatus = EngineStatus.EVALUATED,
            snapshotIntegrityHash = hash,
            layer1Observed = ObservedLayer(
                patientAgeYears = 60,
                riskTier = RiskTier.STANDARD,
                normalizedExams = emptyList(),
                latestImaging = null,
                activeFiveAriSummary = null,
                reportedInterferences = emptySet(),
            ),
            layer2Calculated = null,
            layer3Interpretations = emptyList(),
            layer4FollowUp = emptyList(),
            guidelineDivergences = emptyList(),
            missingDataNotices = emptyList(),
        )

    @Test
    fun staleRoomSnapshotNeverReappearsAfterFailedEvaluationAndRecoversOnSuccess() {
        // 1. Avaliação anterior válida persistida no Room
        val oldSnapshot = sampleSnapshot("snap-old-0001", "a".repeat(64))
        val persistedHistory = mutableListOf<ClinicalInterpretationSnapshotEntity>(
            oldSnapshot.toEntity(patientId = "p1", triggerExamId = "e1"),
        )

        var state = MainUiState(capabilities = personalCapabilities)
        state = ClinicalEvaluationStateReducer.onPersistedSnapshotObserved(
            current = state,
            persistedEntity = persistedHistory.last(),
            rulesetSha256 = "ruleset-hash",
        )
        assertNotNull(state.latestSnapshot)
        assertEquals("a".repeat(64), state.latestSnapshot!!.snapshotIntegrityHash)
        assertTrue(state.isClinicalInterpretationAvailable)

        // 2. Nova avaliação iniciada (loading)
        state = ClinicalEvaluationStateReducer.onEvaluationStarted(state)
        assertTrue(state.isEvaluatingClinical)

        // 3. Falha na nova avaliação
        state = ClinicalEvaluationStateReducer.onEvaluationFinished(
            current = state,
            result = ClinicalEvaluationResult.Failure(reason = "Database read failure"),
        )
        assertFalse(state.isEvaluatingClinical)
        assertNull(state.latestSnapshot)
        assertEquals("Database read failure", state.clinicalEvaluationError)
        assertFalse(state.isClinicalInterpretationAvailable)

        // 4. Emissão subsequente do Flow do Room com o snapshot ANTERIOR ainda persistido
        state = ClinicalEvaluationStateReducer.onPersistedSnapshotObserved(
            current = state,
            persistedEntity = persistedHistory.last(),
            rulesetSha256 = "ruleset-hash",
        )
        // Snapshot anterior NÃO pode reaparecer como atual; erro deve continuar visível
        assertNull(state.latestSnapshot)
        assertEquals("Database read failure", state.clinicalEvaluationError)
        assertFalse(state.isClinicalInterpretationAvailable)
        // Histórico persistido no Room continua intacto (não foi apagado)
        assertEquals(1, persistedHistory.size)

        // 5. Nova avaliação iniciada e concluída com sucesso -> recuperação completa
        val freshSnapshot = sampleSnapshot("snap-new-0002", "b".repeat(64))
        persistedHistory.add(freshSnapshot.toEntity(patientId = "p1", triggerExamId = "e2"))

        state = ClinicalEvaluationStateReducer.onEvaluationStarted(state)
        assertTrue(state.isEvaluatingClinical)
        state = ClinicalEvaluationStateReducer.onEvaluationFinished(
            current = state,
            result = ClinicalEvaluationResult.Success(freshSnapshot),
        )
        assertFalse(state.isEvaluatingClinical)
        assertNull(state.clinicalEvaluationError)
        assertNotNull(state.latestSnapshot)
        assertEquals("b".repeat(64), state.latestSnapshot!!.snapshotIntegrityHash)
        assertTrue(state.isClinicalInterpretationAvailable)
        // Histórico preservou ambos os snapshots (append-only)
        assertEquals(2, persistedHistory.size)
    }

    @Test
    fun alternatingLoadingErrorSuccessStatesNeverLeakStaleErrorsOrSnapshots() {
        val snap1 = sampleSnapshot("snap-1", "1".repeat(64))
        val snap2 = sampleSnapshot("snap-2", "2".repeat(64))
        val entity1 = snap1.toEntity(patientId = "p1", triggerExamId = "e1")

        var state = MainUiState(capabilities = personalCapabilities)

        // Loading -> Success
        state = ClinicalEvaluationStateReducer.onEvaluationStarted(state)
        state = ClinicalEvaluationStateReducer.onEvaluationFinished(state, ClinicalEvaluationResult.Success(snap1))
        assertNull(state.clinicalEvaluationError)
        assertEquals(snap1.snapshotId, state.latestSnapshot?.snapshotId)

        // Loading -> Emissão concorrente do Room -> Failure
        state = ClinicalEvaluationStateReducer.onEvaluationStarted(state)
        state = ClinicalEvaluationStateReducer.onPersistedSnapshotObserved(state, entity1, "ruleset-hash")
        state = ClinicalEvaluationStateReducer.onEvaluationFinished(state, ClinicalEvaluationResult.Failure("Timeout"))
        assertNull(state.latestSnapshot)
        assertEquals("Timeout", state.clinicalEvaluationError)

        // Emissão tardia do Room continua bloqueada
        state = ClinicalEvaluationStateReducer.onPersistedSnapshotObserved(state, entity1, "ruleset-hash")
        assertNull(state.latestSnapshot)

        // Loading -> Success (erro antigo desaparece)
        state = ClinicalEvaluationStateReducer.onEvaluationStarted(state)
        state = ClinicalEvaluationStateReducer.onEvaluationFinished(state, ClinicalEvaluationResult.Success(snap2))
        assertNull(state.clinicalEvaluationError)
        assertEquals(snap2.snapshotId, state.latestSnapshot?.snapshotId)
    }
}
