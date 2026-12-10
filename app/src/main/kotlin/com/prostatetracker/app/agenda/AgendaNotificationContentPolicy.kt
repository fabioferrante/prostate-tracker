package com.prostatetracker.app.agenda

import androidx.core.app.NotificationCompat
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import java.util.Locale

/**
 * Conteúdo 100% neutro e livre de PHI para exibição em notificações locais da Agenda.
 */
data class AgendaNotificationPayload(
    val channelId: String,
    val title: String,
    val body: String,
    val lockscreenVisibility: Int,
)

/**
 * Política pura e testável de conteúdo de notificações da Agenda (`04` §2.3 / `TB-028`).
 *
 * Regras absolutas:
 * - ZERO PHI no título, corpo ou `WorkData` (sem PSA, nome, resultado, sintoma, PI-RADS,
 *   medicação, título livre do usuário, notas ou termos oncológicos).
 * - Respeita `strictLockscreenPrivacy`: quando ativo, utiliza `VISIBILITY_SECRET` e texto
 *   genérico que oculta até a categoria do aviso.
 */
object AgendaNotificationContentPolicy {

    const val EXTRA_OPEN_AGENDA = "com.prostatetracker.app.extra.OPEN_AGENDA"

    fun buildPayload(
        origin: AgendaEventOrigin,
        strictLockscreenPrivacy: Boolean,
        locale: Locale,
        clinicalChannelAllowed: Boolean = true,
    ): AgendaNotificationPayload {
        val isPortuguese = locale.language.equals("pt", ignoreCase = true)
        val title = "Prostate Tracker"

        val channelId = if (origin == AgendaEventOrigin.CLINICAL_SUGGESTION && clinicalChannelAllowed) {
            AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS
        } else {
            AgendaNotificationChannels.CHANNEL_MANUAL_REMINDERS
        }

        if (strictLockscreenPrivacy) {
            return AgendaNotificationPayload(
                channelId = channelId,
                title = title,
                body = if (isPortuguese) {
                    "Novo aviso no Prostate Tracker."
                } else {
                    "New notice in Prostate Tracker."
                },
                lockscreenVisibility = NotificationCompat.VISIBILITY_SECRET,
            )
        }

        val body = when (origin) {
            AgendaEventOrigin.CLINICAL_SUGGESTION -> if (isPortuguese) {
                "Você tem um acompanhamento programado no Prostate Tracker."
            } else {
                "You have a scheduled follow-up in Prostate Tracker."
            }
            AgendaEventOrigin.PHYSICIAN_DEFINED_DATE,
            AgendaEventOrigin.MANUAL_REMINDER,
            -> if (isPortuguese) {
                "Você tem um lembrete pessoal no Prostate Tracker."
            } else {
                "You have a personal reminder in Prostate Tracker."
            }
        }

        return AgendaNotificationPayload(
            channelId = channelId,
            title = title,
            body = body,
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE,
        )
    }

    fun buildTriggerKey(
        eventId: String,
        triggerType: String,
        triggerDateIso: String,
    ): String = "$eventId:$triggerType:$triggerDateIso"
}
