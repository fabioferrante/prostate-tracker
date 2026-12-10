package com.prostatetracker.app.agenda

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.prostatetracker.app.MainActivity
import com.prostatetracker.app.R
import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.core.data.agenda.AgendaRepository
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.database.entity.AgendaLocalDispatchEntity
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.Locale

/**
 * Worker de disparo de notificações locais da Agenda (`04-notificacoes-e-workmanager.md` §1 e §3).
 *
 * - Revalida integralmente o estado atual no Room criptografado antes de notificar.
 * - Payload de entrada contém apenas `eventId`, `triggerType` e `triggerDateIso` (zero PHI).
 * - Publica notificação com texto 100% neutro e EXCLUSIVAMENTE a ação "Abrir aplicativo"
 *   (`D-B4` Opção B — zero ação de Snooze direto na notificação).
 */
@HiltWorker
class AgendaNotificationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val agendaDao: AgendaDao,
    private val agendaRepository: AgendaRepository,
    private val patientRepository: PatientRepository,
    private val preferencesRepository: PreferencesRepository,
    private val agendaCapabilities: AgendaCapabilities,
    private val agendaNotificationScheduler: AgendaNotificationScheduler,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString(AgendaNotificationSchedulePlanner.KEY_EVENT_ID)
            ?.takeIf { it.isNotBlank() } ?: return Result.success()
        val triggerType = inputData.getString(AgendaNotificationSchedulePlanner.KEY_TRIGGER_TYPE)
            ?.takeIf { it.isNotBlank() } ?: return Result.success()
        val triggerDateIso = inputData.getString(AgendaNotificationSchedulePlanner.KEY_TRIGGER_DATE_ISO)
            ?.takeIf { it.isNotBlank() } ?: return Result.success()

        val prefs = preferencesRepository.currentPreferences()
        if (!prefs.agendaNotificationsEnabled) {
            return Result.success()
        }

        val event = agendaRepository.getEventById(eventId) ?: return Result.success()
        if (event.deletedAtEpochMs != null || !event.notificationEnabled) {
            return Result.success()
        }
        if (event.status != AgendaEventStatus.SCHEDULED && event.status != AgendaEventStatus.SNOOZED) {
            return Result.success()
        }

        if (event.origin == AgendaEventOrigin.CLINICAL_SUGGESTION) {
            if (!agendaCapabilities.isClinicalSuggestionsEnabled) {
                return Result.success()
            }
            val profile = patientRepository.getPrimaryProfile()
            if (profile?.hasPriorProstateCancerDiagnosis == true || profile?.hasAnyOncologyTrigger == true) {
                return Result.success()
            }
        }

        // Retorno automático SNOOZED -> SCHEDULED quando o gatilho de snooze dispara
        var returnedFromSnooze = false
        if (triggerType == AgendaNotificationSchedulePlanner.TRIGGER_SNOOZE &&
            event.status == AgendaEventStatus.SNOOZED
        ) {
            runCatching {
                val deviceId = preferencesRepository.requireValidLocalDeviceId()
                agendaRepository.returnSnoozedToScheduled(
                    eventId = event.id,
                    actor = AgendaTransitionActor.SYSTEM_CLOCK,
                    deviceId = deviceId,
                )
                returnedFromSnooze = true
            }
        }

        val triggerKey = AgendaNotificationContentPolicy.buildTriggerKey(
            eventId = event.id,
            triggerType = triggerType,
            triggerDateIso = triggerDateIso,
        )
        val existingDispatch = agendaDao.getLocalDispatch(event.id)
        if (existingDispatch?.lastNotifiedTriggerKey == triggerKey) {
            if (returnedFromSnooze) {
                agendaNotificationScheduler.reconcileAllFromDatabase()
            }
            return Result.success()
        }

        AgendaNotificationChannels.ensureChannelsCreated(applicationContext, agendaCapabilities)

        val locale = Locale.forLanguageTag(prefs.languageTag.ifBlank { Locale.getDefault().toLanguageTag() })
        val payload = AgendaNotificationContentPolicy.buildPayload(
            origin = event.origin,
            strictLockscreenPrivacy = prefs.agendaStrictLockscreenPrivacy,
            locale = locale,
            clinicalChannelAllowed = agendaCapabilities.isClinicalSuggestionsEnabled,
        )

        if (canPostNotifications()) {
            val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AgendaNotificationContentPolicy.EXTRA_OPEN_AGENDA, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                event.id.hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            // D-B4 Opção B: EXCLUSIVAMENTE a ação "Abrir aplicativo" — ZERO ação de Snooze na notificação
            val openAppLabel = applicationContext.getString(R.string.agenda_notif_action_open_app)
            val notification = NotificationCompat.Builder(applicationContext, payload.channelId)
                .setSmallIcon(R.drawable.ic_stat_agenda)
                .setContentTitle(payload.title)
                .setContentText(payload.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(payload.lockscreenVisibility)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, openAppLabel, pendingIntent)
                .build()

            NotificationManagerCompat.from(applicationContext).notify(
                event.id.hashCode(),
                notification,
            )

            agendaDao.upsertLocalDispatch(
                AgendaLocalDispatchEntity(
                    eventId = event.id,
                    lastNotifiedTriggerKey = triggerKey,
                    lastNotifiedAtMs = System.currentTimeMillis(),
                ),
            )
        }

        if (returnedFromSnooze) {
            agendaNotificationScheduler.reconcileAllFromDatabase()
        }

        return Result.success()
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
    }
}
