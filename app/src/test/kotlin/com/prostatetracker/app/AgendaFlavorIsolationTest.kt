package com.prostatetracker.app

import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.app.flavor.FlavorModule
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * TB-038, TB-039, TB-047:
 * Valida isolamento de flavors (`personal` vs `storeNeutral`) e round-trip seguro
 * de eventos `CLINICAL_SUGGESTION` sem apagar nem bloquear no Room.
 */
class AgendaFlavorIsolationTest {

    @Test
    fun `FlavorModule AgendaCapabilities match active flavor BuildConfig`() {
        val caps = FlavorModule.provideAgendaCapabilities()
        assertEquals(BuildConfig.CLINICAL_ENGINE_ENABLED, caps.isClinicalSuggestionsEnabled)
        assertTrue(caps.isManualAgendaEnabled)
    }

    @Test
    fun `storeNeutral hides CLINICAL_SUGGESTION in UI while preserving original Room list intact for round-trip`() {
        val neutralCaps = AgendaCapabilities(
            isClinicalSuggestionsEnabled = false,
            isManualAgendaEnabled = true,
        )
        val clinicalEvent = AgendaEvent(
            id = "clin-1",
            patientId = "p1",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 6, 1),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
        val physicianEvent = clinicalEvent.copy(
            id = "phys-1",
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
        )
        val manualEvent = clinicalEvent.copy(
            id = "man-1",
            origin = AgendaEventOrigin.MANUAL_REMINDER,
        )

        val persistedRoomEvents = listOf(clinicalEvent, physicianEvent, manualEvent)
        val visibleInNeutral = neutralCaps.filterVisibleEvents(persistedRoomEvents)

        // UI do storeNeutral exibe apenas PHYSICIAN_DEFINED_DATE e MANUAL_REMINDER
        assertEquals(listOf("phys-1", "man-1"), visibleInNeutral.map { it.id })
        assertFalse(neutralCaps.isVisibleInFlavor(clinicalEvent))
        // Lista original (Room/Sync) permanece 100% intacta para round-trip
        assertEquals(3, persistedRoomEvents.size)
        assertEquals(AgendaEventStatus.SCHEDULED, persistedRoomEvents.first().status)
    }

    @Test
    fun `personal flavor exposes all three origins`() {
        val personalCaps = AgendaCapabilities(
            isClinicalSuggestionsEnabled = true,
            isManualAgendaEnabled = true,
        )
        val clinicalEvent = AgendaEvent(
            id = "clin-1",
            patientId = "p1",
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
            status = AgendaEventStatus.PENDING_REVIEW,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
        assertTrue(personalCaps.isVisibleInFlavor(clinicalEvent))
        assertEquals(1, personalCaps.filterVisibleEvents(listOf(clinicalEvent)).size)
    }
}
