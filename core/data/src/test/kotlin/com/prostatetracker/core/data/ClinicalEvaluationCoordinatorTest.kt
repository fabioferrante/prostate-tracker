package com.prostatetracker.core.data

import com.prostatetracker.core.clinicalengine.DefaultClinicalEngine
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationCoordinator
import com.prostatetracker.core.data.repository.DefaultExamRepository
import com.prostatetracker.core.data.repository.DefaultInterpretationRepository
import com.prostatetracker.core.data.repository.DefaultPatientRepository
import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.database.dao.ClinicalConditionDao
import com.prostatetracker.core.database.dao.ClinicalInterpretationSnapshotDao
import com.prostatetracker.core.database.dao.ComplementaryExamDao
import com.prostatetracker.core.database.dao.LaboratoryDao
import com.prostatetracker.core.database.dao.MedicationRecordDao
import com.prostatetracker.core.database.dao.PatientProfileDao
import com.prostatetracker.core.database.dao.PreAnalyticalInterferenceDao
import com.prostatetracker.core.database.dao.PsaExamDao
import com.prostatetracker.core.database.dao.RuleCatalogSnapshotDao
import com.prostatetracker.core.database.entity.ClinicalConditionEntity
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.database.entity.ComplementaryExamEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.MedicationRecordEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PreAnalyticalInterferenceEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.database.entity.RuleCatalogSnapshotEntity
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Testes unitários do `ClinicalEvaluationCoordinator` com `DefaultClinicalEngine` real:
 * - Avaliação clínica determinística + persistência append-only (`RuleCatalogSnapshotEntity` e
 *   `ClinicalInterpretationSnapshotEntity`).
 * - Bloqueio oncológico absoluto (`ONCOLOGY_BLOCKED` / `RULE-GATE-001`).
 */
class ClinicalEvaluationCoordinatorTest {

    private val fixedInstant = Instant.parse("2026-12-05T12:00:00Z")
    private val fixedClock = Clock.fixed(fixedInstant, ZoneOffset.UTC)
    private val referenceDate = LocalDate.of(2026, 12, 5)

    @Test
    fun `evaluateAndPersist runs engine and appends immutable snapshots without mutating history`() = runTest {
        val harness = createHarness()
        val patientId = UuidV7Generator.generate(1_796_000_000_000L)

        harness.patientRepo.saveProfile(
            PatientProfile(
                id = patientId,
                birthDate = LocalDate.of(1967, 1, 22),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            ),
            displayName = "Paciente Teste",
        )

        val exam1Id = harness.examRepo.savePsaExam(
            patientId = patientId,
            exam = PsaExam(
                id = UuidV7Generator.generate(1_796_000_001_000L),
                psaTotalOriginal = BigDecimal("3.90"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 10, 1),
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )

        // 1ª avaliação (elevação inicial -> RULE-ABS-001)
        val firstSnapshot = harness.coordinator.evaluateAndPersist(
            patientId = patientId,
            triggerExamId = exam1Id,
            referenceDate = referenceDate,
        )
        assertEquals(EngineStatus.EVALUATED, firstSnapshot.engineStatus)
        assertTrue("RULE-ABS-001" in firstSnapshot.triggeredRuleIds)

        // Catálogo inserido uma única vez (append-only)
        assertEquals(1, harness.ruleCatalogDao.getAll().size)
        val historyAfterFirst = harness.interpretationRepo.observeSnapshotHistory(patientId).first()
        assertEquals(1, historyAfterFirst.size)
        assertTrue(historyAfterFirst.first().isLatestForTrigger)
        assertEquals(firstSnapshot.snapshotIntegrityHash, historyAfterFirst.first().snapshotHashSha256)

        // 2º exame 45 dias depois -> elevação persistente confirmada (RULE-ABS-002)
        val exam2Id = harness.examRepo.savePsaExam(
            patientId = patientId,
            exam = PsaExam(
                id = UuidV7Generator.generate(1_796_000_002_000L),
                psaTotalOriginal = BigDecimal("4.20"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 11, 15),
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )

        val secondSnapshot = harness.coordinator.evaluateAndPersist(
            patientId = patientId,
            triggerExamId = exam2Id,
            referenceDate = referenceDate,
        )
        assertEquals(EngineStatus.EVALUATED, secondSnapshot.engineStatus)
        assertTrue("RULE-ABS-002" in secondSnapshot.triggeredRuleIds)

        // Catálogo continua com 1 registro (insertIfAbsent), histórico tem 2 snapshots imutáveis
        assertEquals(1, harness.ruleCatalogDao.getAll().size)
        val historyAfterSecond = harness.interpretationRepo.observeSnapshotHistory(patientId).first()
        assertEquals(2, historyAfterSecond.size)
        assertEquals(1, historyAfterSecond.count { it.isLatestForTrigger })
        val latestEntity = harness.interpretationRepo.getLatestSnapshot(patientId)
        assertNotNull(latestEntity)
        assertEquals(secondSnapshot.snapshotIntegrityHash, latestEntity!!.snapshotHashSha256)
        assertEquals(exam2Id, latestEntity.triggerExamId)

        // 1º snapshot permanece preservado intacto com isLatestForTrigger == false
        val preservedFirst = historyAfterSecond.first { it.triggerExamId == exam1Id }
        assertFalse(preservedFirst.isLatestForTrigger)
        assertEquals(firstSnapshot.snapshotIntegrityHash, preservedFirst.snapshotHashSha256)
    }

    @Test
    fun `evaluateAndPersist enforces ONCOLOGY_BLOCKED when any of the 5 oncology flags is true`() = runTest {
        val harness = createHarness()
        val patientId = UuidV7Generator.generate(1_796_000_010_000L)

        harness.patientRepo.saveProfile(
            PatientProfile(
                id = patientId,
                birthDate = LocalDate.of(1964, 6, 10),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                hasPriorRadicalProstatectomy = true,
            ),
        )

        val examId = harness.examRepo.savePsaExam(
            patientId = patientId,
            exam = PsaExam(
                id = UuidV7Generator.generate(1_796_000_011_000L),
                psaTotalOriginal = BigDecimal("0.40"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 11, 20),
            ),
        )

        val snapshot = harness.coordinator.evaluateAndPersist(
            patientId = patientId,
            triggerExamId = examId,
            referenceDate = referenceDate,
        )

        assertEquals(EngineStatus.ONCOLOGY_BLOCKED, snapshot.engineStatus)
        assertTrue("RULE-GATE-001" in snapshot.triggeredRuleIds)
        assertTrue(snapshot.layer3Interpretations.none { it.ruleId.startsWith("RULE-ABS-") })

        val persisted = harness.interpretationRepo.getLatestSnapshot(patientId)
        assertNotNull(persisted)
        assertEquals(EngineStatus.ONCOLOGY_BLOCKED, persisted!!.engineStatus)
    }

    @Test
    fun `evaluateAndPersist is idempotent and does not insert duplicate snapshot when inputs are unchanged`() = runTest {
        val harness = createHarness()
        val patientId = UuidV7Generator.generate(1_796_000_020_000L)

        harness.patientRepo.saveProfile(
            PatientProfile(
                id = patientId,
                birthDate = LocalDate.of(1966, 4, 15),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            ),
        )

        val examId = harness.examRepo.savePsaExam(
            patientId = patientId,
            exam = PsaExam(
                id = UuidV7Generator.generate(1_796_000_021_000L),
                psaTotalOriginal = BigDecimal("2.40"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 11, 1),
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )

        val first = harness.coordinator.evaluateAndPersist(
            patientId = patientId,
            triggerExamId = examId,
            referenceDate = referenceDate,
        )
        val second = harness.coordinator.evaluateAndPersist(
            patientId = patientId,
            triggerExamId = examId,
            referenceDate = referenceDate,
        )

        val history = harness.interpretationRepo.observeSnapshotHistory(patientId).first()
        assertEquals(1, history.size, "Recálculo com os mesmos dados não deve duplicar snapshot")
        assertEquals(first.engineStatus, second.engineStatus)
        assertEquals(first.triggeredRuleIds, second.triggeredRuleIds)
        assertEquals(first.snapshotIntegrityHash, history.first().snapshotHashSha256)
    }

    // =========================================================================
    // Test Harness com DAOs In-Memory determinísticos
    // =========================================================================

    private data class Harness(
        val patientRepo: DefaultPatientRepository,
        val examRepo: DefaultExamRepository,
        val interpretationRepo: DefaultInterpretationRepository,
        val ruleCatalogDao: InMemoryRuleCatalogSnapshotDao,
        val coordinator: ClinicalEvaluationCoordinator,
    )

    private fun createHarness(): Harness {
        val patientDao = InMemoryPatientProfileDao()
        val labDao = InMemoryLaboratoryDao()
        val psaDao = InMemoryPsaExamDao()
        val medDao = InMemoryMedicationRecordDao()
        val condDao = InMemoryClinicalConditionDao()
        val intDao = InMemoryPreAnalyticalInterferenceDao(psaDao)
        val compDao = InMemoryComplementaryExamDao()
        val catalogDao = InMemoryRuleCatalogSnapshotDao()
        val interpDao = InMemoryClinicalInterpretationSnapshotDao()

        val patientRepo = DefaultPatientRepository(patientDao)
        val examRepo = DefaultExamRepository(psaDao, labDao, intDao, medDao, condDao, compDao)
        val interpRepo = DefaultInterpretationRepository(catalogDao, interpDao)
        val catalogProvider = RuleCatalogProvider()
        val engine = DefaultClinicalEngine(catalogProvider = catalogProvider, clock = fixedClock)
        val coordinator = ClinicalEvaluationCoordinator(
            patientRepository = patientRepo,
            examRepository = examRepo,
            interpretationRepository = interpRepo,
            clinicalEngine = engine,
            ruleCatalogProvider = catalogProvider,
            clock = fixedClock,
        )
        return Harness(patientRepo, examRepo, interpRepo, catalogDao, coordinator)
    }

    private class InMemoryPatientProfileDao : PatientProfileDao {
        private val items = MutableStateFlow<Map<String, PatientProfileEntity>>(emptyMap())

        override fun observePrimaryProfile(): Flow<PatientProfileEntity?> =
            items.map { map -> map.values.filter { it.deletedAt == null }.minByOrNull { it.createdAt } }

        override suspend fun getPrimaryProfile(): PatientProfileEntity? =
            items.value.values.filter { it.deletedAt == null }.minByOrNull { it.createdAt }

        override suspend fun getById(id: String): PatientProfileEntity? =
            items.value[id]?.takeIf { it.deletedAt == null }

        override suspend fun upsert(entity: PatientProfileEntity) {
            items.value = items.value + (entity.id to entity)
        }

        override suspend fun softDelete(id: String, deletedAt: Long) {
            items.value[id]?.let { existing ->
                items.value = items.value + (id to existing.copy(deletedAt = deletedAt, updatedAt = deletedAt))
            }
        }
    }

    private class InMemoryLaboratoryDao : LaboratoryDao {
        private val items = MutableStateFlow<Map<String, LaboratoryEntity>>(emptyMap())

        override fun observeAll(): Flow<List<LaboratoryEntity>> =
            items.map { map -> map.values.filter { it.deletedAt == null }.sortedBy { it.name } }

        override suspend fun getAll(): List<LaboratoryEntity> =
            items.value.values.filter { it.deletedAt == null }.sortedBy { it.name }

        override suspend fun getById(id: String): LaboratoryEntity? =
            items.value[id]?.takeIf { it.deletedAt == null }

        override suspend fun findByNormalizedName(normalizedName: String): LaboratoryEntity? =
            items.value.values.firstOrNull { it.normalizedName == normalizedName && it.deletedAt == null }

        override suspend fun upsert(entity: LaboratoryEntity) {
            items.value = items.value + (entity.id to entity)
        }

        override suspend fun softDelete(id: String, deletedAt: Long) {
            items.value[id]?.let { items.value = items.value + (id to it.copy(deletedAt = deletedAt)) }
        }
    }

    private class InMemoryPsaExamDao : PsaExamDao {
        val items = MutableStateFlow<Map<String, PsaExamEntity>>(emptyMap())

        override fun observeByPatient(patientId: String): Flow<List<PsaExamEntity>> =
            items.map { map ->
                map.values.filter { it.patientId == patientId && it.deletedAt == null }
                    .sortedWith(compareByDescending<PsaExamEntity> { it.collectionDate }.thenByDescending { it.createdAt })
            }

        override suspend fun getChronologicalByPatient(patientId: String): List<PsaExamEntity> =
            items.value.values.filter { it.patientId == patientId && it.deletedAt == null }
                .sortedWith(compareBy<PsaExamEntity> { it.collectionDate }.thenBy { it.createdAt })

        override suspend fun getById(examId: String): PsaExamEntity? =
            items.value[examId]?.takeIf { it.deletedAt == null }

        override fun observeById(examId: String): Flow<PsaExamEntity?> =
            items.map { it[examId]?.takeIf { e -> e.deletedAt == null } }

        override suspend fun upsert(entity: PsaExamEntity) {
            items.value = items.value + (entity.id to entity)
        }

        override suspend fun softDelete(examId: String, deletedAt: Long) {
            items.value[examId]?.let { items.value = items.value + (examId to it.copy(deletedAt = deletedAt)) }
        }
    }

    private class InMemoryMedicationRecordDao : MedicationRecordDao {
        private val items = MutableStateFlow<Map<String, MedicationRecordEntity>>(emptyMap())

        override fun observeByPatient(patientId: String): Flow<List<MedicationRecordEntity>> =
            items.map { map -> map.values.filter { it.patientId == patientId && it.deletedAt == null } }

        override suspend fun getByPatient(patientId: String): List<MedicationRecordEntity> =
            items.value.values.filter { it.patientId == patientId && it.deletedAt == null }

        override suspend fun upsert(entity: MedicationRecordEntity) {
            items.value = items.value + (entity.id to entity)
        }

        override suspend fun softDelete(id: String, deletedAt: Long) {
            items.value[id]?.let { items.value = items.value + (id to it.copy(deletedAt = deletedAt)) }
        }
    }

    private class InMemoryClinicalConditionDao : ClinicalConditionDao {
        private val items = MutableStateFlow<Map<String, ClinicalConditionEntity>>(emptyMap())

        override fun observeByPatient(patientId: String): Flow<List<ClinicalConditionEntity>> =
            items.map { map -> map.values.filter { it.patientId == patientId && it.deletedAt == null } }

        override suspend fun getByPatient(patientId: String): List<ClinicalConditionEntity> =
            items.value.values.filter { it.patientId == patientId && it.deletedAt == null }

        override suspend fun upsert(entity: ClinicalConditionEntity) {
            items.value = items.value + (entity.id to entity)
        }

        override suspend fun softDelete(id: String, deletedAt: Long) {
            items.value[id]?.let { items.value = items.value + (id to it.copy(deletedAt = deletedAt)) }
        }
    }

    private class InMemoryPreAnalyticalInterferenceDao(
        private val psaDao: InMemoryPsaExamDao,
    ) : PreAnalyticalInterferenceDao {
        private val items = MutableStateFlow<Map<String, PreAnalyticalInterferenceEntity>>(emptyMap())

        override suspend fun getByExam(examId: String): List<PreAnalyticalInterferenceEntity> =
            items.value.values.filter { it.examId == examId && it.deletedAt == null }

        override suspend fun getByPatient(patientId: String): List<PreAnalyticalInterferenceEntity> {
            val activeExamIds = psaDao.items.value.values
                .filter { it.patientId == patientId && it.deletedAt == null }
                .map { it.id }
                .toSet()
            return items.value.values.filter { it.examId in activeExamIds && it.deletedAt == null }
        }

        override fun observeByExam(examId: String): Flow<List<PreAnalyticalInterferenceEntity>> =
            items.map { map -> map.values.filter { it.examId == examId && it.deletedAt == null } }

        override suspend fun upsertAll(entities: List<PreAnalyticalInterferenceEntity>) {
            items.value = items.value + entities.associateBy { it.id }
        }

        override suspend fun softDeleteByExam(examId: String, deletedAt: Long) {
            items.value = items.value.mapValues { (_, entity) ->
                if (entity.examId == examId && entity.deletedAt == null) entity.copy(deletedAt = deletedAt) else entity
            }
        }
    }

    private class InMemoryComplementaryExamDao : ComplementaryExamDao {
        private val items = MutableStateFlow<Map<String, ComplementaryExamEntity>>(emptyMap())

        override fun observeByPatient(patientId: String): Flow<List<ComplementaryExamEntity>> =
            items.map { map -> map.values.filter { it.patientId == patientId && it.deletedAt == null } }

        override suspend fun getByPatient(patientId: String): List<ComplementaryExamEntity> =
            items.value.values.filter { it.patientId == patientId && it.deletedAt == null }

        override suspend fun upsert(entity: ComplementaryExamEntity) {
            items.value = items.value + (entity.id to entity)
        }

        override suspend fun softDelete(id: String, deletedAt: Long) {
            items.value[id]?.let { items.value = items.value + (id to it.copy(deletedAt = deletedAt)) }
        }
    }

    private class InMemoryRuleCatalogSnapshotDao : RuleCatalogSnapshotDao {
        private val items = LinkedHashMap<String, RuleCatalogSnapshotEntity>()

        override suspend fun insertIfAbsent(entity: RuleCatalogSnapshotEntity): Long {
            if (items.containsKey(entity.catalogVersionId)) return -1L
            items[entity.catalogVersionId] = entity
            return 1L
        }

        override suspend fun getByVersion(catalogVersionId: String): RuleCatalogSnapshotEntity? =
            items[catalogVersionId]

        override suspend fun getAll(): List<RuleCatalogSnapshotEntity> = items.values.toList()
    }

    private class InMemoryClinicalInterpretationSnapshotDao : ClinicalInterpretationSnapshotDao {
        private val items = MutableStateFlow<List<ClinicalInterpretationSnapshotEntity>>(emptyList())

        override suspend fun insert(entity: ClinicalInterpretationSnapshotEntity) {
            check(items.value.none { it.id == entity.id }) { "Duplicate snapshot id" }
            items.value = items.value + entity
        }

        override suspend fun clearLatestFlagForPatient(patientId: String) {
            items.value = items.value.map {
                if (it.patientId == patientId && it.isLatestForTrigger) it.copy(isLatestForTrigger = false) else it
            }
        }

        override fun observeLatestForPatient(patientId: String): Flow<ClinicalInterpretationSnapshotEntity?> =
            items.map { list ->
                list.filter { it.patientId == patientId && it.isLatestForTrigger }
                    .maxByOrNull { it.evaluatedAt }
            }

        override suspend fun getLatestForPatient(patientId: String): ClinicalInterpretationSnapshotEntity? =
            items.value.filter { it.patientId == patientId && it.isLatestForTrigger }
                .maxByOrNull { it.evaluatedAt }

        override fun observeHistoryForPatient(patientId: String): Flow<List<ClinicalInterpretationSnapshotEntity>> =
            items.map { list -> list.filter { it.patientId == patientId }.sortedByDescending { it.evaluatedAt } }

        override suspend fun findByInputDigest(
            patientId: String,
            inputDigestSha256: String,
        ): ClinicalInterpretationSnapshotEntity? =
            items.value.filter { it.patientId == patientId && it.inputDigestSha256 == inputDigestSha256 }
                .maxByOrNull { it.evaluatedAt }
    }
}
