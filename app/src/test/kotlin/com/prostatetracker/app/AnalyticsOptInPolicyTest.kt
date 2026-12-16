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
 * Testes unitários da política de telemetria técnica (Firebase Analytics) e versionamento:
 * - Coleta técnica agregada ativada por padrão (`AppPreferences.analyticsOptInEnabled == true`).
 * - Envia apenas eventos da whitelist fechada (`AllowedAnalyticsEvent`).
 * - Controle técnico interno `applyOptInState(false)` bloqueia imediatamente novos envios e aciona `resetLocalData()`.
 * - Sanitizador rejeita chaves fora da whitelist, dados clínicos e e-mails/IDs Google.
 * - Versionamento padronizado em `vMAJOR.MINOR.PATCH` (`v1.0.0`, `versionCode = 1`).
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
    fun `telemetria tecnica inicia ativada por padrao na primeira instalacao`() {
        val defaults = AppPreferences()
        assertTrue(defaults.analyticsOptInEnabled)
        assertTrue(AppPreferences.DEFAULT_ANALYTICS_OPT_IN_ENABLED)
    }

    @Test
    fun `tracker ativo por padrao envia apenas eventos da whitelist e desativacao tecnica limpa dados`() {
        val backend = RecordingAnalyticsBackend()
        val tracker = AnalyticsTracker(backend)

        assertTrue(tracker.isOptInEnabled)
        tracker.trackScreenOpen(AllowedScreenKey.ABOUT)
        tracker.trackThemeChanged("dark")
        assertEquals(2, backend.loggedEvents.size)
        assertEquals(AllowedAnalyticsEvent.SCREEN_OPEN.eventName, backend.loggedEvents[0].first)
        assertEquals("about", backend.loggedEvents[0].second["screen_key"])
        assertEquals(AllowedAnalyticsEvent.THEME_CHANGED.eventName, backend.loggedEvents[1].first)
        assertEquals("dark", backend.loggedEvents[1].second["theme_mode"])

        // Controle técnico interno de desativação continua funcional
        tracker.applyOptInState(false)
        assertFalse(tracker.isOptInEnabled)
        assertEquals(listOf(false), backend.collectionStates)
        assertEquals(1, backend.resetCount)

        // Novos envios após desativação técnica devem ser bloqueados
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

    @Test
    fun `versionamento segue padrao vMAJOR_MINOR_PATCH com v1_0_0 e versionCode 1`() {
        assertEquals(1, BuildConfig.VERSION_CODE)
        assertEquals("v1.0.0", BuildConfig.VERSION_NAME)
    }
}
