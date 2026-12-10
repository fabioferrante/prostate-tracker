package com.prostatetracker.core.data

import com.prostatetracker.core.clinicalengine.DefaultClinicalEngine
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationCoordinator
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationResult
import com.prostatetracker.core.data.mapper.computeClinicalInputDigestSha256
import com.prostatetracker.core.data.mapper.toDomain
import com.prostatetracker.core.data.mapper.toEntity
import com.prostatetracker.core.data.repository.ExamRepository
import com.prostatetracker.core.data.repository.InterpretationRepository
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.RuleCatalogSnapshotEntity
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalCondition
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PreAnalyticalInterferenceEvent
import com.prostatetracker.core.model.PsaExam
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Testes de integridade do Bloco A.2 para `ClinicalEvaluationCoordinator` e `Mappers`:
 * - DA-02: Digest completo sensível a sintomas, volume/PI-RADS, PSA livre, lab e `resolvedDate`.
 * - DA-03: Troca de diretriz A -> B -> A no mesmo dia sem colisão de chave primária.
 * - Desserialização completa `toDomain()` preservando `TemporalFollowUpGuidance`.
 * - Tratamento explícito de falhas (`ClinicalEvaluationResult.Failure`).
 */
class BlockA2CoordinatorIntegrityTest {

    private val refDate = LocalDate.of(2026, 12, 9)
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC)
    private val catalogProvider = RuleCatalogProvider()
    private val engine = DefaultClinicalEngine(catalogProvider, fixedClock)

    @Test
    fun da02_inputDigestChangesForAllClinicallyRelevantFieldsAndRemainsStableWhenUnchanged() {
        val baseProfile = PatientProfile(
            id = "p-1",
            birthDate = LocalDate.of(1966, 5, 1),
            guidelineProfile = GuidelineProfile.EAU_2026,
        )
        val baseExam = PsaExam(
            id = "e-1",
            psaTotalOriginal = BigDecimal("3.40"),
            psaFreeOriginal = BigDecimal("0.60"),
            collectionDate = LocalDate.of(2026, 11, 20),
            laboratoryId = "lab-1",
            calibrationStandard = CalibrationStandard.WHO_96_670,
        )
        val baseEvent = PreAnalyticalInterferenceEvent(
            id = "ev-1",
            examId = "e-1",
            type = InterferenceType.UTI_ACTIVE_OR_LT_6W,
            eventDate = LocalDate.of(2026, 11, 10),
            resolvedDate = null,
        )
        val baseImaging = ComplementaryExam(
            id = "img-1",
            prostateVolumeCc = BigDecimal("40.0"),
            modality = ImagingModality.MRI,
            examDate = LocalDate.of(2026, 10, 1),
            piradsScore = 2,
        )
        val baseInput = ClinicalEngineInput(
            patientProfile = baseProfile,
            psaExams = listOf(baseExam),
            interferenceEvents = listOf(baseEvent),
            complementaryExams = listOf(baseImaging),
            referenceDate = refDate,
        )

        val d0 = computeClinicalInputDigestSha256(baseInput)
        assertEquals(d0, computeClinicalInputDigestSha256(baseInput.copy()))

        // Sintoma mudou
        val dSymptom = computeClinicalInputDigestSha256(baseInput.copy(patientProfile = baseProfile.copy(hasLuts = true)))
        assertNotEquals(d0, dSymptom)

        // Volume / PI-RADS mudou
        val dPirads = computeClinicalInputDigestSha256(baseInput.copy(complementaryExams = listOf(baseImaging.copy(piradsScore = 4))))
        assertNotEquals(d0, dPirads)

        // PSA livre mudou
        val dFree = computeClinicalInputDigestSha256(baseInput.copy(psaExams = listOf(baseExam.copy(psaFreeOriginal = BigDecimal("0.30")))))
        assertNotEquals(d0, dFree)

        // Laboratório mudou
        val dLab = computeClinicalInputDigestSha256(baseInput.copy(psaExams = listOf(baseExam.copy(laboratoryId = "lab-2"))))
        assertNotEquals(d0, dLab)

        // resolvedDate mudou (D7)
        val dResolved = computeClinicalInputDigestSha256(
            baseInput.copy(interferenceEvents = listOf(baseEvent.copy(resolvedDate = LocalDate.of(2026, 11, 25)))),
        )
        assertNotEquals(d0, dResolved)
    }

    @Test
    fun da03_guidelineSwitchABAOnSameDayDoesNotCollideAndPreservesHistory() = runTest {
        val profile = PatientProfile(
            id = "p-aba",
            birthDate = LocalDate.of(1966, 1, 1),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val exam = PsaExam(
            id = "e-1",
            psaTotalOriginal = BigDecimal("3.80"),
            collectionDate = LocalDate.of(2026, 11, 20),
            laboratoryId = "lab-1",
        )
        val interpRepo = FakeInterpretationRepository()
        val coordinator = ClinicalEvaluationCoordinator(
            patientRepository = FakePatientRepository(profile),
            examRepository = FakeExamRepository(listOf(exam)),
            interpretationRepository = interpRepo,
            clinicalEngine = engine,
            ruleCatalogProvider = catalogProvider,
            clock = fixedClock,
        )

        // A -> B -> A no mesmo dia (mesmo referenceDate)
        coordinator.evaluateAndPersist(guidelineProfileOverride = GuidelineProfile.BR_CONJUNTAS_2026, referenceDate = refDate)
        coordinator.evaluateAndPersist(guidelineProfileOverride = GuidelineProfile.EAU_2026, referenceDate = refDate)
        coordinator.evaluateAndPersist(guidelineProfileOverride = GuidelineProfile.BR_CONJUNTAS_2026, referenceDate = refDate)

        assertEquals(3, interpRepo.storedSnapshots.size)
        assertEquals(3, interpRepo.storedSnapshots.map { it.id }.toSet().size)
        assertEquals(1, interpRepo.storedSnapshots.count { it.isLatestForTrigger })
        assertEquals(GuidelineProfile.BR_CONJUNTAS_2026, interpRepo.storedSnapshots.last().guidelineProfile)

        // Desserialização completa toDomain() preserva temporalGuidance e camadas
        val roundTripped = interpRepo.storedSnapshots.last().toDomain(catalogProvider.rulesetSha256)
        assertNotNull(roundTripped.temporalGuidance)
        assertEquals(GuidelineProfile.BR_CONJUNTAS_2026, roundTripped.temporalGuidance!!.guidelineProfile)
        assertEquals("RULE-ABS-001", roundTripped.temporalGuidance!!.sourceRuleId)
        assertEquals(1, roundTripped.layer1Observed.normalizedExams.size)
    }

    @Test
    fun explicitFailureReturnedWithoutSwallowingException() = runTest {
        val coordinator = ClinicalEvaluationCoordinator(
            patientRepository = FakePatientRepository(null),
            examRepository = FakeExamRepository(emptyList()),
            interpretationRepository = FakeInterpretationRepository(),
            clinicalEngine = engine,
            ruleCatalogProvider = catalogProvider,
            clock = fixedClock,
        )
        val result = coordinator.evaluateAndPersistResult(referenceDate = refDate)
        assertTrue(result is ClinicalEvaluationResult.Failure)
        val failure = result as ClinicalEvaluationResult.Failure
        assertTrue(failure.reason.contains("PatientProfile not found"))
    }

    @Test
    fun d7_interferenceEntityMapperPreservesEventAndResolvedDates() {
        val event = PreAnalyticalInterferenceEvent(
            id = "ev-1",
            examId = "ex-1",
            type = InterferenceType.ACUTE_OR_RECENT_PROSTATITIS_LT_6W,
            eventDate = LocalDate.of(2026, 11, 1),
            resolvedDate = LocalDate.of(2026, 11, 15),
        )
        val entity = event.toEntity(examId = "ex-1", nowEpochMs = 1000L)
        val back = entity.toDomain()
        assertEquals(event.eventDate, back.eventDate)
        assertEquals(event.resolvedDate, back.resolvedDate)
    }

    private class FakePatientRepository(private val profile: PatientProfile?) : PatientRepository {
        override fun observePrimaryProfile(): Flow<PatientProfile?> = MutableStateFlow(profile)
        override suspend fun getPrimaryProfile(): PatientProfile? = profile
        override suspend fun saveProfile(profile: PatientProfile, displayName: String?) = Unit
        override suspend fun softDeleteProfile(patientId: String) = Unit
    }

    private class FakeExamRepository(private val exams: List<PsaExam>) : ExamRepository {
        override fun observePsaExams(patientId: String): Flow<List<PsaExam>> = MutableStateFlow(exams)
        override suspend fun getChronologicalPsaExams(patientId: String): List<PsaExam> = exams
        override suspend fun getPsaExamById(examId: String): PsaExam? = exams.firstOrNull { it.id == examId }
        override suspend fun savePsaExam(
            patientId: String,
            exam: PsaExam,
            notes: String?,
            labProtocolCode: String?,
        ): String = exam.id

        override suspend fun softDeletePsaExam(examId: String) = Unit
        override fun observeLaboratories(): Flow<List<LaboratoryEntity>> = MutableStateFlow(emptyList())
        override suspend fun saveLaboratory(laboratory: LaboratoryEntity) = Unit
        override fun observeMedications(patientId: String): Flow<List<MedicationRecord>> = MutableStateFlow(emptyList())
        override suspend fun getMedications(patientId: String): List<MedicationRecord> = emptyList()
        override suspend fun saveMedication(patientId: String, record: MedicationRecord, medicationName: String) = Unit
        override fun observeConditions(patientId: String): Flow<List<ClinicalCondition>> = MutableStateFlow(emptyList())
        override suspend fun getConditions(patientId: String): List<ClinicalCondition> = emptyList()
        override suspend fun saveCondition(patientId: String, condition: ClinicalCondition) = Unit
        override suspend fun getInterferenceEvents(patientId: String): List<PreAnalyticalInterferenceEvent> = emptyList()
        override fun observeComplementaryExams(patientId: String): Flow<List<ComplementaryExam>> = MutableStateFlow(emptyList())
        override suspend fun getComplementaryExams(patientId: String): List<ComplementaryExam> = emptyList()
        override suspend fun saveComplementaryExam(patientId: String, exam: ComplementaryExam) = Unit
    }

    private class FakeInterpretationRepository : InterpretationRepository {
        val storedSnapshots = mutableListOf<ClinicalInterpretationSnapshotEntity>()
        private val flow = MutableStateFlow<List<ClinicalInterpretationSnapshotEntity>>(emptyList())

        override fun observeLatestSnapshot(patientId: String): Flow<ClinicalInterpretationSnapshotEntity?> =
            flow.map { it.lastOrNull { s -> s.isLatestForTrigger } }

        override suspend fun getLatestSnapshot(patientId: String): ClinicalInterpretationSnapshotEntity? =
            storedSnapshots.lastOrNull { it.patientId == patientId && it.isLatestForTrigger }

        override fun observeSnapshotHistory(patientId: String): Flow<List<ClinicalInterpretationSnapshotEntity>> = flow

        override suspend fun ensureRuleCatalogSnapshot(catalogSnapshot: RuleCatalogSnapshotEntity) = Unit

        override suspend fun appendInterpretationSnapshot(snapshot: ClinicalInterpretationSnapshotEntity) {
            check(storedSnapshots.none { it.id == snapshot.id }) { "Duplicate snapshot id: ${snapshot.id}" }
            for (i in storedSnapshots.indices) {
                if (storedSnapshots[i].patientId == snapshot.patientId && storedSnapshots[i].isLatestForTrigger) {
                    storedSnapshots[i] = storedSnapshots[i].copy(isLatestForTrigger = false)
                }
            }
            storedSnapshots.add(snapshot)
            flow.value = storedSnapshots.toList()
        }
    }
}
