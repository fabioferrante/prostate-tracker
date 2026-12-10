package com.prostatetracker.app.flavor

import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventOrigin

/**
 * Capacidades da Agenda isoladas por Build Flavor (`D-B2` Opção A).
 *
 * - `personal`: sugestões clínicas passivas (`isClinicalSuggestionsEnabled = true`) + agenda manual.
 * - `storeNeutral`: exclusivamente lembretes manuais e datas médicas (`isClinicalSuggestionsEnabled = false`,
 *   `isManualAgendaEnabled = true`), preservando round-trip intacto de eventos clínicos no Room sem exibi-los
 *   ou agendar notificações (`TB-047`).
 */
data class AgendaCapabilities(
    val isClinicalSuggestionsEnabled: Boolean,
    val isManualAgendaEnabled: Boolean,
) {
    fun isVisibleInFlavor(event: AgendaEvent): Boolean =
        isClinicalSuggestionsEnabled || event.origin != AgendaEventOrigin.CLINICAL_SUGGESTION

    fun filterVisibleEvents(events: List<AgendaEvent>): List<AgendaEvent> =
        if (isClinicalSuggestionsEnabled) {
            events
        } else {
            events.filter { it.origin != AgendaEventOrigin.CLINICAL_SUGGESTION }
        }
}
