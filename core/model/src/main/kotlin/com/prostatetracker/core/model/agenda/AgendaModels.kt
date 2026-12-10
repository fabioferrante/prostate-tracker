package com.prostatetracker.core.model.agenda

import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import java.time.LocalDate

/**
 * Origem explícita de um evento na Agenda (`02-modelo-de-dominio-e-maquina-de-estados.md` §1.1).
 */
enum class AgendaEventOrigin {
    CLINICAL_SUGGESTION,
    PHYSICIAN_DEFINED_DATE,
    MANUAL_REMINDER,
}

/**
 * Categoria operacional do acompanhamento na Agenda (§1.2).
 */
enum class AgendaEventCategory {
    PSA_REPEAT_CONFIRMATORY,
    PSA_ROUTINE_FOLLOW_UP,
    UROLOGY_CONSULTATION,
    LAB_RESULT_CHECK,
    OTHER_PERSONAL,
}

/**
 * Os 8 estados persistidos oficiais da Agenda (§2).
 * Estados derivados (`EXPIRED`, `REMINDER_ACTIVE`) nunca são persistidos.
 */
enum class AgendaEventStatus {
    PENDING_REVIEW,
    SCHEDULED,
    SNOOZED,
    COMPLETED,
    DECLINED,
    CANCELLED,
    SUPERSEDED,
    BLOCKED,
    ;

    val isTerminal: Boolean
        get() = this == COMPLETED ||
            this == DECLINED ||
            this == CANCELLED ||
            this == SUPERSEDED ||
            this == BLOCKED

    val isActive: Boolean
        get() = this == PENDING_REVIEW ||
            this == SCHEDULED ||
            this == SNOOZED
}

/**
 * Subtipo semântico de conclusão de um evento `COMPLETED`.
 */
enum class AgendaCompletionOutcome {
    COMPLETED_EXAM_LINKED,
    COMPLETED_MANUAL,
    PERFORMED_OUTSIDE_APP,
}

/**
 * Motivo auditável de criação ou transição de estado na Agenda.
 */
enum class AgendaStatusReason {
    CREATED_FROM_GUIDANCE,
    CREATED_BY_USER,
    USER_ACCEPTED_SUGGESTION,
    USER_DECLINED_SUGGESTION,
    USER_SNOOZED,
    USER_RESCHEDULED,
    USER_COMPLETED_MANUAL,
    USER_CONFIRMED_EXAM_LINK,
    USER_CANCELLED,
    SUPERSEDED_BY_NEW_EVALUATION,
    SUPERSEDED_BY_GUIDELINE_CHANGE,
    DUPLICATE_FINGERPRINT_MERGED,
    BLOCKED_ONCOLOGY_GATE,
    BLOCKED_PRIORITY_MEDICAL_EVALUATION,
    SNOOZE_ELAPSED_RETURN_SCHEDULED,
    USER_ACKNOWLEDGED_GUIDELINE_REVIEW,
    SYNC_CONFLICT_DETECTED,
    SYNC_CONFLICT_RESOLVED_BY_USER,
}

/**
 * Ator responsável por uma transição registrada em `AgendaEventAuditEntry`.
 */
enum class AgendaTransitionActor {
    USER,
    CLINICAL_EVALUATION,
    ONCOLOGY_GATE,
    SYSTEM_CLOCK,
    SYNC_MERGE,
}

/**
 * Modelo de domínio puro (JVM-only) de um evento da Agenda (`02` §1.3).
 * `toString()` é redactado para impedir exposição acidental de PHI/notas em logs.
 */
data class AgendaEvent(
    val id: String,
    val patientId: String,
    val origin: AgendaEventOrigin,
    val category: AgendaEventCategory,
    val status: AgendaEventStatus,
    val clinicalPriority: TemporalPriority? = null,
    val clinicalWindowMinDate: LocalDate? = null,
    val clinicalWindowMaxDate: LocalDate? = null,
    val clinicalWindowMinAmount: Int? = null,
    val clinicalWindowMaxAmount: Int? = null,
    val clinicalWindowUnit: TemporalUnit? = null,
    val clinicalAnchorType: TemporalAnchorType? = null,
    val clinicalAnchorDate: LocalDate? = null,
    val scheduledDate: LocalDate? = null,
    val snoozedUntilEpochMs: Long? = null,
    val completedAtEpochMs: Long? = null,
    val completionOutcome: AgendaCompletionOutcome? = null,
    val sourceRuleId: String? = null,
    val guidelineProfile: GuidelineProfile? = null,
    val guidelineVersion: String? = null,
    val ruleCatalogVersion: String? = null,
    val evaluationSnapshotId: String? = null,
    val evaluationDate: LocalDate? = null,
    val justificationKey: RuleMessageKey? = null,
    val conditionsSummary: List<String> = emptyList(),
    val referenceIds: List<String> = emptyList(),
    val suggestionFingerprintSha256: String? = null,
    val guidelineReviewAcknowledgedAtEpochMs: Long? = null,
    val title: String? = null,
    val notes: String? = null,
    val linkedExamId: String? = null,
    val supersededBySnapshotId: String? = null,
    val supersededByEventId: String? = null,
    val statusChangeReason: AgendaStatusReason? = null,
    val notificationEnabled: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
    val versionVector: VersionVector = VersionVector.EMPTY,
) {
    /**
     * Estado derivado `EXPIRED` (§2) — nunca persistido no banco.
     */
    fun isExpired(today: LocalDate, nowEpochMs: Long): Boolean {
        if (deletedAtEpochMs != null) return false
        return when (status) {
            AgendaEventStatus.SCHEDULED ->
                scheduledDate != null && scheduledDate.isBefore(today)

            AgendaEventStatus.SNOOZED ->
                scheduledDate != null &&
                    scheduledDate.isBefore(today) &&
                    (snoozedUntilEpochMs == null || snoozedUntilEpochMs < nowEpochMs)

            AgendaEventStatus.PENDING_REVIEW ->
                clinicalWindowMaxDate != null && clinicalWindowMaxDate.isBefore(today)

            else -> false
        }
    }

    /**
     * Estado derivado `REMINDER_ACTIVE` (§2) — nunca persistido no banco.
     */
    fun isReminderActive(
        globalNotificationsEnabled: Boolean,
        hasScheduledWork: Boolean,
    ): Boolean = deletedAtEpochMs == null &&
        (status == AgendaEventStatus.SCHEDULED || status == AgendaEventStatus.SNOOZED) &&
        globalNotificationsEnabled &&
        notificationEnabled &&
        hasScheduledWork

    /**
     * Indica se o evento clínico aceito/agendado foi gerado sob uma diretriz diferente da atual
     * e ainda não teve o aviso revisado/dispensado pelo usuário (`MÉDIO-05`).
     */
    fun needsGuidelineReview(currentProfile: GuidelineProfile): Boolean =
        deletedAtEpochMs == null &&
            origin == AgendaEventOrigin.CLINICAL_SUGGESTION &&
            (status == AgendaEventStatus.SCHEDULED || status == AgendaEventStatus.SNOOZED) &&
            guidelineProfile != null &&
            guidelineProfile != currentProfile &&
            guidelineReviewAcknowledgedAtEpochMs == null

    /**
     * Indica se a data escolhida pelo usuário está fora da janela clínica original (`TB-002`).
     */
    fun isScheduledOutsideClinicalWindow(): Boolean {
        val date = scheduledDate ?: return false
        val beforeMin = clinicalWindowMinDate != null && date.isBefore(clinicalWindowMinDate)
        val afterMax = clinicalWindowMaxDate != null && date.isAfter(clinicalWindowMaxDate)
        return beforeMin || afterMax
    }

    override fun toString(): String =
        "AgendaEvent(id=***, origin=$origin, category=$category, status=$status, rev=$revision)"
}

/**
 * Registro append-only de transição de estado de um `AgendaEvent` (`02` §1.4).
 */
data class AgendaEventAuditEntry(
    val id: String,
    val eventId: String,
    val fromStatus: AgendaEventStatus?,
    val toStatus: AgendaEventStatus,
    val reason: AgendaStatusReason,
    val actor: AgendaTransitionActor,
    val relatedSnapshotId: String? = null,
    val relatedExamId: String? = null,
    val previousScheduledDate: LocalDate? = null,
    val newScheduledDate: LocalDate? = null,
    val occurredAtEpochMs: Long,
) {
    override fun toString(): String =
        "AgendaEventAuditEntry(id=***, from=$fromStatus, to=$toStatus, reason=$reason, actor=$actor)"
}
