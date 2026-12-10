package com.prostatetracker.app

import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.app.flavor.DefaultDistributionCapabilities
import com.prostatetracker.app.state.ClinicalEvaluationStateReducer
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.state.PendingExamLinkConfirmation
import com.prostatetracker.core.data.coordinator.ClinicalEvaluationResult
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaPolicyEngine
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.security.LockState
import com.prostatetracker.core.security.SessionLockSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Valida regras críticas de estado do `MainViewModel` / `MainUiState` para o Bloco B.2:
 * - D-B3 Opção B: confirmação explícita pós-exame (nunca conclui automaticamente).
 * - M-01: falha clínica impede reconciliação automática.
 * - D-B4: deep link `EXTRA_OPEN_AGENDA` respeita estritamente `T03` (biometria).
 * - D-B5 / B2-INFO-02: defaults de preferências da Agenda após instalação ou `wipeAllLocalData`.
 */
class MainViewModelAgendaTest {

    private val personalDist = DefaultDistributionCapabilities(
        isClinicalInterpretationEnabled = true,
        flavorLabel = "Personal",
    )
    private val personalAgendaCaps = AgendaCapabilities(
        isClinicalSuggestionsEnabled = true,
        isManualAgendaEnabled = true,
    )
    private val sampleProfile = PatientProfile(
        id = "p1",
        birthDate = LocalDate.of(1965, 5, 10),
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
    )

    @Test
    fun `D-B4 deep link to Agenda is blocked while biometric lock T03 is active and released only after unlock`() {
        val lockedState = MainUiState(
            isLoading = false,
            preferencesLoaded = true,
            preferences = AppPreferences(biometricEnabled = true),
            lockSnapshot = SessionLockSnapshot(state = LockState.LOCKED),
            capabilities = personalDist,
            agendaCapabilities = personalAgendaCaps,
            profile = sampleProfile,
            oncologyGateAcknowledged = true,
            pendingOpenAgendaFromNotification = true,
        )
        assertTrue(lockedState.isBiometricLocked)
        assertFalse(lockedState.canConsumeAgendaDeepLink)

        val unlockedState = lockedState.copy(
            lockSnapshot = SessionLockSnapshot(state = LockState.UNLOCKED),
        )
        assertFalse(unlockedState.isBiometricLocked)
        assertTrue(unlockedState.canConsumeAgendaDeepLink)
    }

    @Test
    fun `D-B3 Option B identifies eligible scheduled PSA event without auto-completing it`() {
        val scheduledEvent = AgendaEvent(
            id = "ev-psa-1",
            patientId = "p1",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
            status = AgendaEventStatus.SCHEDULED,
            evaluationDate = LocalDate.of(2026, 1, 10),
            scheduledDate = LocalDate.of(2026, 7, 10),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
        val newExam = PsaExam(
            id = "exam-new-1",
            psaTotalOriginal = BigDecimal("2.10"),
            originalUnit = PsaUnit.NG_ML,
            collectionDate = LocalDate.of(2026, 7, 12),
        )

        val candidates = AgendaPolicyEngine.findEligibleScheduledPsaEventsForExamConfirmation(
            exam = newExam,
            existingEvents = listOf(scheduledEvent),
        )
        assertEquals(1, candidates.size)
        assertEquals(AgendaEventStatus.SCHEDULED, candidates.single().status)

        val stateWithDialog = MainUiState(
            isLoading = false,
            capabilities = personalDist,
            agendaCapabilities = personalAgendaCaps,
            profile = sampleProfile,
            pendingExamLinkConfirmation = PendingExamLinkConfirmation(
                exam = newExam,
                candidateEvents = candidates,
            ),
        )
        assertNotNull(stateWithDialog.pendingExamLinkConfirmation)
        assertEquals("ev-psa-1", stateWithDialog.pendingExamLinkConfirmation!!.candidateEvents.single().id)
    }

    @Test
    fun `M-01 clinical evaluation failure sets error and blocks reconciliation eligibility`() {
        val initial = MainUiState(
            isLoading = false,
            capabilities = personalDist,
            agendaCapabilities = personalAgendaCaps,
            profile = sampleProfile,
        )
        val failed = ClinicalEvaluationStateReducer.onEvaluationFinished(
            current = initial,
            result = ClinicalEvaluationResult.Failure("Snapshot computation failed"),
        )
        assertNull(failed.latestSnapshot)
        assertNotNull(failed.clinicalEvaluationError)
        assertFalse(failed.isClinicalInterpretationAvailable)
    }

    @Test
    fun `D-B5 and B2-INFO-02 default Agenda preferences disable notifications and enable passive clinical suggestions`() {
        val defaults = AppPreferences()
        assertFalse(defaults.agendaNotificationsEnabled)
        assertTrue(defaults.agendaClinicalSuggestionsEnabled)
        assertEquals(7, defaults.agendaLeadDays)
        assertEquals(9, defaults.agendaNotificationHour)
        assertEquals(0, defaults.agendaNotificationMinute)
        assertTrue(defaults.agendaStrictLockscreenPrivacy)
    }

    @Test
    fun `agendaBadgeCount counts pending review in personal and overdue events across flavors`() {
        val today = LocalDate.of(2027, 3, 1)
        val nowMs = 1_800_000_000_000L
        val pendingSuggestion = AgendaEvent(
            id = "p-1",
            patientId = "p1",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
            status = AgendaEventStatus.PENDING_REVIEW,
            clinicalWindowMaxDate = LocalDate.of(2027, 6, 1),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
        val overdueManual = AgendaEvent(
            id = "m-1",
            patientId = "p1",
            origin = AgendaEventOrigin.MANUAL_REMINDER,
            category = AgendaEventCategory.OTHER_PERSONAL,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 2, 10),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )

        val personalState = MainUiState(
            isLoading = false,
            capabilities = personalDist,
            agendaCapabilities = personalAgendaCaps,
            profile = sampleProfile,
            agendaEvents = listOf(pendingSuggestion, overdueManual),
        )
        assertEquals(2, personalState.agendaBadgeCount(today = today, nowEpochMs = nowMs))

        val oncologyState = personalState.copy(
            profile = sampleProfile.copy(hasPriorProstateCancerDiagnosis = true),
        )
        assertEquals(1, oncologyState.agendaBadgeCount(today = today, nowEpochMs = nowMs))
    }
}
