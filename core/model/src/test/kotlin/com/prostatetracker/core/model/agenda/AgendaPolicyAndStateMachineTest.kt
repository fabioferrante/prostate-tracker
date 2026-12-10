package com.prostatetracker.core.model.agenda

import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.TemporalWindowSpec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class AgendaPolicyAndStateMachineTest {

    private val idCounter = AtomicInteger(1)
    private fun nextId(): String = "id-${idCounter.getAndIncrement()}"
    private val today = LocalDate.of(2026, 12, 9)
    private val nowMs = 1_796_800_000_000L

    @Test
    fun stateMachineAllowsValidTransitionsAndRejectsAllTerminalExits() {
        assertTrue(AgendaStateMachine.canTransition(null, AgendaEventStatus.PENDING_REVIEW))
        assertTrue(AgendaStateMachine.canTransition(null, AgendaEventStatus.SCHEDULED))
        assertFalse(AgendaStateMachine.canTransition(null, AgendaEventStatus.COMPLETED))

        assertTrue(AgendaStateMachine.canTransition(AgendaEventStatus.PENDING_REVIEW, AgendaEventStatus.SCHEDULED))
        assertTrue(AgendaStateMachine.canTransition(AgendaEventStatus.PENDING_REVIEW, AgendaEventStatus.DECLINED))
        assertTrue(AgendaStateMachine.canTransition(AgendaEventStatus.SCHEDULED, AgendaEventStatus.SNOOZED))
        assertTrue(AgendaStateMachine.canTransition(AgendaEventStatus.SNOOZED, AgendaEventStatus.SNOOZED))
        assertTrue(AgendaStateMachine.canTransition(AgendaEventStatus.SNOOZED, AgendaEventStatus.SCHEDULED))

        val terminals = listOf(
            AgendaEventStatus.COMPLETED,
            AgendaEventStatus.DECLINED,
            AgendaEventStatus.CANCELLED,
            AgendaEventStatus.SUPERSEDED,
            AgendaEventStatus.BLOCKED,
        )
        for (terminal in terminals) {
            for (target in AgendaEventStatus.entries) {
                assertFalse(
                    AgendaStateMachine.canTransition(terminal, target),
                    "Terminal $terminal não pode transitar para $target",
                )
                assertThrows(IllegalStateException::class.java) {
                    AgendaStateMachine.requireTransition(terminal, target)
                }
            }
        }
    }

    @Test
    fun derivedStatesComputeExpiredReminderActiveAndNeedsGuidelineReview() {
        val scheduledPast = sampleEvent(
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.minusDays(1),
            guidelineProfile = GuidelineProfile.EAU_2026,
        )
        assertTrue(scheduledPast.isExpired(today, nowMs))
        assertTrue(scheduledPast.isReminderActive(globalNotificationsEnabled = true, hasScheduledWork = true))
        assertFalse(scheduledPast.isReminderActive(globalNotificationsEnabled = false, hasScheduledWork = true))
        assertTrue(scheduledPast.needsGuidelineReview(GuidelineProfile.BR_CONJUNTAS_2026))
        assertFalse(scheduledPast.needsGuidelineReview(GuidelineProfile.EAU_2026))
        assertFalse(
            scheduledPast.copy(guidelineReviewAcknowledgedAtEpochMs = nowMs)
                .needsGuidelineReview(GuidelineProfile.BR_CONJUNTAS_2026),
        )

        val snoozedNotYetElapsed = sampleEvent(
            status = AgendaEventStatus.SNOOZED,
            scheduledDate = today.minusDays(1),
            snoozedUntilEpochMs = nowMs + 60_000L,
        )
        assertFalse(snoozedNotYetElapsed.isExpired(today, nowMs))

        val snoozedElapsed = snoozedNotYetElapsed.copy(snoozedUntilEpochMs = nowMs - 1_000L)
        assertTrue(snoozedElapsed.isExpired(today, nowMs))

        val pendingExpired = sampleEvent(
            status = AgendaEventStatus.PENDING_REVIEW,
            scheduledDate = null,
            clinicalWindowMaxDate = today.minusDays(2),
        )
        assertTrue(pendingExpired.isExpired(today, nowMs))
    }

    @Test
    fun tb010ClinicalSuggestionsDisabledDoesNotCreatePendingReview() {
        val guidance = conditionalGuidance()
        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = guidance,
            existingEvents = emptyList(),
            clinicalSuggestionsEnabled = false,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertTrue(plan.createdEvents.isEmpty())
    }

    @Test
    fun tb011InformationalOnlyCreatesZeroPendingReviewAndSupersedesOldPending() {
        val oldPending = sampleEvent(
            id = "ev-old",
            status = AgendaEventStatus.PENDING_REVIEW,
            scheduledDate = null,
            guidelineProfile = GuidelineProfile.EAU_2026,
        )
        val guidance = TemporalFollowUpGuidance(
            priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
            kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
            window = null,
            blockReason = TemporalBlockReason.NO_NUMERIC_GUIDELINE_INTERVAL,
            sourceRuleId = "RULE-INT-BR-001",
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0",
            referenceIds = listOf("REF-BR-2026"),
            justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
            evaluationSnapshotId = "snap-2",
        )
        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = guidance,
            existingEvents = listOf(oldPending),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertTrue(plan.createdEvents.isEmpty())
        assertEquals(1, plan.updatedEvents.size)
        assertEquals(AgendaEventStatus.SUPERSEDED, plan.updatedEvents.first().status)
        assertEquals(AgendaStatusReason.SUPERSEDED_BY_GUIDELINE_CHANGE, plan.updatedEvents.first().statusChangeReason)
    }

    @Test
    fun tb012OpenEndedWindowsPreserveNullBoundsWithoutInventingDates() {
        val openMaxGuidance = conditionalGuidance(
            window = TemporalWindowSpec(
                minAmount = 6,
                maxAmount = null,
                unit = TemporalUnit.WEEKS,
                anchorType = TemporalAnchorType.INTERFERENCE_EVENT_DATE,
                anchorDate = today,
                earliestDate = today.plusWeeks(6),
                latestDate = null,
            ),
            priority = TemporalPriority.P2_CONFIRMATORY_REPEAT,
        )
        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = openMaxGuidance,
            existingEvents = emptyList(),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertEquals(1, plan.createdEvents.size)
        val created = plan.createdEvents.first()
        assertEquals(AgendaEventCategory.PSA_REPEAT_CONFIRMATORY, created.category)
        assertEquals(today.plusWeeks(6), created.clinicalWindowMinDate)
        assertNull(created.clinicalWindowMaxDate)
        assertEquals(6, created.clinicalWindowMinAmount)
        assertNull(created.clinicalWindowMaxAmount)
    }

    @Test
    fun tb014AndTb045InvalidPhysicalInputDoesNotBlockExistingScheduledEvents() {
        val existingScheduled = sampleEvent(
            id = "ev-sched",
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusDays(30),
        )
        val invalidGuidance = TemporalFollowUpGuidance(
            priority = TemporalPriority.P0_BLOCKED,
            kind = TemporalGuidanceKind.BLOCKED,
            window = null,
            blockReason = TemporalBlockReason.INVALID_PHYSICAL_INPUT,
            sourceRuleId = "RULE-PRE-005",
            guidelineProfile = GuidelineProfile.EAU_2026,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0",
            referenceIds = listOf("REF-PRE"),
            justificationKey = RuleMessageKey.PRE_INVALID_PHYSICAL_INPUT,
            evaluationSnapshotId = "snap-err",
        )
        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = invalidGuidance,
            existingEvents = listOf(existingScheduled),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertFalse(plan.hasChanges)
        assertTrue(plan.updatedEvents.isEmpty())
        assertTrue(plan.createdEvents.isEmpty())
    }

    @Test
    fun tb016OncologyBlockedAndP1BlockOnlyClinicalSuggestionsAndPreserveManualAndPhysicianEvents() {
        val clinicalP2 = sampleEvent(
            id = "ev-p2",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusDays(20),
            clinicalPriority = TemporalPriority.P2_CONFIRMATORY_REPEAT,
        )
        val clinicalP4 = sampleEvent(
            id = "ev-p4",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            status = AgendaEventStatus.PENDING_REVIEW,
            scheduledDate = null,
            clinicalPriority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
        )
        val manual = sampleEvent(
            id = "ev-manual",
            origin = AgendaEventOrigin.MANUAL_REMINDER,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusDays(15),
        )
        val physician = sampleEvent(
            id = "ev-phys",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusDays(10),
        )

        val oncologyGuidance = TemporalFollowUpGuidance(
            priority = TemporalPriority.P0_BLOCKED,
            kind = TemporalGuidanceKind.BLOCKED,
            window = null,
            blockReason = TemporalBlockReason.ONCOLOGY_BLOCKED,
            sourceRuleId = "RULE-GATE-001",
            guidelineProfile = GuidelineProfile.EAU_2026,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0",
            referenceIds = listOf("REF-GATE"),
            justificationKey = RuleMessageKey.GATE_ONCOLOGY_BLOCKED,
            evaluationSnapshotId = "snap-gate",
        )

        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = oncologyGuidance,
            existingEvents = listOf(clinicalP2, clinicalP4, manual, physician),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )

        assertEquals(setOf("ev-p2", "ev-p4"), plan.updatedEvents.map { it.id }.toSet())
        assertTrue(plan.updatedEvents.all { it.status == AgendaEventStatus.BLOCKED })
        assertEquals(setOf("ev-p2", "ev-p4"), plan.cancelledEventIds)
        assertTrue(plan.createdEvents.isEmpty())

        // P1_PRIORITY_MEDICAL_EVALUATION também bloqueia todos os CLINICAL_SUGGESTION ativos
        val p1Guidance = TemporalFollowUpGuidance(
            priority = TemporalPriority.P1_PRIORITY_MEDICAL_EVALUATION,
            kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
            window = null,
            blockReason = TemporalBlockReason.PRIORITY_MEDICAL_EVALUATION_REQUIRED,
            sourceRuleId = "RULE-RISK-003",
            guidelineProfile = GuidelineProfile.EAU_2026,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0",
            referenceIds = listOf("REF-RISK"),
            justificationKey = RuleMessageKey.RISK_SYMPTOMATIC_OR_SUSPICIOUS_DRE_EVAL,
            evaluationSnapshotId = "snap-p1",
        )
        val p1Plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = p1Guidance,
            existingEvents = listOf(clinicalP2, clinicalP4, manual, physician),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertEquals(setOf("ev-p2", "ev-p4"), p1Plan.updatedEvents.map { it.id }.toSet())
        assertTrue(p1Plan.updatedEvents.all { it.statusChangeReason == AgendaStatusReason.BLOCKED_PRIORITY_MEDICAL_EVALUATION })
    }

    @Test
    fun tb003AndTb020DeclinedFingerprintSuppressesDuplicateButNewScenarioCreatesSuggestion() {
        val guidance1 = conditionalGuidance(sourceRuleId = "RULE-EAU-LOW")
        val fp1 = AgendaPolicyEngine.computeSuggestionFingerprint(guidance1)
        val declined = sampleEvent(
            id = "ev-declined",
            status = AgendaEventStatus.DECLINED,
            scheduledDate = null,
            suggestionFingerprintSha256 = fp1,
        )

        val planSame = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = guidance1,
            existingEvents = listOf(declined),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertTrue(planSame.createdEvents.isEmpty())

        val guidance2 = conditionalGuidance(sourceRuleId = "RULE-EAU-REPEAT")
        val planDifferent = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = guidance2,
            existingEvents = listOf(declined),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertEquals(1, planDifferent.createdEvents.size)
        assertEquals(AgendaEventStatus.PENDING_REVIEW, planDifferent.createdEvents.first().status)
    }

    @Test
    fun tb019GuidelineChangeSupersedesPendingButDoesNotSilentlyAlterScheduled() {
        val oldPending = sampleEvent(
            id = "ev-pending",
            status = AgendaEventStatus.PENDING_REVIEW,
            scheduledDate = null,
            guidelineProfile = GuidelineProfile.AUA_SUO_2026,
            suggestionFingerprintSha256 = "old-fp",
        )
        val oldScheduled = sampleEvent(
            id = "ev-sched",
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusMonths(6),
            guidelineProfile = GuidelineProfile.AUA_SUO_2026,
            suggestionFingerprintSha256 = "old-sched-fp",
        )
        val newGuidance = conditionalGuidance(guidelineProfile = GuidelineProfile.EAU_2026)
        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = newGuidance,
            existingEvents = listOf(oldPending, oldScheduled),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertEquals(listOf("ev-pending"), plan.updatedEvents.map { it.id })
        assertEquals(AgendaEventStatus.SUPERSEDED, plan.updatedEvents.first().status)
        assertEquals(AgendaStatusReason.SUPERSEDED_BY_GUIDELINE_CHANGE, plan.updatedEvents.first().statusChangeReason)
        assertTrue(oldScheduled.needsGuidelineReview(GuidelineProfile.EAU_2026))
        assertEquals(1, plan.createdEvents.size)
    }

    @Test
    fun tb018ExamLinkEligibilityAndValidationRejectsRetroactiveAndDuplicateLinks() {
        val scheduledPsa = sampleEvent(
            id = "ev-psa",
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusDays(10),
            evaluationDate = LocalDate.of(2026, 11, 1),
        )
        val consultation = sampleEvent(
            id = "ev-uro",
            category = AgendaEventCategory.UROLOGY_CONSULTATION,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = today.plusDays(10),
            evaluationDate = LocalDate.of(2026, 11, 1),
        )
        val newExam = PsaExam(
            id = "exam-new",
            psaTotalOriginal = BigDecimal("2.4"),
            collectionDate = LocalDate.of(2026, 12, 9),
        )
        val retroactiveExam = PsaExam(
            id = "exam-old",
            psaTotalOriginal = BigDecimal("2.1"),
            collectionDate = LocalDate.of(2026, 11, 1),
        )

        val eligible = AgendaPolicyEngine.findEligibleScheduledPsaEventsForExamConfirmation(
            exam = newExam,
            existingEvents = listOf(scheduledPsa, consultation),
        )
        assertEquals(listOf("ev-psa"), eligible.map { it.id })

        // Exame retroativo rejeitado
        assertTrue(
            AgendaPolicyEngine.findEligibleScheduledPsaEventsForExamConfirmation(
                exam = retroactiveExam,
                existingEvents = listOf(scheduledPsa),
            ).isEmpty(),
        )
        assertTrue(
            AgendaPolicyEngine.validateExamLinkAssociation(
                event = scheduledPsa,
                exam = retroactiveExam,
                allEvents = listOf(scheduledPsa),
            ).isFailure,
        )

        // Exame já vinculado a outro evento rejeitado (sem duplicidade)
        val alreadyLinked = sampleEvent(
            id = "ev-completed",
            status = AgendaEventStatus.COMPLETED,
            linkedExamId = newExam.id,
        )
        assertTrue(
            AgendaPolicyEngine.validateExamLinkAssociation(
                event = scheduledPsa,
                exam = newExam,
                allEvents = listOf(scheduledPsa, alreadyLinked),
            ).isFailure,
        )
    }

    @Test
    fun windowEntirelyInPastDoesNotCreatePendingReview() {
        val pastGuidance = conditionalGuidance(
            window = TemporalWindowSpec(
                minAmount = 2,
                maxAmount = 4,
                unit = TemporalUnit.WEEKS,
                anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE,
                anchorDate = today.minusMonths(3),
                earliestDate = today.minusMonths(2),
                latestDate = today.minusDays(5),
            ),
        )
        val plan = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = pastGuidance,
            existingEvents = emptyList(),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertTrue(plan.createdEvents.isEmpty())
    }

    @Test
    fun auditMedio01CompletedOrCancelledSuggestionWithSameFingerprintDoesNotRecreatePendingReview() {
        val guidance = conditionalGuidance()
        val fp = AgendaPolicyEngine.computeSuggestionFingerprint(guidance)
        val completed = sampleEvent(
            id = "ev-completed",
            status = AgendaEventStatus.COMPLETED,
            suggestionFingerprintSha256 = fp,
        )
        val cancelled = sampleEvent(
            id = "ev-cancelled",
            status = AgendaEventStatus.CANCELLED,
            suggestionFingerprintSha256 = fp,
        )
        val planAfterCompleted = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = guidance,
            existingEvents = listOf(completed),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        val planAfterCancelled = AgendaPolicyEngine.reconcile(
            patientId = "p1",
            snapshotReferenceDate = today,
            guidance = guidance,
            existingEvents = listOf(cancelled),
            clinicalSuggestionsEnabled = true,
            today = today,
            nowEpochMs = nowMs,
            deviceId = "dev-1",
            newIdProvider = ::nextId,
        )
        assertTrue(planAfterCompleted.createdEvents.isEmpty())
        assertTrue(planAfterCancelled.createdEvents.isEmpty())
    }

    @Test
    fun auditBaixo02ValidateExamLinkRejectsNonPsaCategory() {
        val consultationEvent = sampleEvent(
            id = "ev-consult",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            category = AgendaEventCategory.UROLOGY_CONSULTATION,
            status = AgendaEventStatus.SCHEDULED,
            evaluationDate = null,
        )
        val exam = PsaExam(
            id = "ex-1",
            psaTotalOriginal = BigDecimal("1.50"),
            collectionDate = today,
        )
        val result = AgendaPolicyEngine.validateExamLinkAssociation(
            event = consultationEvent,
            exam = exam,
            allEvents = listOf(consultationEvent),
        )
        assertTrue(result.isFailure)
    }

    private fun conditionalGuidance(
        sourceRuleId: String = "RULE-EAU-001",
        guidelineProfile: GuidelineProfile = GuidelineProfile.EAU_2026,
        priority: TemporalPriority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
        window: TemporalWindowSpec = TemporalWindowSpec(
            minAmount = 2,
            maxAmount = 4,
            unit = TemporalUnit.YEARS,
            anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE,
            anchorDate = today,
            earliestDate = today.plusYears(2),
            latestDate = today.plusYears(4),
        ),
    ): TemporalFollowUpGuidance = TemporalFollowUpGuidance(
        priority = priority,
        kind = TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION,
        window = window,
        sourceRuleId = sourceRuleId,
        guidelineProfile = guidelineProfile,
        guidelineVersion = "2026",
        ruleCatalogVersion = "1.0.0",
        referenceIds = listOf("REF-EAU-2026"),
        justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
        evaluationSnapshotId = "snap-1",
    )

    private fun sampleEvent(
        id: String = "ev-1",
        origin: AgendaEventOrigin = AgendaEventOrigin.CLINICAL_SUGGESTION,
        category: AgendaEventCategory = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
        status: AgendaEventStatus = AgendaEventStatus.SCHEDULED,
        scheduledDate: LocalDate? = today.plusDays(30),
        snoozedUntilEpochMs: Long? = null,
        clinicalWindowMaxDate: LocalDate? = null,
        clinicalPriority: TemporalPriority? = TemporalPriority.P4_PERIODIC_PREVENTIVE,
        guidelineProfile: GuidelineProfile? = GuidelineProfile.EAU_2026,
        evaluationDate: LocalDate? = today.minusDays(10),
        suggestionFingerprintSha256: String? = "fp-1",
        linkedExamId: String? = null,
    ): AgendaEvent = AgendaEvent(
        id = id,
        patientId = "p1",
        origin = origin,
        category = category,
        status = status,
        clinicalPriority = clinicalPriority,
        clinicalWindowMaxDate = clinicalWindowMaxDate,
        scheduledDate = scheduledDate,
        snoozedUntilEpochMs = snoozedUntilEpochMs,
        guidelineProfile = guidelineProfile,
        evaluationDate = evaluationDate,
        suggestionFingerprintSha256 = suggestionFingerprintSha256,
        linkedExamId = linkedExamId,
        createdAtEpochMs = nowMs - 10_000L,
        updatedAtEpochMs = nowMs - 5_000L,
    )
}
