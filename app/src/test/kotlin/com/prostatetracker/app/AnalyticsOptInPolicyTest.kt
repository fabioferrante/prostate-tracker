package com.prostatetracker.app

import com.prostatetracker.app.analytics.AllowedAnalyticsEvent
import com.prostatetracker.app.analytics.AllowedScreenKey
import com.prostatetracker.app.analytics.AnalyticsBackend
import com.prostatetracker.app.analytics.AnalyticsSanitizer
import com.prostatetracker.app.analytics.AnalyticsTracker
import com.prostatetracker.core.security.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Onda 3 — Testes unitários da política de opt-in do Firebase Analytics:
 * - Desativado por padrão na primeira instalação (`AppPreferences.analyticsOptInEnabled == false`).
 * - Nenhum evento é enviado antes do opt-in.
 * - Habilitação voluntária permite apenas eventos da whitelist fechada.
 * - Revogação bloqueia imediatamente novos envios e aciona `resetLocalData()`.
 * - Sanitizador rejeita chaves fora da whitelist, dados clínicos e e-mails/IDs Google.
 */
class AnalyticsOptInPolicyTest {

    private class RecordingAnalyticsBackend : AnalyticsBackend {
        val collectionStates = mutableListOf<Boolean>()
        var resetCount: Int = 0
        val loggedEvents = mutableListOf<Pair<String, Map<String, String>>>()

        override fun setCollectionEnabled(enabled: Boolean) {
            collectionStates += enabled
        }

        override fun resetLocalData() {
            resetCount++
        }

        override fun logEvent(eventName: String, params: Map<String, String>) {
            loggedEvents += eventName to params
        }
    }

    @Test
    fun `preferencia padrao de primeira instalacao inicia desativada`() {
        val defaults = AppPreferences()
        assertFalse(defaults.analyticsOptInEnabled)
        assertFalse(AppPreferences.DEFAULT_ANALYTICS_OPT_IN_ENABLED)
    }

    @Test
    fun `nenhum evento e enviado antes do opt-in`() {
        val backend = RecordingAnalyticsBackend()
        val tracker = AnalyticsTracker(backend)

        assertFalse(tracker.isOptInEnabled)
        tracker.trackScreenOpen(AllowedScreenKey.SETTINGS)
        tracker.trackThemeChanged("dark")
        tracker.trackLanguageChanged("pt-BR")
        tracker.trackExportPdfTriggered()

        assertTrue(backend.loggedEvents.isEmpty())
        assertEquals(0, backend.resetCount)
    }

    @Test
    fun `habilitacao voluntaria envia apenas whitelist e revogacao bloqueia novos envios e limpa dados`() {
        val backend = RecordingAnalyticsBackend()
        val tracker = AnalyticsTracker(backend)

        // Ativação voluntária
        tracker.applyOptInState(true)
        assertTrue(tracker.isOptInEnabled)
        assertEquals(listOf(true), backend.collectionStates)

        tracker.trackScreenOpen(AllowedScreenKey.ABOUT)
        tracker.trackThemeChanged("dark")
        assertEquals(2, backend.loggedEvents.size)
        assertEquals(AllowedAnalyticsEvent.SCREEN_OPEN.eventName, backend.loggedEvents[0].first)
        assertEquals("about", backend.loggedEvents[0].second["screen_key"])
        assertEquals(AllowedAnalyticsEvent.THEME_CHANGED.eventName, backend.loggedEvents[1].first)
        assertEquals("dark", backend.loggedEvents[1].second["theme_mode"])

        // Revogação
        tracker.applyOptInState(false)
        assertFalse(tracker.isOptInEnabled)
        assertEquals(listOf(true, false), backend.collectionStates)
        assertEquals(1, backend.resetCount)

        // Novos envios após revogação devem ser bloqueados
        tracker.trackScreenOpen(AllowedScreenKey.SETTINGS)
        tracker.trackExportPdfTriggered()
        assertEquals(2, backend.loggedEvents.size)
    }

    @Test
    fun `sanitizador bloqueia dados clinicos texto livre e identificadores Google`() {
        val raw = mapOf(
            "screen_key" to "settings",
            "psa_total" to "4.2",
            "google_email" to "user@gmail.com",
            "user_id" to "uid-123",
            "notes" to "consulta urologista",
            "theme_mode" to "user@gmail.com", // valor com @ deve ser descartado mesmo em chave permitida
            "language" to "pt_br",
        )

        val sanitized = AnalyticsSanitizer.sanitizeParams(raw)

        assertEquals(setOf("screen_key", "language"), sanitized.keys)
        assertEquals("settings", sanitized["screen_key"])
        assertEquals("pt_br", sanitized["language"])
        assertFalse(sanitized.containsKey("psa_total"))
        assertFalse(sanitized.containsKey("google_email"))
        assertFalse(sanitized.containsKey("user_id"))
        assertFalse(sanitized.containsKey("notes"))
        assertFalse(sanitized.containsKey("theme_mode"))
    }
}
