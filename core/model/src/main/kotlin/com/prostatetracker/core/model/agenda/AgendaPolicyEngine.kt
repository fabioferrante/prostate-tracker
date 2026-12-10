package com.prostatetracker.core.model.agenda

import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate

/**
 * Plano puro e determinístico produzido pelo `AgendaPolicyEngine.reconcile(...)`.
 * Não executa I/O nem mutações — apenas descreve as atualizações, criações, logs de auditoria
 * e IDs cujas notificações locais devem ser canceladas.
 */
data class AgendaReconciliationPlan(
    val updatedEvents: List<AgendaEvent> = emptyList(),
    val createdEvents: List<AgendaEvent> = emptyList(),
    val auditEntries: List<AgendaEventAuditEntry> = emptyList(),
    val cancelledEventIds: Set<String> = emptySet(),
) {
    val hasChanges: Boolean
        get() = updatedEvents.isNotEmpty() || createdEvents.isNotEmpty() || auditEntries.isNotEmpty()
}

/**
 * Motor puro (JVM-only) de políticas de ciclo de vida da Agenda (`02` §4, `03` §3, `D-B3`).
 */
object AgendaPolicyEngine {

    private val psaEligibleCategories: Set<AgendaEventCategory> = setOf(
        AgendaEventCategory.PSA_REPEAT_CONFIRMATORY,
        AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
    )

    /**
     * Calcula o fingerprint SHA-256 canônico de uma sugestão clínica para deduplicação
     * e preservação de recusas (`DECLINED`) entre avaliações e dispositivos.
     */
    fun computeSuggestionFingerprint(guidance: TemporalFollowUpGuidance): String {
        val window = guidance.window
        val canonical = listOf(
            guidance.sourceRuleId,
            guidance.guidelineProfile.name,
            guidance.guidelineVersion,
            window?.minAmount?.toString().orEmpty(),
            window?.maxAmount?.toString().orEmpty(),
            window?.unit?.name.orEmpty(),
            window?.anchorDate?.toString().orEmpty(),
            guidance.conditionsSummary.joinToString(separator = ","),
        ).joinToString(separator = "|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(String.format("%02x", b.toInt() and 0xFF))
            }
        }
    }

    /**
     * Reconcilia o estado dos eventos da Agenda diante de um novo `TemporalFollowUpGuidance`.
     *
     * Invariantes:
     * - Eventos `MANUAL_REMINDER` e `PHYSICIAN_DEFINED_DATE` NUNCA são alterados ou bloqueados.
     * - `P0_BLOCKED` com `INVALID_PHYSICAL_INPUT` ou `DISTRIBUTION_FLAVOR_NEUTRAL` NUNCA altera
     *   eventos existentes (`TB-014`, `TB-045`).
     * - `P0_BLOCKED (ONCOLOGY_BLOCKED)` e `P1_PRIORITY_MEDICAL_EVALUATION` bloqueiam (`BLOCKED`)
     *   todos os `CLINICAL_SUGGESTION` ativos (`PENDING_REVIEW`, `SCHEDULED`, `SNOOZED`).
     * - Mudança de diretriz substitui `PENDING_REVIEW` antiga, mas NUNCA altera silenciosamente
     *   eventos `SCHEDULED`/`SNOOZED` já aceitos pelo usuário (`TB-019`).
     * - NUNCA conclui automaticamente eventos agendados (`D-B3` Opção B).
     */
    fun reconcile(
        patientId: String,
        snapshotReferenceDate: LocalDate,
        guidance: TemporalFollowUpGuidance,
        existingEvents: List<AgendaEvent>,
        clinicalSuggestionsEnabled: Boolean,
        today: LocalDate,
        nowEpochMs: Long,
        deviceId: String,
        newIdProvider: () -> String,
    ): AgendaReconciliationPlan {
        val patientEvents = existingEvents.filter {
            it.patientId == patientId && it.deletedAtEpochMs == null
        }
        val activeClinicalSuggestions = patientEvents.filter {
            it.origin == AgendaEventOrigin.CLINICAL_SUGGESTION && it.status.isActive
        }

        // 1. P0_BLOCKED
        if (guidance.priority == TemporalPriority.P0_BLOCKED ||
            guidance.kind == TemporalGuidanceKind.BLOCKED
        ) {
            if (guidance.blockReason == TemporalBlockReason.ONCOLOGY_BLOCKED) {
                return blockAllActiveClinicalSuggestions(
                    activeClinicalSuggestions = activeClinicalSuggestions,
                    reason = AgendaStatusReason.BLOCKED_ONCOLOGY_GATE,
                    actor = AgendaTransitionActor.ONCOLOGY_GATE,
                    snapshotId = guidance.evaluationSnapshotId,
                    nowEpochMs = nowEpochMs,
                    deviceId = deviceId,
                    newIdProvider = newIdProvider,
                )
            }
            // INVALID_PHYSICAL_INPUT, DISTRIBUTION_FLAVOR_NEUTRAL, etc.: não altera nada existente
            return AgendaReconciliationPlan()
        }

        // 2. P1_PRIORITY_MEDICAL_EVALUATION -> bloqueia todos os CLINICAL_SUGGESTION ativos (P2, P3, P4)
        if (guidance.priority == TemporalPriority.P1_PRIORITY_MEDICAL_EVALUATION) {
            return blockAllActiveClinicalSuggestions(
                activeClinicalSuggestions = activeClinicalSuggestions,
                reason = AgendaStatusReason.BLOCKED_PRIORITY_MEDICAL_EVALUATION,
                actor = AgendaTransitionActor.CLINICAL_EVALUATION,
                snapshotId = guidance.evaluationSnapshotId,
                nowEpochMs = nowEpochMs,
                deviceId = deviceId,
                newIdProvider = newIdProvider,
            )
        }

        // 3. INFORMATIONAL_ONLY (P2..P5) -> não cria PENDING_REVIEW; substitui PENDING_REVIEW obsoleta
        if (guidance.kind == TemporalGuidanceKind.INFORMATIONAL_ONLY) {
            val updated = mutableListOf<AgendaEvent>()
            val audits = mutableListOf<AgendaEventAuditEntry>()
            for (event in activeClinicalSuggestions) {
                if (event.status == AgendaEventStatus.PENDING_REVIEW) {
                    val reason = if (event.guidelineProfile != null &&
                        event.guidelineProfile != guidance.guidelineProfile
                    ) {
                        AgendaStatusReason.SUPERSEDED_BY_GUIDELINE_CHANGE
                    } else {
                        AgendaStatusReason.SUPERSEDED_BY_NEW_EVALUATION
                    }
                    AgendaStateMachine.requireTransition(event.status, AgendaEventStatus.SUPERSEDED)
                    updated.add(
                        event.copy(
                            status = AgendaEventStatus.SUPERSEDED,
                            supersededBySnapshotId = guidance.evaluationSnapshotId,
                            statusChangeReason = reason,
                            updatedAtEpochMs = nowEpochMs,
                            revision = event.revision + 1L,
                            originDeviceId = deviceId,
                            versionVector = if (deviceId.isNotBlank()) event.versionVector.increment(deviceId) else event.versionVector,
                        ),
                    )
                    audits.add(
                        AgendaEventAuditEntry(
                            id = newIdProvider(),
                            eventId = event.id,
                            fromStatus = event.status,
                            toStatus = AgendaEventStatus.SUPERSEDED,
                            reason = reason,
                            actor = AgendaTransitionActor.CLINICAL_EVALUATION,
                            relatedSnapshotId = guidance.evaluationSnapshotId,
                            occurredAtEpochMs = nowEpochMs,
                        ),
                    )
                }
            }
            return AgendaReconciliationPlan(
                updatedEvents = updated,
                auditEntries = audits,
            )
        }

        // 4. CONDITIONAL_WINDOW_SUGGESTION (P2..P4)
        val window = guidance.window ?: return AgendaReconciliationPlan()
        val fingerprint = computeSuggestionFingerprint(guidance)
        val isWindowEntirelyInPast = window.latestDate != null && window.latestDate.isBefore(today)

        val updated = mutableListOf<AgendaEvent>()
        val audits = mutableListOf<AgendaEventAuditEntry>()

        // Substitui PENDING_REVIEW anteriores cujo fingerprint mudou (ou janela venceu / sugestões desligadas)
        for (event in activeClinicalSuggestions) {
            if (event.status == AgendaEventStatus.PENDING_REVIEW) {
                val shouldSupersede = event.suggestionFingerprintSha256 != fingerprint ||
                    isWindowEntirelyInPast ||
                    !clinicalSuggestionsEnabled
                if (shouldSupersede) {
                    val reason = if (event.guidelineProfile != null &&
                        event.guidelineProfile != guidance.guidelineProfile
                    ) {
                        AgendaStatusReason.SUPERSEDED_BY_GUIDELINE_CHANGE
                    } else {
                        AgendaStatusReason.SUPERSEDED_BY_NEW_EVALUATION
                    }
                    AgendaStateMachine.requireTransition(event.status, AgendaEventStatus.SUPERSEDED)
                    updated.add(
                        event.copy(
                            status = AgendaEventStatus.SUPERSEDED,
                            supersededBySnapshotId = guidance.evaluationSnapshotId,
                            statusChangeReason = reason,
                            updatedAtEpochMs = nowEpochMs,
                            revision = event.revision + 1L,
                            originDeviceId = deviceId,
                            versionVector = if (deviceId.isNotBlank()) event.versionVector.increment(deviceId) else event.versionVector,
                        ),
                    )
                    audits.add(
                        AgendaEventAuditEntry(
                            id = newIdProvider(),
                            eventId = event.id,
                            fromStatus = event.status,
                            toStatus = AgendaEventStatus.SUPERSEDED,
                            reason = reason,
                            actor = AgendaTransitionActor.CLINICAL_EVALUATION,
                            relatedSnapshotId = guidance.evaluationSnapshotId,
                            occurredAtEpochMs = nowEpochMs,
                        ),
                    )
                }
            }
        }

        if (!clinicalSuggestionsEnabled || isWindowEntirelyInPast) {
            return AgendaReconciliationPlan(
                updatedEvents = updated,
                auditEntries = audits,
            )
        }

        // Verifica se já existe evento com o mesmo fingerprint em DECLINED, COMPLETED, CANCELLED ou ativo
        val alreadyExistsWithFingerprint = patientEvents.any { event ->
            event.origin == AgendaEventOrigin.CLINICAL_SUGGESTION &&
                event.suggestionFingerprintSha256 == fingerprint &&
                (
                    event.status == AgendaEventStatus.DECLINED ||
                        event.status == AgendaEventStatus.COMPLETED ||
                        event.status == AgendaEventStatus.CANCELLED ||
                        event.status.isActive
                    )
        }
        if (alreadyExistsWithFingerprint) {
            return AgendaReconciliationPlan(
                updatedEvents = updated,
                auditEntries = audits,
            )
        }

        val category = when (guidance.priority) {
            TemporalPriority.P2_CONFIRMATORY_REPEAT -> AgendaEventCategory.PSA_REPEAT_CONFIRMATORY
            else -> AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP
        }

        AgendaStateMachine.requireTransition(null, AgendaEventStatus.PENDING_REVIEW)
        val newEventId = newIdProvider()
        val newEvent = AgendaEvent(
            id = newEventId,
            patientId = patientId,
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            category = category,
            status = AgendaEventStatus.PENDING_REVIEW,
            clinicalPriority = guidance.priority,
            clinicalWindowMinDate = window.earliestDate,
            clinicalWindowMaxDate = window.latestDate,
            clinicalWindowMinAmount = window.minAmount,
            clinicalWindowMaxAmount = window.maxAmount,
            clinicalWindowUnit = window.unit,
            clinicalAnchorType = window.anchorType,
            clinicalAnchorDate = window.anchorDate,
            scheduledDate = null,
            snoozedUntilEpochMs = null,
            completedAtEpochMs = null,
            completionOutcome = null,
            sourceRuleId = guidance.sourceRuleId,
            guidelineProfile = guidance.guidelineProfile,
            guidelineVersion = guidance.guidelineVersion,
            ruleCatalogVersion = guidance.ruleCatalogVersion,
            evaluationSnapshotId = guidance.evaluationSnapshotId,
            evaluationDate = snapshotReferenceDate,
            justificationKey = guidance.justificationKey,
            conditionsSummary = guidance.conditionsSummary,
            referenceIds = guidance.referenceIds,
            suggestionFingerprintSha256 = fingerprint,
            guidelineReviewAcknowledgedAtEpochMs = null,
            title = null,
            notes = null,
            linkedExamId = null,
            supersededBySnapshotId = null,
            supersededByEventId = null,
            statusChangeReason = AgendaStatusReason.CREATED_FROM_GUIDANCE,
            notificationEnabled = true,
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            deletedAtEpochMs = null,
            revision = 1L,
            hlcTimestamp = "",
            originDeviceId = deviceId,
            versionVector = if (deviceId.isNotBlank()) VersionVector.EMPTY.increment(deviceId) else VersionVector.EMPTY,
        )
        val creationAudit = AgendaEventAuditEntry(
            id = newIdProvider(),
            eventId = newEventId,
            fromStatus = null,
            toStatus = AgendaEventStatus.PENDING_REVIEW,
            reason = AgendaStatusReason.CREATED_FROM_GUIDANCE,
            actor = AgendaTransitionActor.CLINICAL_EVALUATION,
            relatedSnapshotId = guidance.evaluationSnapshotId,
            occurredAtEpochMs = nowEpochMs,
        )

        return AgendaReconciliationPlan(
            updatedEvents = updated,
            createdEvents = listOf(newEvent),
            auditEntries = audits + creationAudit,
        )
    }

    /**
     * Decisão D-B3 (Opção B — Confirmação explícita obrigatória):
     * Retorna eventos PSA `SCHEDULED`/`SNOOZED` elegíveis para confirmação explícita pelo usuário.
     * NUNCA conclui automaticamente.
     */
    fun findEligibleScheduledPsaEventsForExamConfirmation(
        exam: PsaExam,
        existingEvents: List<AgendaEvent>,
        examDeletedAtEpochMs: Long? = null,
    ): List<AgendaEvent> {
        if (examDeletedAtEpochMs != null) return emptyList()
        val alreadyLinkedToAnyEvent = existingEvents.any {
            it.deletedAtEpochMs == null && it.linkedExamId == exam.id
        }
        if (alreadyLinkedToAnyEvent) return emptyList()

        return existingEvents.filter { event ->
            event.deletedAtEpochMs == null &&
                (event.status == AgendaEventStatus.SCHEDULED || event.status == AgendaEventStatus.SNOOZED) &&
                event.category in psaEligibleCategories &&
                event.linkedExamId == null &&
                (event.evaluationDate == null || exam.collectionDate.isAfter(event.evaluationDate))
        }.sortedWith(compareBy<AgendaEvent> { it.scheduledDate ?: LocalDate.MAX }.thenBy { it.createdAtEpochMs })
    }

    /**
     * Valida a associação explícita de um exame PSA a um evento agendado (`D-B3` Opção B).
     * Impede conclusão em estados inválidos, duplicidade de `linkedExamId` e associação retroativa.
     */
    fun validateExamLinkAssociation(
        event: AgendaEvent,
        exam: PsaExam,
        allEvents: List<AgendaEvent>,
        examDeletedAtEpochMs: Long? = null,
    ): Result<Unit> {
        if (examDeletedAtEpochMs != null) {
            return Result.failure(IllegalArgumentException("Cannot link a soft-deleted PSA exam"))
        }
        if (event.deletedAtEpochMs != null) {
            return Result.failure(IllegalArgumentException("Cannot link exam to a deleted agenda event"))
        }
        if (event.status != AgendaEventStatus.SCHEDULED && event.status != AgendaEventStatus.SNOOZED) {
            return Result.failure(
                IllegalStateException("Agenda event must be SCHEDULED or SNOOZED to link exam, was ${event.status}"),
            )
        }
        if (event.category !in psaEligibleCategories) {
            return Result.failure(
                IllegalArgumentException("Agenda event category ${event.category} is not eligible for PSA exam linking"),
            )
        }
        if (event.linkedExamId != null) {
            return Result.failure(IllegalArgumentException("Agenda event already has a linked exam"))
        }
        val duplicateLink = allEvents.any {
            it.id != event.id && it.deletedAtEpochMs == null && it.linkedExamId == exam.id
        }
        if (duplicateLink) {
            return Result.failure(IllegalArgumentException("PSA exam is already linked to another agenda event"))
        }
        if (event.evaluationDate != null && !exam.collectionDate.isAfter(event.evaluationDate)) {
            return Result.failure(
                IllegalArgumentException(
                    "Retroactive exam link rejected: exam collectionDate (${exam.collectionDate}) " +
                        "must be strictly after event evaluationDate (${event.evaluationDate})",
                ),
            )
        }
        return Result.success(Unit)
    }

    private fun blockAllActiveClinicalSuggestions(
        activeClinicalSuggestions: List<AgendaEvent>,
        reason: AgendaStatusReason,
        actor: AgendaTransitionActor,
        snapshotId: String,
        nowEpochMs: Long,
        deviceId: String,
        newIdProvider: () -> String,
    ): AgendaReconciliationPlan {
        val updated = mutableListOf<AgendaEvent>()
        val audits = mutableListOf<AgendaEventAuditEntry>()
        val cancelledIds = mutableSetOf<String>()

        for (event in activeClinicalSuggestions) {
            AgendaStateMachine.requireTransition(event.status, AgendaEventStatus.BLOCKED)
            updated.add(
                event.copy(
                    status = AgendaEventStatus.BLOCKED,
                    scheduledDate = null,
                    snoozedUntilEpochMs = null,
                    supersededBySnapshotId = snapshotId,
                    statusChangeReason = reason,
                    updatedAtEpochMs = nowEpochMs,
                    revision = event.revision + 1L,
                    originDeviceId = deviceId,
                    versionVector = if (deviceId.isNotBlank()) event.versionVector.increment(deviceId) else event.versionVector,
                ),
            )
            audits.add(
                AgendaEventAuditEntry(
                    id = newIdProvider(),
                    eventId = event.id,
                    fromStatus = event.status,
                    toStatus = AgendaEventStatus.BLOCKED,
                    reason = reason,
                    actor = actor,
                    relatedSnapshotId = snapshotId,
                    previousScheduledDate = event.scheduledDate,
                    newScheduledDate = null,
                    occurredAtEpochMs = nowEpochMs,
                ),
            )
            cancelledIds.add(event.id)
        }

        return AgendaReconciliationPlan(
            updatedEvents = updated,
            auditEntries = audits,
            cancelledEventIds = cancelledIds,
        )
    }
}
