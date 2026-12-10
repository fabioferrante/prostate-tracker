package com.prostatetracker.app

import androidx.core.app.NotificationCompat
import com.prostatetracker.app.agenda.AgendaNotificationChannels
import com.prostatetracker.app.agenda.AgendaNotificationContentPolicy
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Locale

/**
 * TB-028: Garante zero PHI em textos de notificação (PT-BR e EN) e respeito
 * integral a `agendaStrictLockscreenPrivacy` (`VISIBILITY_SECRET` vs `VISIBILITY_PRIVATE`).
 */
class AgendaNotificationContentPolicyTest {

    private val forbiddenPhiTerms = listOf(
        "psa",
        "ng/ml",
        "câncer",
        "cancer",
        "biópsia",
        "biopsy",
        "pi-rads",
        "pirads",
        "finasterida",
        "finasteride",
        "dutasterida",
        "dutasteride",
        "nadir",
        "hematúria",
        "hematuria",
    )

    @Test
    fun `strict lockscreen privacy uses VISIBILITY_SECRET and generic neutral text in PT-BR and EN`() {
        val ptPayload = AgendaNotificationContentPolicy.buildPayload(
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            strictLockscreenPrivacy = true,
            locale = Locale("pt", "BR"),
            clinicalChannelAllowed = true,
        )
        assertEquals(NotificationCompat.VISIBILITY_SECRET, ptPayload.lockscreenVisibility)
        assertEquals("Novo aviso no Prostate Tracker.", ptPayload.body)
        assertEquals(AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS, ptPayload.channelId)
        assertNoPhi(ptPayload.title)
        assertNoPhi(ptPayload.body)

        val enPayload = AgendaNotificationContentPolicy.buildPayload(
            origin = AgendaEventOrigin.MANUAL_REMINDER,
            strictLockscreenPrivacy = true,
            locale = Locale.US,
            clinicalChannelAllowed = false,
        )
        assertEquals(NotificationCompat.VISIBILITY_SECRET, enPayload.lockscreenVisibility)
        assertEquals("New notice in Prostate Tracker.", enPayload.body)
        assertEquals(AgendaNotificationChannels.CHANNEL_MANUAL_REMINDERS, enPayload.channelId)
        assertNoPhi(enPayload.title)
        assertNoPhi(enPayload.body)
    }

    @Test
    fun `standard privacy uses VISIBILITY_PRIVATE and neutral category text without any PHI`() {
        val ptClinical = AgendaNotificationContentPolicy.buildPayload(
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            strictLockscreenPrivacy = false,
            locale = Locale("pt", "BR"),
            clinicalChannelAllowed = true,
        )
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, ptClinical.lockscreenVisibility)
        assertEquals("Você tem um acompanhamento programado no Prostate Tracker.", ptClinical.body)
        assertEquals(AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS, ptClinical.channelId)
        assertNoPhi(ptClinical.body)

        val enManual = AgendaNotificationContentPolicy.buildPayload(
            origin = AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            strictLockscreenPrivacy = false,
            locale = Locale.US,
            clinicalChannelAllowed = false,
        )
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, enManual.lockscreenVisibility)
        assertEquals("You have a personal reminder in Prostate Tracker.", enManual.body)
        assertEquals(AgendaNotificationChannels.CHANNEL_MANUAL_REMINDERS, enManual.channelId)
        assertNoPhi(enManual.body)
    }

    @Test
    fun `trigger key format is deterministic and contains only opaque identifiers`() {
        val key = AgendaNotificationContentPolicy.buildTriggerKey(
            eventId = "ev-123",
            triggerType = "LEAD",
            triggerDateIso = "2027-01-10",
        )
        assertEquals("ev-123:LEAD:2027-01-10", key)
    }

    private fun assertNoPhi(text: String) {
        val lower = text.lowercase(Locale.ROOT)
        for (term in forbiddenPhiTerms) {
            assertFalse("Unexpected PHI term '$term' in notification text: $text", lower.contains(term))
        }
    }
}
