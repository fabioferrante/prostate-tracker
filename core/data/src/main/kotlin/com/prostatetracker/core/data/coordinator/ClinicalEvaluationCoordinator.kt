package com.prostatetracker.core.data.coordinator

import com.prostatetracker.core.data.mapper.computeClinicalInputDigestSha256
import com.prostatetracker.core.data.mapper.toEntity
import com.prostatetracker.core.data.mapper.toSnapshotEntity
import com.prostatetracker.core.data.repository.ExamRepository
import com.prostatetracker.core.data.repository.InterpretationRepository
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.ClinicalEngine
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.GuidelineProfile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resultado explícito e rastreável de uma avaliação clínica transacional (Bloco A.2).
 * Substitui falhas silenciosas por retorno explícito sem mascarar erros.
 */
sealed interface ClinicalEvaluationResult {
    data class Success(val snapshot: ClinicalInterpretationSnapshot) : ClinicalEvaluationResult
    data class Failure(
        val reason: String,
        val cause: Throwable? = null,
    ) : ClinicalEvaluationResult
}

/**
 * Coordenador transacional de avaliação clínica determinística:
 * 1. Reúne os dados observados persistidos (`PatientProfile`, `PsaExam`, `MedicationRecord`,
 *    `ClinicalCondition`, `PreAnalyticalInterferenceEvent`, `ComplementaryExam`).
 * 2. Monta `ClinicalEngineInput` e executa `ClinicalEngine.evaluate(...)`.
 * 3. Calcula `inputDigestSha256` completo (DA-02) e persiste `ClinicalInterpretationSnapshotEntity`
 *    com chave primária única UUID v7 (DA-03) de forma estritamente *append-only*.
 */
@Singleton
class ClinicalEvaluationCoordinator @Inject constructor(
    private val patientRepository: PatientRepository,
    private val examRepository: ExamRepository,
    private val interpretationRepository: InterpretationRepository,
    private val clinicalEngine: ClinicalEngine,
    private val ruleCatalogProvider: RuleCatalogProvider,
    private val clock: Clock = Clock.systemUTC(),
) {
    // M-02: Serializa avaliações concorrentes para impedir inserção duplicada de snapshots.
    private val evaluationMutex = Mutex()

    suspend fun evaluateAndPersistResult(
        patientId: String? = null,
        triggerExamId: String? = null,
        guidelineProfileOverride: GuidelineProfile? = null,
        referenceDate: LocalDate = LocalDate.now(clock),
    ): ClinicalEvaluationResult {
        return try {
            val snapshot = evaluateAndPersist(
                patientId = patientId,
                triggerExamId = triggerExamId,
                guidelineProfileOverride = guidelineProfileOverride,
                referenceDate = referenceDate,
            )
            ClinicalEvaluationResult.Success(snapshot)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            ClinicalEvaluationResult.Failure(
                reason = t.message ?: t::class.java.simpleName,
                cause = t,
            )
        }
    }

    suspend fun evaluateAndPersist(
        patientId: String? = null,
        triggerExamId: String? = null,
        guidelineProfileOverride: GuidelineProfile? = null,
        referenceDate: LocalDate = LocalDate.now(clock),
    ): ClinicalInterpretationSnapshot = evaluationMutex.withLock {
        val profile = patientRepository.getPrimaryProfile()
            ?.takeIf { patientId == null || it.id == patientId }
            ?: error("PatientProfile not found for evaluation")

        val psaExams = examRepository.getChronologicalPsaExams(profile.id)
        val medications = examRepository.getMedications(profile.id)
        val conditions = examRepository.getConditions(profile.id)
        val interferenceEvents = examRepository.getInterferenceEvents(profile.id)
        val complementaryExams = examRepository.getComplementaryExams(profile.id)

        val effectiveGuideline = guidelineProfileOverride ?: profile.guidelineProfile
        val input = ClinicalEngineInput(
            patientProfile = profile,
            psaExams = psaExams,
            medications = medications,
            conditions = conditions,
            interferenceEvents = interferenceEvents,
            complementaryExams = complementaryExams,
            referenceDate = referenceDate,
            guidelineProfile = effectiveGuideline,
            ruleCatalogVersion = ruleCatalogProvider.catalogVersion,
        )

        val snapshot = clinicalEngine.evaluate(input)
        val fullInputDigest = computeClinicalInputDigestSha256(input)
        val nowMs = clock.millis()

        val effectiveTriggerExamId = triggerExamId ?: psaExams.lastOrNull()?.id
        val newSnapshotEntity = snapshot.toEntity(
            patientId = profile.id,
            triggerExamId = effectiveTriggerExamId,
            inputDigestSha256 = fullInputDigest,
            persistedRowId = UuidV7Generator.generate(nowMs),
        )

        val latestSnapshot = interpretationRepository.getLatestSnapshot(profile.id)
        if (latestSnapshot != null &&
            latestSnapshot.inputDigestSha256 == newSnapshotEntity.inputDigestSha256 &&
            latestSnapshot.guidelineProfile == newSnapshotEntity.guidelineProfile &&
            latestSnapshot.ruleCatalogVersionId == newSnapshotEntity.ruleCatalogVersionId &&
            latestSnapshot.engineStatus == newSnapshotEntity.engineStatus
        ) {
            return@withLock snapshot.copy(
                snapshotId = latestSnapshot.id,
                temporalGuidance = snapshot.temporalGuidance?.copy(
                    evaluationSnapshotId = latestSnapshot.id,
                ),
            )
        }

        interpretationRepository.ensureRuleCatalogSnapshot(
            ruleCatalogProvider.toSnapshotEntity(createdAtEpochMs = nowMs),
        )

        interpretationRepository.appendInterpretationSnapshot(newSnapshotEntity)

        return@withLock snapshot.copy(
            snapshotId = newSnapshotEntity.id,
            temporalGuidance = snapshot.temporalGuidance?.copy(
                evaluationSnapshotId = newSnapshotEntity.id,
            ),
        )
    }
}
