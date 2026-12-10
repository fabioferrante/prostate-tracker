package com.prostatetracker.core.model.agenda

/**
 * Máquina de estados formal da Agenda (`02-modelo-de-dominio-e-maquina-de-estados.md` §3).
 *
 * Regras estritas:
 * - Estados terminais (`COMPLETED`, `DECLINED`, `CANCELLED`, `SUPERSEDED`, `BLOCKED`) não possuem
 *   transições de saída.
 * - `SNOOZED -> SNOOZED` (novo adiamento) e `SNOOZED -> SCHEDULED` (retorno após disparo ou reagendamento)
 *   são explicitamente suportados (`MÉDIO-02`).
 * - `SCHEDULED -> SCHEDULED` é permitido para reagendamento explícito ou confirmação de revisão de diretriz.
 */
object AgendaStateMachine {

    private val allowedInitialStates: Set<AgendaEventStatus> = setOf(
        AgendaEventStatus.PENDING_REVIEW,
        AgendaEventStatus.SCHEDULED,
    )

    private val allowedTransitions: Map<AgendaEventStatus, Set<AgendaEventStatus>> = mapOf(
        AgendaEventStatus.PENDING_REVIEW to setOf(
            AgendaEventStatus.SCHEDULED,
            AgendaEventStatus.DECLINED,
            AgendaEventStatus.SUPERSEDED,
            AgendaEventStatus.BLOCKED,
        ),
        AgendaEventStatus.SCHEDULED to setOf(
            AgendaEventStatus.SCHEDULED,
            AgendaEventStatus.SNOOZED,
            AgendaEventStatus.COMPLETED,
            AgendaEventStatus.CANCELLED,
            AgendaEventStatus.SUPERSEDED,
            AgendaEventStatus.BLOCKED,
        ),
        AgendaEventStatus.SNOOZED to setOf(
            AgendaEventStatus.SNOOZED,
            AgendaEventStatus.SCHEDULED,
            AgendaEventStatus.COMPLETED,
            AgendaEventStatus.CANCELLED,
            AgendaEventStatus.SUPERSEDED,
            AgendaEventStatus.BLOCKED,
        ),
        AgendaEventStatus.COMPLETED to emptySet(),
        AgendaEventStatus.DECLINED to emptySet(),
        AgendaEventStatus.CANCELLED to emptySet(),
        AgendaEventStatus.SUPERSEDED to emptySet(),
        AgendaEventStatus.BLOCKED to emptySet(),
    )

    fun canTransition(from: AgendaEventStatus?, to: AgendaEventStatus): Boolean =
        if (from == null) {
            to in allowedInitialStates
        } else {
            to in (allowedTransitions[from] ?: emptySet())
        }

    fun requireTransition(from: AgendaEventStatus?, to: AgendaEventStatus) {
        if (!canTransition(from, to)) {
            throw IllegalStateException(
                "Invalid agenda state transition: ${from?.name ?: "[*]"} -> ${to.name}",
            )
        }
    }

    fun validateTransition(from: AgendaEventStatus?, to: AgendaEventStatus): Result<Unit> =
        if (canTransition(from, to)) {
            Result.success(Unit)
        } else {
            Result.failure(
                IllegalStateException(
                    "Invalid agenda state transition: ${from?.name ?: "[*]"} -> ${to.name}",
                ),
            )
        }
}
