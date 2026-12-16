package com.prostatetracker.core.security

import kotlinx.serialization.Serializable

/**
 * Modo de tema do aplicativo (claro, escuro ou seguir sistema).
 */
@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * Preferências e metadados de segurança persistidos em Jetpack DataStore cifrado via Google Tink AEAD.
 * `toString()` é redactado para impedir exposição acidental de e-mail ou chaves em logs.
 */
@Serializable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val languageTag: String = "pt-BR",
    val guidelineProfile: String = "BR_CONJUNTAS_2026",
    val biometricEnabled: Boolean = false,
    val lockTimeoutSeconds: Int = DEFAULT_LOCK_TIMEOUT_SECONDS,
    val syncEnabled: Boolean = false,
    val lastSyncEpochMillis: Long? = null,
    val googleAccountEmail: String? = null,
    val dbDekWrappedBase64: String? = null,
    val syncDekWrappedBase64: String? = null,
    val vaultSaltBase64: String? = null,
    val personalIndicatorEnabled: Boolean = false,
    val personalIndicatorThresholdNgMl: String? = null,
    // Preferências da Agenda e Notificações (Decisão D-B5 Opção A)
    val agendaClinicalSuggestionsEnabled: Boolean = DEFAULT_AGENDA_CLINICAL_SUGGESTIONS_ENABLED,
    val agendaNotificationsEnabled: Boolean = DEFAULT_AGENDA_NOTIFICATIONS_ENABLED,
    val agendaLeadDays: Int = DEFAULT_AGENDA_LEAD_DAYS,
    val agendaNotificationHour: Int = DEFAULT_AGENDA_NOTIFICATION_HOUR,
    val agendaNotificationMinute: Int = DEFAULT_AGENDA_NOTIFICATION_MINUTE,
    val agendaStrictLockscreenPrivacy: Boolean = DEFAULT_AGENDA_STRICT_LOCKSCREEN_PRIVACY,
    // Identidade causal estável por instalação (Bloco B.3.2 — Garantia G1; redactados no toString())
    val localInstallationDeviceId: String? = null,
    val localInstallationIdentityInitialized: Boolean = false,
    // Coleta de telemetria técnica agregada não clínica (Firebase Analytics — ativada por padrão, sem publicidade/PHI)
    val analyticsOptInEnabled: Boolean = DEFAULT_ANALYTICS_OPT_IN_ENABLED,
) {
    override fun toString(): String =
        "AppPreferences(themeMode=$themeMode, languageTag=$languageTag, guidelineProfile=$guidelineProfile, " +
            "biometricEnabled=$biometricEnabled, lockTimeoutSeconds=$lockTimeoutSeconds, syncEnabled=$syncEnabled, " +
            "personalIndicatorEnabled=$personalIndicatorEnabled, " +
            "agendaClinicalSuggestionsEnabled=$agendaClinicalSuggestionsEnabled, " +
            "agendaNotificationsEnabled=$agendaNotificationsEnabled, " +
            "analyticsOptInEnabled=$analyticsOptInEnabled)"

    companion object {
        const val DEFAULT_LOCK_TIMEOUT_SECONDS = 60
        const val DEFAULT_AGENDA_CLINICAL_SUGGESTIONS_ENABLED = true
        const val DEFAULT_AGENDA_NOTIFICATIONS_ENABLED = false
        const val DEFAULT_AGENDA_LEAD_DAYS = 7
        const val DEFAULT_AGENDA_NOTIFICATION_HOUR = 9
        const val DEFAULT_AGENDA_NOTIFICATION_MINUTE = 0
        const val DEFAULT_AGENDA_STRICT_LOCKSCREEN_PRIVACY = true
        const val DEFAULT_ANALYTICS_OPT_IN_ENABLED = true
    }
}
