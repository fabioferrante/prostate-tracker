package com.prostatetracker.app.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.prostatetracker.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whitelist fechada de eventos não clínicos permitidos quando o usuário ativa o opt-in.
 * NENHUM evento clínico, resultado de PSA, perfil, sintoma ou identificador Google é permitido.
 */
enum class AllowedAnalyticsEvent(val eventName: String) {
    SCREEN_OPEN("pt_screen_open"),
    THEME_CHANGED("pt_theme_changed"),
    LANGUAGE_CHANGED("pt_language_changed"),
    EXPORT_PDF_TRIGGERED("pt_export_pdf"),
}

/**
 * Whitelist fechada de identificadores genéricos de tela (sem dados clínicos ou IDs de registros).
 */
enum class AllowedScreenKey(val key: String) {
    SUMMARY("summary"),
    HISTORY("history"),
    AGENDA("agenda"),
    SETTINGS("settings"),
    ABOUT("about"),
    EXPORT("export"),
    REFERENCES("references"),
    FACTORS_GUIDE("factors_guide"),
}

/**
 * Sanitizador estrito que bloqueia qualquer parâmetro fora da whitelist ou potencial PII/PHI.
 */
object AnalyticsSanitizer {

    private val ALLOWED_PARAM_KEYS = setOf("screen_key", "theme_mode", "language", "flavor")
    private val SAFE_VALUE_REGEX = Regex("^[a-z0-9_\\-]{1,32}$")

    fun sanitizeParams(rawParams: Map<String, String>): Map<String, String> {
        val sanitized = LinkedHashMap<String, String>()
        for ((key, value) in rawParams) {
            if (key !in ALLOWED_PARAM_KEYS) continue
            val normalized = value.trim().lowercase()
            if (normalized.contains("@") || !SAFE_VALUE_REGEX.matches(normalized)) continue
            sanitized[key] = normalized
        }
        return sanitized
    }
}

/**
 * Contrato mínimo de backend de analytics.
 * Propositalmente NÃO expõe `setUserId` nem APIs de publicidade/identificação de conta.
 */
interface AnalyticsBackend {
    fun setCollectionEnabled(enabled: Boolean)
    fun resetLocalData()
    fun logEvent(eventName: String, params: Map<String, String>)
}

/**
 * Implementação real sobre Firebase Analytics com proteção defensiva para builds sem
 * `google-services.json` (clones públicos) e revogação estrita de consentimento.
 */
@Singleton
class FirebaseAnalyticsBackend @Inject constructor(
    @ApplicationContext private val context: Context,
) : AnalyticsBackend {

    private fun resolveSdkOrNull(): FirebaseAnalytics? {
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                null
            } else {
                FirebaseAnalytics.getInstance(context)
            }
        }.getOrNull()
    }

    override fun setCollectionEnabled(enabled: Boolean) {
        val sdk = resolveSdkOrNull() ?: return
        runCatching {
            sdk.setConsent(
                mapOf(
                    FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to if (enabled) {
                        FirebaseAnalytics.ConsentStatus.GRANTED
                    } else {
                        FirebaseAnalytics.ConsentStatus.DENIED
                    },
                    FirebaseAnalytics.ConsentType.AD_STORAGE to FirebaseAnalytics.ConsentStatus.DENIED,
                    FirebaseAnalytics.ConsentType.AD_USER_DATA to FirebaseAnalytics.ConsentStatus.DENIED,
                    FirebaseAnalytics.ConsentType.AD_PERSONALIZATION to FirebaseAnalytics.ConsentStatus.DENIED,
                ),
            )
            sdk.setAnalyticsCollectionEnabled(enabled)
        }
    }

    override fun resetLocalData() {
        val sdk = resolveSdkOrNull() ?: return
        runCatching { sdk.resetAnalyticsData() }
    }

    override fun logEvent(eventName: String, params: Map<String, String>) {
        val sdk = resolveSdkOrNull() ?: return
        runCatching {
            val bundle = Bundle().apply {
                params.forEach { (k, v) -> putString(k, v) }
            }
            sdk.logEvent(eventName, bundle)
        }
    }
}

/**
 * Fachada principal de telemetria técnica agregada do Prostate Tracker.
 * - Inicia ATIVADA por padrão (`isOptInEnabled == true`) para estatísticas técnicas não clínicas.
 * - Mantém controle técnico `applyOptInState(false)` que desativa a coleta e limpa dados locais do SDK.
 * - Rejeita qualquer evento fora de `AllowedAnalyticsEvent` e sanitiza todos os parâmetros (zero PHI/PII/Google ID).
 */
@Singleton
class AnalyticsTracker @Inject constructor(
    private val backend: AnalyticsBackend,
) {
    private val optInEnabled = AtomicBoolean(true)

    val isOptInEnabled: Boolean
        get() = optInEnabled.get()

    fun applyOptInState(enabled: Boolean) {
        val previous = optInEnabled.getAndSet(enabled)
        backend.setCollectionEnabled(enabled)
        if (!enabled && previous) {
            backend.resetLocalData()
        }
    }

    fun trackScreenOpen(screen: AllowedScreenKey) {
        track(
            event = AllowedAnalyticsEvent.SCREEN_OPEN,
            params = mapOf(
                "screen_key" to screen.key,
                "flavor" to currentFlavorKey(),
            ),
        )
    }

    fun trackThemeChanged(themeModeKey: String) {
        track(
            event = AllowedAnalyticsEvent.THEME_CHANGED,
            params = mapOf(
                "theme_mode" to themeModeKey,
                "flavor" to currentFlavorKey(),
            ),
        )
    }

    fun trackLanguageChanged(languageTag: String) {
        track(
            event = AllowedAnalyticsEvent.LANGUAGE_CHANGED,
            params = mapOf(
                "language" to languageTag.replace('-', '_'),
                "flavor" to currentFlavorKey(),
            ),
        )
    }

    fun trackExportPdfTriggered() {
        track(
            event = AllowedAnalyticsEvent.EXPORT_PDF_TRIGGERED,
            params = mapOf("flavor" to currentFlavorKey()),
        )
    }

    internal fun track(
        event: AllowedAnalyticsEvent,
        params: Map<String, String> = emptyMap(),
    ) {
        if (!optInEnabled.get()) return
        val sanitized = AnalyticsSanitizer.sanitizeParams(params)
        backend.logEvent(event.eventName, sanitized)
    }

    private fun currentFlavorKey(): String =
        if (BuildConfig.CLINICAL_ENGINE_ENABLED) "personal" else "store_neutral"
}
