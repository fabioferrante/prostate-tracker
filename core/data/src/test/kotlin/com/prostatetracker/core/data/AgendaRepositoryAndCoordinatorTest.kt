package com.prostatetracker.core.data

import com.prostatetracker.core.clinicalengine.DefaultClinicalEngine
import com.prostatetracker.core.data.agenda.AgendaLifecycleCoordinator
import com.prostatetracker.core.data.agenda.DefaultAgendaRepository
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationCoordinator
import com.prostatetracker.core.data.repository.ExamRepository
import com.prostatetracker.core.data.repository.InterpretationRepository
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.database.DatabaseTransactionRunner
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.AgendaLocalDispatchEntity
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.RuleCatalogSnapshotEntity
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.ClinicalCondition
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PreAnalyticalInterferenceEvent
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.RiskTier
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.TemporalWindowSpec
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.security.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class AgendaRepositoryAndCoordinatorTest {

    private val fixedInstant = Instant.parse("2026-12-09T12:00:00Z")
    private val fixedClock = Clock.fixed(fixedInstant, ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 12, 9)
    private val testDeviceId = "11111111-1111-4111-8111-111111111111"

    private val passThroughTx = object : DatabaseTransactionRunner {
        override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
    }

    @Test
    fun tb001ToTb008AndTb018AndTb019EndToEndRepositoryAndLifecycleFlows() = runTest {
        val dao = InMemoryAgendaDao()
        val prefs = FakePreferencesRepository(AppPreferences(agendaClinicalSuggestionsEnabled = true))
        val repository = DefaultAgendaRepository(dao, passThroughTx, fixedClock)
        val coordinator = AgendaLifecycleCoordinator(dao, prefs, passThroughTx, fixedClock)

        // 1. Reconciliação cria PENDING_REVIEW para janela condicional
        val snapshot = sampleSnapshot(
            snapshotId = "snap-1",
            guidelineProfile = GuidelineProfile.EAU_2026,
            windowMin = today.plusDays(30),
            windowMax = today.plusDays(90),
        )
        val outcome = coordinator.reconcileWithSnapshot("p1", snapshot, deviceId = testDeviceId, today = today)
        assertEquals(1, outcome.createdEventIds.size)
        val suggestionId = outcome.createdEventIds.first()

        // TB-001: Aceitar sugestão dentro da janela preserva janela imutável e grava AuditEntry
        val accepted = repository.acceptSuggestion(suggestionId, scheduledDate = today.plusDays(45), deviceId = testDeviceId)
        assertEquals(AgendaEventStatus.SCHEDULED, accepted.status)
        assertEquals(today.plusDays(45), accepted.scheduledDate)
        assertEquals(today.plusDays(30), accepted.clinicalWindowMinDate)
        assertEquals(today.plusDays(90), accepted.clinicalWindowMaxDate)
        assertEquals(mapOf(testDeviceId to 2L), accepted.versionVector.entries)
        assertFalse(accepted.isScheduledOutsideClinicalWindow())
        assertEquals(2, repository.getAudit(suggestionId).size)

        // TB-002: Reagendar fora da janela é permitido e preserva janela original
        val outside = repository.rescheduleEvent(suggestionId, newScheduledDate = today.plusDays(120), deviceId = testDeviceId)
        assertTrue(outside.isScheduledOutsideClinicalWindow())
        assertEquals(today.plusDays(30), outside.clinicalWindowMinDate)
        assertEquals(today.plusDays(90), outside.clinicalWindowMaxDate)
        assertEquals(mapOf(testDeviceId to 3L), outside.versionVector.entries)

        // TB-008: Snooze (SCHEDULED -> SNOOZED -> SNOOZED -> SCHEDULED)
        val snoozed1 = repository.snoozeEvent(
            suggestionId,
            snoozedUntilEpochMs = fixedInstant.toEpochMilli() + 86_400_000L,
            deviceId = testDeviceId,
        )
        assertEquals(AgendaEventStatus.SNOOZED, snoozed1.status)
        val snoozed2 = repository.snoozeEvent(
            suggestionId,
            snoozedUntilEpochMs = fixedInstant.toEpochMilli() + 172_800_000L,
            deviceId = testDeviceId,
        )
        assertEquals(AgendaEventStatus.SNOOZED, snoozed2.status)
        val returned = repository.returnSnoozedToScheduled(suggestionId, deviceId = testDeviceId)
        assertEquals(AgendaEventStatus.SCHEDULED, returned.status)
        assertNull(returned.snoozedUntilEpochMs)

        // TB-019: Badge de diretriz + acknowledgeGuidelineReview
        assertTrue(returned.needsGuidelineReview(GuidelineProfile.BR_CONJUNTAS_2026))
        val acked = repository.acknowledgeGuidelineReview(suggestionId, deviceId = testDeviceId)
        assertNotNull(acked.guidelineReviewAcknowledgedAtEpochMs)
        assertFalse(acked.needsGuidelineReview(GuidelineProfile.BR_CONJUNTAS_2026))

        // TB-018 (D-B3 Opção B): Confirmação explícita de vínculo de exame PSA
        val newExam = PsaExam(
            id = "exam-new-1",
            psaTotalOriginal = BigDecimal("1.9"),
            collectionDate = today.plusDays(1),
        )
        val eligible = repository.findEligiblePsaEventsForExamConfirmation("p1", newExam)
        assertEquals(listOf(suggestionId), eligible.map { it.id })

        val completedByExam = repository.confirmExamLinkAndComplete(suggestionId, newExam, deviceId = testDeviceId)
        assertEquals(AgendaEventStatus.COMPLETED, completedByExam.status)
        assertEquals(AgendaCompletionOutcome.COMPLETED_EXAM_LINKED, completedByExam.completionOutcome)
        assertEquals(newExam.id, completedByExam.linkedExamId)
        assertEquals(mapOf(testDeviceId to 8L), completedByExam.versionVector.entries)

        // TB-004 & TB-005: Data médica e Lembrete manual (zero sourceRuleId)
        val physician = repository.createPhysicianDefinedDate(
            patientId = "p1",
            category = AgendaEventCategory.UROLOGY_CONSULTATION,
            scheduledDate = today.plusDays(20),
            title = "Retorno urologista",
            deviceId = testDeviceId,
        )
        assertEquals(AgendaEventOrigin.PHYSICIAN_DEFINED_DATE, physician.origin)
        assertNull(physician.sourceRuleId)
        assertEquals(mapOf(testDeviceId to 1L), physician.versionVector.entries)

        val manual = repository.createManualReminder(
            patientId = "p1",
            category = AgendaEventCategory.OTHER_PERSONAL,
            scheduledDate = today.plusDays(5),
            title = "Levar exames",
            deviceId = testDeviceId,
        )
        assertEquals(AgendaEventOrigin.MANUAL_REMINDER, manual.origin)
        assertNull(manual.sourceRuleId)

        // TB-006 & TB-007: Concluir manual e cancelar
        val completedManual = repository.completeManual(manual.id, deviceId = testDeviceId)
        assertEquals(AgendaEventStatus.COMPLETED, completedManual.status)
        assertEquals(AgendaCompletionOutcome.COMPLETED_MANUAL, completedManual.completionOutcome)
        assertEquals(mapOf(testDeviceId to 2L), completedManual.versionVector.entries)

        val cancelled = repository.cancelEvent(physician.id, deviceId = testDeviceId)
        assertEquals(AgendaEventStatus.CANCELLED, cancelled.status)

        // G1: Mutação causal rejeita estritamente deviceId vazio (fail-closed)
        var rejectedBlankDeviceId = false
        try {
            repository.createManualReminder(
                patientId = "p1",
                category = AgendaEventCategory.OTHER_PERSONAL,
                scheduledDate = today.plusDays(10),
                title = "Bloqueado sem identidade",
                deviceId = "",
            )
        } catch (_: IllegalArgumentException) {
            rejectedBlankDeviceId = true
        }
        assertTrue(rejectedBlankDeviceId)

        // Wipe limpa 100%
        repository.deleteAllAgendaData()
        assertTrue(repository.getEvents("p1").isEmpty())
    }

    @Test
    fun tb003DeclinedSuggestionIsNotRecreatedOnIdenticalReevaluation() = runTest {
        val dao = InMemoryAgendaDao()
        val prefs = FakePreferencesRepository(AppPreferences(agendaClinicalSuggestionsEnabled = true))
        val repository = DefaultAgendaRepository(dao, passThroughTx, fixedClock)
        val coordinator = AgendaLifecycleCoordinator(dao, prefs, passThroughTx, fixedClock)

        val snapshot = sampleSnapshot(
            snapshotId = "snap-1",
            guidelineProfile = GuidelineProfile.EAU_2026,
            windowMin = today.plusDays(30),
            windowMax = today.plusDays(90),
        )
        val first = coordinator.reconcileWithSnapshot("p1", snapshot, today = today)
        val id = first.createdEventIds.first()
        val declined = repository.declineSuggestion(id, deviceId = testDeviceId)
        assertEquals(AgendaEventStatus.DECLINED, declined.status)
        assertEquals(AgendaStatusReason.USER_DECLINED_SUGGESTION, declined.statusChangeReason)

        val second = coordinator.reconcileWithSnapshot("p1", snapshot, today = today)
        assertTrue(second.createdEventIds.isEmpty())
    }

    @Test
    fun medio03ClinicalEvaluationCoordinatorReturnsPersistedSnapshotIdOnDeduplication() = runTest {
        val profile = PatientProfile(
            id = "p-dedup",
            birthDate = LocalDate.of(1968, 5, 10),
            guidelineProfile = GuidelineProfile.EAU_2026,
        )
        val exam = PsaExam(
            id = "exam-1",
            psaTotalOriginal = BigDecimal("1.2"),
            collectionDate = LocalDate.of(2026, 12, 1),
        )
        val interpRepo = InMemoryInterpretationRepository()
        val coordinator = ClinicalEvaluationCoordinator(
            patientRepository = FakePatientRepository(profile),
            examRepository = FakeExamRepository(listOf(exam)),
            interpretationRepository = interpRepo,
            clinicalEngine = DefaultClinicalEngine(),
            ruleCatalogProvider = RuleCatalogProvider(),
            clock = fixedClock,
        )

        val first = coordinator.evaluateAndPersist(patientId = profile.id, referenceDate = today)
        val persistedId = interpRepo.getLatestSnapshot(profile.id)!!.id
        assertEquals(persistedId, first.snapshotId)
        assertEquals(persistedId, first.temporalGuidance?.evaluationSnapshotId)

        // Segunda chamada com mesmos inputs deduplica e DEVE retornar o mesmo snapshotId persistido
        val second = coordinator.evaluateAndPersist(patientId = profile.id, referenceDate = today)
        assertEquals(persistedId, second.snapshotId)
        assertEquals(persistedId, second.temporalGuidance?.evaluationSnapshotId)
        assertEquals(1, interpRepo.stored.size)
    }

    private fun sampleSnapshot(
        snapshotId: String,
        guidelineProfile: GuidelineProfile,
        windowMin: LocalDate,
        windowMax: LocalDate,
    ): ClinicalInterpretationSnapshot = ClinicalInterpretationSnapshot(
        snapshotId = snapshotId,
        generatedAtUtc = fixedInstant,
        referenceDate = today,
        engineContractVersion = "1.0",
        ruleCatalogVersion = "1.0.0",
        rulesetSha256 = "abc",
        guidelineProfile = guidelineProfile,
        engineStatus = EngineStatus.EVALUATED,
        snapshotIntegrityHash = "hash",
        layer1Observed = ObservedLayer(
            patientAgeYears = 58,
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
        temporalGuidance = TemporalFollowUpGuidance(
            priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
            kind = TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION,
            window = TemporalWindowSpec(
                minAmount = 2,
                maxAmount = 4,
                unit = TemporalUnit.YEARS,
                anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE,
                anchorDate = today,
                earliestDate = windowMin,
                latestDate = windowMax,
            ),
            sourceRuleId = "RULE-EAU-001",
            guidelineProfile = guidelineProfile,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0",
            referenceIds = listOf("REF-EAU"),
            justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
            evaluationSnapshotId = snapshotId,
        ),
    )

    private class InMemoryAgendaDao : AgendaDao {
        private val events = MutableStateFlow<Map<String, AgendaEventEntity>>(emptyMap())
        private val audits = MutableStateFlow<List<AgendaEventAuditEntity>>(emptyList())
        private val dispatches = mutableMapOf<String, AgendaLocalDispatchEntity>()

        override fun observeByPatient(patientId: String): Flow<List<AgendaEventEntity>> =
            events.map { map -> map.values.filter { it.patientId == patientId && it.deletedAt == null } }

        override suspend fun getByPatient(patientId: String): List<AgendaEventEntity> =
            events.value.values.filter { it.patientId == patientId && it.deletedAt == null }

        override suspend fun getAllScheduledOrSnoozed(): List<AgendaEventEntity> =
            events.value.values.filter { it.deletedAt == null && (it.status == "SCHEDULED" || it.status == "SNOOZED") }

        override suspend fun getById(eventId: String): AgendaEventEntity? = events.value[eventId]

        override suspend fun getAllIncludingDeletedByPatientForSync(patientId: String): List<AgendaEventEntity> =
            events.value.values.filter { it.patientId == patientId }

        override suspend fun getAllIncludingDeletedForSync(): List<AgendaEventEntity> =
            events.value.values.toList()

        override suspend fun upsertEvent(entity: AgendaEventEntity) {
            events.value = events.value + (entity.id to entity)
        }

        override suspend fun upsertEvents(entities: List<AgendaEventEntity>) {
            events.value = events.value + entities.associateBy { it.id }
        }

        override suspend fun appendAudit(entry: AgendaEventAuditEntity): Long {
            if (audits.value.none { it.id == entry.id }) {
                audits.value = audits.value + entry
                return 1L
            }
            return -1L
        }

        override suspend fun appendAudits(entries: List<AgendaEventAuditEntity>) {
            entries.forEach { appendAudit(it) }
        }

        override fun observeAuditByEvent(eventId: String): Flow<List<AgendaEventAuditEntity>> =
            audits.map { list -> list.filter { it.eventId == eventId } }

        override suspend fun getAuditByEvent(eventId: String): List<AgendaEventAuditEntity> =
            audits.value.filter { it.eventId == eventId }

        override suspend fun getAllAuditForSync(): List<AgendaEventAuditEntity> = audits.value

        override suspend fun getLocalDispatch(eventId: String): AgendaLocalDispatchEntity? = dispatches[eventId]

        override suspend fun upsertLocalDispatch(entity: AgendaLocalDispatchEntity) {
            dispatches[entity.eventId] = entity
        }

        override suspend fun deleteLocalDispatch(eventId: String) {
            dispatches.remove(eventId)
        }

        override suspend fun deleteAllLocalDispatches() {
            dispatches.clear()
        }

        override suspend fun deleteAllAuditEntries() {
            audits.value = emptyList()
        }

        override suspend fun deleteAllEvents() {
            events.value = emptyMap()
        }
    }

    private class FakePreferencesRepository(initial: AppPreferences) : PreferencesRepository {
        private val state = MutableStateFlow(initial)
        override val preferences: Flow<AppPreferences> = state
        override suspend fun currentPreferences(): AppPreferences = state.value
        override suspend fun setThemeMode(themeMode: ThemeMode) { state.value = state.value.copy(themeMode = themeMode) }
        override suspend fun setLanguageTag(languageTag: String) { state.value = state.value.copy(languageTag = languageTag) }
        override suspend fun setGuidelineProfile(guidelineProfile: String) { state.value = state.value.copy(guidelineProfile = guidelineProfile) }
        override suspend fun setBiometricEnabled(enabled: Boolean) { state.value = state.value.copy(biometricEnabled = enabled) }
        override suspend fun setLockTimeoutSeconds(seconds: Int) { state.value = state.value.copy(lockTimeoutSeconds = seconds) }
        override suspend fun setSyncConfiguration(syncEnabled: Boolean, googleAccountEmail: String?, lastSyncEpochMillis: Long?) = Unit
        override suspend fun setPersonalIndicator(enabled: Boolean, thresholdNgMl: String?) = Unit
        override suspend fun setAgendaClinicalSuggestionsEnabled(enabled: Boolean) {
            state.value = state.value.copy(agendaClinicalSuggestionsEnabled = enabled)
        }
        override suspend fun setAgendaNotificationsEnabled(enabled: Boolean) {
            state.value = state.value.copy(agendaNotificationsEnabled = enabled)
        }
        override suspend fun setAgendaLeadDays(leadDays: Int) {
            state.value = state.value.copy(agendaLeadDays = leadDays)
        }
        override suspend fun setAgendaNotificationTime(hour: Int, minute: Int) {
            state.value = state.value.copy(agendaNotificationHour = hour, agendaNotificationMinute = minute)
        }
        override suspend fun setAgendaStrictLockscreenPrivacy(strict: Boolean) {
            state.value = state.value.copy(agendaStrictLockscreenPrivacy = strict)
        }
        override suspend fun resetAgendaPreferences() {
            state.value = AppPreferences()
        }
        override suspend fun getOrCreateLocalDeviceId(): String =
            state.value.localInstallationDeviceId ?: "11111111-1111-4111-8111-111111111111"
        override suspend fun requireValidLocalDeviceId(): String =
            getOrCreateLocalDeviceId()
        override suspend fun recoverLocalDeviceIdExplicitly(): String =
            "22222222-2222-4222-8222-222222222222"
    }

    private class FakePatientRepository(private val profile: PatientProfile) : PatientRepository {
        override fun observePrimaryProfile(): Flow<PatientProfile?> = MutableStateFlow(profile)
        override suspend fun getPrimaryProfile(): PatientProfile = profile
        override suspend fun saveProfile(profile: PatientProfile, displayName: String?) = Unit
        override suspend fun softDeleteProfile(patientId: String) = Unit
    }

    private class FakeExamRepository(private val exams: List<PsaExam>) : ExamRepository {
        override fun observePsaExams(patientId: String): Flow<List<PsaExam>> = MutableStateFlow(exams)
        override suspend fun getChronologicalPsaExams(patientId: String): List<PsaExam> = exams
        override suspend fun getPsaExamById(examId: String): PsaExam? = exams.firstOrNull { it.id == examId }
        override suspend fun savePsaExam(patientId: String, exam: PsaExam, notes: String?, labProtocolCode: String?): String = exam.id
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

    private class InMemoryInterpretationRepository : InterpretationRepository {
        val stored = mutableListOf<ClinicalInterpretationSnapshotEntity>()
        override suspend fun ensureRuleCatalogSnapshot(entity: RuleCatalogSnapshotEntity) = Unit
        override suspend fun appendInterpretationSnapshot(entity: ClinicalInterpretationSnapshotEntity) {
            stored.add(entity)
        }
        override fun observeLatestSnapshot(patientId: String): Flow<ClinicalInterpretationSnapshotEntity?> =
            MutableStateFlow(stored.lastOrNull())
        override suspend fun getLatestSnapshot(patientId: String): ClinicalInterpretationSnapshotEntity? =
            stored.lastOrNull()
        override fun observeSnapshotHistory(patientId: String): Flow<List<ClinicalInterpretationSnapshotEntity>> =
            MutableStateFlow(stored.toList())
    }
}
