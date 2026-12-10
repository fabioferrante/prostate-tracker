package com.prostatetracker.app.agenda

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.prostatetracker.app.R
import com.prostatetracker.app.flavor.AgendaCapabilities

/**
 * Registro de canais de notificação locais da Agenda (`04-notificacoes-e-workmanager.md` §2.2).
 *
 * - `pt_agenda_clinical_followups`: criado SOMENTE quando `agendaCapabilities.isClinicalSuggestionsEnabled == true`
 *   (flavor `personal`).
 * - `pt_agenda_manual_reminders`: criado em ambos os flavors (`personal` e `storeNeutral`).
 */
object AgendaNotificationChannels {

    const val CHANNEL_CLINICAL_FOLLOWUPS = "pt_agenda_clinical_followups"
    const val CHANNEL_MANUAL_REMINDERS = "pt_agenda_manual_reminders"

    fun ensureChannelsCreated(
        context: Context,
        agendaCapabilities: AgendaCapabilities,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val manualChannel = NotificationChannel(
            CHANNEL_MANUAL_REMINDERS,
            context.getString(R.string.agenda_notif_channel_manual_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.agenda_notif_channel_manual_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(manualChannel)

        if (agendaCapabilities.isClinicalSuggestionsEnabled) {
            val clinicalChannel = NotificationChannel(
                CHANNEL_CLINICAL_FOLLOWUPS,
                context.getString(R.string.agenda_notif_channel_clinical_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.agenda_notif_channel_clinical_desc)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(clinicalChannel)
        }
    }
}
