package com.prostatetracker.app

import com.prostatetracker.app.agenda.AgendaNotificationSchedulePlanner
import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.security.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * TB-023, TB-024, TB-025, TB-027, TB-046:
 * Valida o planejador determinístico de agendamentos WorkManager da Agenda.
 */
class AgendaNotificationSchedulerPolicyTest {

    private val personalCaps = AgendaCapabilities(
        isClinicalSuggestionsEnabled = true,
        isManualAgendaEnabled = true,
    )
    private val neutralCaps = AgendaCapabilities(
        isClinicalSuggestionsEnabled = false,
        isManualAgendaEnabled = true,
    )
    private val enabledPrefs = AppPreferences(
        agendaNotificationsEnabled = true,
        agendaLeadDays = 7,
        agendaNotificationHour = 9,
        agendaNotificationMinute = 0,
    )

    private fun sampleEvent(
        id: String,
        origin: AgendaEventOrigin = AgendaEventOrigin.MANUAL_REMINDER,
        status: AgendaEventStatus = AgendaEventStatus.SCHEDULED,
        scheduledDate: LocalDate? = LocalDate.of(2027, 2, 15),
        snoozedUntilEpochMs: Long? = null,
        notificationEnabled: Boolean = true,
    ): AgendaEvent = AgendaEvent(
        id = id,
        patientId = "p1",
        origin = origin,
        category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
        status = status,
        scheduledDate = scheduledDate,
        snoozedUntilEpochMs = snoozedUntilEpochMs,
        title = "PSA 4.5 ng/mL Dr. Silva", // PHI deliberado para garantir que nunca vaza no WorkData
        notes = "Revisar biópsia",
        notificationEnabled = notificationEnabled,
        createdAtEpochMs = 1_000L,
        updatedAtEpochMs = 1_000L,
    )

    @Test
    fun `scheduled future event enqueues deterministic _lead and _day keys and WorkData has zero PHI`() {
        val zone = ZoneId.of("America/Sao_Paulo")
        val nowMs = LocalDateTime.of(2027, 2, 1, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val event = sampleEvent(id = "ev-1", scheduledDate = LocalDate.of(2027, 2, 15))

        val plan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(event),
            preferences = enabledPrefs,
            agendaCapabilities = personalCaps,
            isOncologyBlocked = false,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertFalse(plan.cancelAllByTag)
        assertEquals(2, plan.triggersToEnqueue.size)
        val lead = plan.triggersToEnqueue.first { it.triggerType == AgendaNotificationSchedulePlanner.TRIGGER_LEAD }
        val day = plan.triggersToEnqueue.first { it.triggerType == AgendaNotificationSchedulePlanner.TRIGGER_DAY }

        assertEquals("agenda_notif_ev-1_lead", lead.uniqueWorkName)
        assertEquals("2027-02-08", lead.triggerDateIso)
        assertEquals("agenda_notif_ev-1_day", day.uniqueWorkName)
        assertEquals("2027-02-15", day.triggerDateIso)
        assertTrue(plan.workNamesToCancel.contains("agenda_notif_ev-1_snooze"))

        // TB-028: WorkData contém apenas eventId, triggerType e triggerDateIso (zero PHI)
        val dataMap = AgendaNotificationSchedulePlanner.buildWorkDataMap(lead)
        assertEquals(setOf("eventId", "triggerType", "triggerDateIso"), dataMap.keys)
        assertFalse(dataMap.values.any { it.contains("PSA") || it.contains("Silva") || it.contains("biópsia") })
    }

    @Test
    fun `skipLead guard skips past lead trigger when event is within leadDays window`() {
        val zone = ZoneId.of("America/Sao_Paulo")
        // Evento em 2027-02-15, mas agora é 2027-02-12 (leadDays = 7 -> 2027-02-08 já passou!)
        val nowMs = LocalDateTime.of(2027, 2, 12, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val event = sampleEvent(id = "ev-2", scheduledDate = LocalDate.of(2027, 2, 15))

        val plan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(event),
            preferences = enabledPrefs,
            agendaCapabilities = personalCaps,
            isOncologyBlocked = false,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertEquals(1, plan.triggersToEnqueue.size)
        assertEquals("agenda_notif_ev-2_day", plan.triggersToEnqueue.single().uniqueWorkName)
        assertTrue(plan.workNamesToCancel.contains("agenda_notif_ev-2_lead"))
    }

    @Test
    fun `overdue event schedules zero notifications and cancels all 3 keys (anti-spam)`() {
        val zone = ZoneId.of("UTC")
        val nowMs = LocalDateTime.of(2027, 2, 20, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val overdue = sampleEvent(id = "ev-overdue", scheduledDate = LocalDate.of(2027, 2, 15))

        val plan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(overdue),
            preferences = enabledPrefs,
            agendaCapabilities = personalCaps,
            isOncologyBlocked = false,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertTrue(plan.triggersToEnqueue.isEmpty())
        assertEquals(
            setOf("agenda_notif_ev-overdue_lead", "agenda_notif_ev-overdue_day", "agenda_notif_ev-overdue_snooze"),
            plan.workNamesToCancel,
        )
    }

    @Test
    fun `storeNeutral cancels CLINICAL_SUGGESTION triggers while scheduling MANUAL_REMINDER`() {
        val zone = ZoneId.of("UTC")
        val nowMs = LocalDateTime.of(2027, 2, 1, 8, 0).atZone(zone).toInstant().toEpochMilli()
        val clinical = sampleEvent(id = "ev-clin", origin = AgendaEventOrigin.CLINICAL_SUGGESTION)
        val manual = sampleEvent(id = "ev-man", origin = AgendaEventOrigin.MANUAL_REMINDER)

        val plan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(clinical, manual),
            preferences = enabledPrefs,
            agendaCapabilities = neutralCaps,
            isOncologyBlocked = false,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertTrue(plan.triggersToEnqueue.all { it.eventId == "ev-man" })
        assertTrue(plan.workNamesToCancel.containsAll(AgendaNotificationSchedulePlanner.allWorkNamesFor("ev-clin")))
    }

    @Test
    fun `timezone change shifts triggerAtEpochMs to local wall-clock time`() {
        val event = sampleEvent(id = "ev-tz", scheduledDate = LocalDate.of(2027, 2, 15))
        val utcZone = ZoneId.of("UTC")
        val spZone = ZoneId.of("America/Sao_Paulo") // UTC-3
        val nowMs = LocalDateTime.of(2027, 2, 1, 8, 0).atZone(utcZone).toInstant().toEpochMilli()

        val utcPlan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(event),
            preferences = enabledPrefs,
            agendaCapabilities = personalCaps,
            isOncologyBlocked = false,
            nowEpochMs = nowMs,
            zoneId = utcZone,
        )
        val spPlan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(event),
            preferences = enabledPrefs,
            agendaCapabilities = personalCaps,
            isOncologyBlocked = false,
            nowEpochMs = nowMs,
            zoneId = spZone,
        )

        val utcDayMs = utcPlan.triggersToEnqueue.first { it.triggerType == "DAY" }.triggerAtEpochMs
        val spDayMs = spPlan.triggersToEnqueue.first { it.triggerType == "DAY" }.triggerAtEpochMs
        assertEquals(3L * 60L * 60L * 1000L, spDayMs - utcDayMs)
    }

    @Test
    fun `global notifications disabled requests cancelAllByTag`() {
        val plan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = listOf(sampleEvent(id = "ev-1")),
            preferences = enabledPrefs.copy(agendaNotificationsEnabled = false),
            agendaCapabilities = personalCaps,
            isOncologyBlocked = false,
            nowEpochMs = 1_000L,
            zoneId = ZoneId.of("UTC"),
        )
        assertTrue(plan.cancelAllByTag)
        assertTrue(plan.triggersToEnqueue.isEmpty())
    }
}
