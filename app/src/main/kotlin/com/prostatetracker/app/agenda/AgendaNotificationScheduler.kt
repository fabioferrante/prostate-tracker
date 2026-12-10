package com.prostatetracker.app.agenda

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.core.data.agenda.toDomain
import com.prostatetracker.core.data.repository.PatientRepository
import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.database.dao.AgendaDao
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.sync.PostSyncAgendaReconciler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ação determinística produzida pelo planejador puro de agendamentos locais.
 */
data class ScheduledTriggerPlan(
    val uniqueWorkName: String,
    val eventId: String,
    val triggerType: String,
    val triggerDateIso: String,
    val triggerAtEpochMs: Long,
    val delayMs: Long,
)

data class AgendaSchedulePlan(
    val cancelAllByTag: Boolean = false,
    val workNamesToCancel: Set<String> = emptySet(),
    val triggersToEnqueue: List<ScheduledTriggerPlan> = emptyList(),
)

/**
 * Planejador 100% puro e determinístico (JVM-testável) para projeção de `AgendaEvent`
 * em chaves únicas do `WorkManager` (`04-notificacoes-e-workmanager.md` §3.2).
 */
object AgendaNotificationSchedulePlanner {

    const val WORK_TAG = "agenda_notification"
    const val KEY_EVENT_ID = "eventId"
    const val KEY_TRIGGER_TYPE = "triggerType"
    const val KEY_TRIGGER_DATE_ISO = "triggerDateIso"

    const val TRIGGER_LEAD = "LEAD"
    const val TRIGGER_DAY = "DAY"
    const val TRIGGER_SNOOZE = "SNOOZE"

    fun leadWorkName(eventId: String): String = "agenda_notif_${eventId}_lead"
    fun dayWorkName(eventId: String): String = "agenda_notif_${eventId}_day"
    fun snoozeWorkName(eventId: String): String = "agenda_notif_${eventId}_snooze"

    fun allWorkNamesFor(eventId: String): Set<String> = linkedSetOf(
        leadWorkName(eventId),
        dayWorkName(eventId),
        snoozeWorkName(eventId),
    )

    fun buildWorkDataMap(plan: ScheduledTriggerPlan): Map<String, String> = mapOf(
        KEY_EVENT_ID to plan.eventId,
        KEY_TRIGGER_TYPE to plan.triggerType,
        KEY_TRIGGER_DATE_ISO to plan.triggerDateIso,
    )

    fun planForAllEvents(
        events: List<AgendaEvent>,
        preferences: AppPreferences,
        agendaCapabilities: AgendaCapabilities,
        isOncologyBlocked: Boolean,
        nowEpochMs: Long,
        zoneId: ZoneId,
        dispatchedTriggerKeysByEventId: Map<String, String?> = emptyMap(),
    ): AgendaSchedulePlan {
        if (!preferences.agendaNotificationsEnabled) {
            return AgendaSchedulePlan(cancelAllByTag = true)
        }

        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val preferredTime = LocalTime.of(
            preferences.agendaNotificationHour.coerceIn(0, 23),
            preferences.agendaNotificationMinute.coerceIn(0, 59),
        )
        val leadDays = preferences.agendaLeadDays.coerceAtLeast(0)

        val toCancel = LinkedHashSet<String>()
        val toEnqueue = ArrayList<ScheduledTriggerPlan>()

        for (event in events) {
            val blockedByFlavor = event.origin == AgendaEventOrigin.CLINICAL_SUGGESTION &&
                !agendaCapabilities.isClinicalSuggestionsEnabled
            val blockedByOncology = event.origin == AgendaEventOrigin.CLINICAL_SUGGESTION &&
                isOncologyBlocked
            val isNotifiableStatus = event.status == AgendaEventStatus.SCHEDULED ||
                event.status == AgendaEventStatus.SNOOZED

            if (event.deletedAtEpochMs != null ||
                !event.notificationEnabled ||
                !isNotifiableStatus ||
                blockedByFlavor ||
                blockedByOncology
            ) {
                toCancel.addAll(allWorkNamesFor(event.id))
                continue
            }

            val lastDispatchedKey = dispatchedTriggerKeysByEventId[event.id]

            when (event.status) {
                AgendaEventStatus.SNOOZED -> {
                    // Enquanto adiado, apenas _snooze fica ativo; _lead e _day são cancelados
                    toCancel.add(leadWorkName(event.id))
                    toCancel.add(dayWorkName(event.id))

                    val snoozeAt = event.snoozedUntilEpochMs
                    if (snoozeAt == null) {
                        toCancel.add(snoozeWorkName(event.id))
                    } else {
                        val triggerDateIso = Instant.ofEpochMilli(snoozeAt)
                            .atZone(zoneId)
                            .toLocalDate()
                            .toString()
                        val triggerKey = AgendaNotificationContentPolicy.buildTriggerKey(
                            eventId = event.id,
                            triggerType = TRIGGER_SNOOZE,
                            triggerDateIso = triggerDateIso,
                        )
                        if (lastDispatchedKey == triggerKey) {
                            toCancel.add(snoozeWorkName(event.id))
                        } else {
                            val delayMs = (snoozeAt - nowEpochMs).coerceAtLeast(0L)
                            toEnqueue.add(
                                ScheduledTriggerPlan(
                                    uniqueWorkName = snoozeWorkName(event.id),
                                    eventId = event.id,
                                    triggerType = TRIGGER_SNOOZE,
                                    triggerDateIso = triggerDateIso,
                                    triggerAtEpochMs = snoozeAt,
                                    delayMs = delayMs,
                                ),
                            )
                        }
                    }
                }

                AgendaEventStatus.SCHEDULED -> {
                    toCancel.add(snoozeWorkName(event.id))
                    val scheduledDate = event.scheduledDate
                    if (scheduledDate == null || scheduledDate.isBefore(today)) {
                        // Política anti-spam: eventos vencidos (scheduledDate < today) não agendam notificações
                        toCancel.add(leadWorkName(event.id))
                        toCancel.add(dayWorkName(event.id))
                        continue
                    }

                    // 1. Gatilho de antecedência (_lead) com guarda skipLead()
                    if (leadDays > 0) {
                        val leadDate = scheduledDate.minusDays(leadDays.toLong())
                        val leadTriggerAtEpochMs = leadDate
                            .atTime(preferredTime)
                            .atZone(zoneId)
                            .toInstant()
                            .toEpochMilli()
                        val leadKey = AgendaNotificationContentPolicy.buildTriggerKey(
                            eventId = event.id,
                            triggerType = TRIGGER_LEAD,
                            triggerDateIso = leadDate.toString(),
                        )
                        if (leadTriggerAtEpochMs <= nowEpochMs || lastDispatchedKey == leadKey) {
                            // skipLead(): não dispara antecedência no passado nem reenvia já entregue
                            toCancel.add(leadWorkName(event.id))
                        } else {
                            toEnqueue.add(
                                ScheduledTriggerPlan(
                                    uniqueWorkName = leadWorkName(event.id),
                                    eventId = event.id,
                                    triggerType = TRIGGER_LEAD,
                                    triggerDateIso = leadDate.toString(),
                                    triggerAtEpochMs = leadTriggerAtEpochMs,
                                    delayMs = leadTriggerAtEpochMs - nowEpochMs,
                                ),
                            )
                        }
                    } else {
                        toCancel.add(leadWorkName(event.id))
                    }

                    // 2. Gatilho no dia agendado (_day)
                    val dayTriggerAtEpochMs = scheduledDate
                        .atTime(preferredTime)
                        .atZone(zoneId)
                        .toInstant()
                        .toEpochMilli()
                    val dayKey = AgendaNotificationContentPolicy.buildTriggerKey(
                        eventId = event.id,
                        triggerType = TRIGGER_DAY,
                        triggerDateIso = scheduledDate.toString(),
                    )
                    if (dayTriggerAtEpochMs <= nowEpochMs || lastDispatchedKey == dayKey) {
                        toCancel.add(dayWorkName(event.id))
                    } else {
                        toEnqueue.add(
                            ScheduledTriggerPlan(
                                uniqueWorkName = dayWorkName(event.id),
                                eventId = event.id,
                                triggerType = TRIGGER_DAY,
                                triggerDateIso = scheduledDate.toString(),
                                triggerAtEpochMs = dayTriggerAtEpochMs,
                                delayMs = dayTriggerAtEpochMs - nowEpochMs,
                            ),
                        )
                    }
                }

                else -> {
                    toCancel.addAll(allWorkNamesFor(event.id))
                }
            }
        }

        return AgendaSchedulePlan(
            cancelAllByTag = false,
            workNamesToCancel = toCancel,
            triggersToEnqueue = toEnqueue,
        )
    }
}

/**
 * Projetor determinístico de eventos da Agenda do Room para `WorkManager`.
 * Implementa `PostSyncAgendaReconciler` para reconciliar automaticamente após sync/restauração E2EE.
 */
@Singleton
class AgendaNotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val agendaDao: AgendaDao,
    private val patientRepository: PatientRepository,
    private val preferencesRepository: PreferencesRepository,
    private val agendaCapabilities: AgendaCapabilities,
) : PostSyncAgendaReconciler {

    override suspend fun onPostSyncReconcile() {
        reconcileAllFromDatabase()
    }

    suspend fun reconcileAllFromDatabase(
        clock: Clock = Clock.systemDefaultZone(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val prefs = preferencesRepository.currentPreferences()
        if (!prefs.agendaNotificationsEnabled) {
            workManager.cancelAllWorkByTag(AgendaNotificationSchedulePlanner.WORK_TAG)
            return
        }

        val profile = patientRepository.getPrimaryProfile()
        val isOncologyBlocked = profile?.hasAnyOncologyTrigger == true
        val allEntities = agendaDao.getAllIncludingDeletedForSync()
        val allEvents = allEntities.map { it.toDomain() }

        val dispatchKeys = HashMap<String, String?>(allEvents.size)
        for (event in allEvents) {
            if (event.status == AgendaEventStatus.SCHEDULED || event.status == AgendaEventStatus.SNOOZED) {
                dispatchKeys[event.id] = agendaDao.getLocalDispatch(event.id)?.lastNotifiedTriggerKey
            }
        }

        val plan = AgendaNotificationSchedulePlanner.planForAllEvents(
            events = allEvents,
            preferences = prefs,
            agendaCapabilities = agendaCapabilities,
            isOncologyBlocked = isOncologyBlocked,
            nowEpochMs = clock.millis(),
            zoneId = zoneId,
            dispatchedTriggerKeysByEventId = dispatchKeys,
        )

        if (plan.cancelAllByTag) {
            workManager.cancelAllWorkByTag(AgendaNotificationSchedulePlanner.WORK_TAG)
            return
        }

        for (workName in plan.workNamesToCancel) {
            workManager.cancelUniqueWork(workName)
        }

        for (trigger in plan.triggersToEnqueue) {
            val workData = Data.Builder()
                .putString(AgendaNotificationSchedulePlanner.KEY_EVENT_ID, trigger.eventId)
                .putString(AgendaNotificationSchedulePlanner.KEY_TRIGGER_TYPE, trigger.triggerType)
                .putString(AgendaNotificationSchedulePlanner.KEY_TRIGGER_DATE_ISO, trigger.triggerDateIso)
                .build()

            val request = OneTimeWorkRequestBuilder<AgendaNotificationWorker>()
                .setInitialDelay(trigger.delayMs, TimeUnit.MILLISECONDS)
                .setInputData(workData)
                .addTag(AgendaNotificationSchedulePlanner.WORK_TAG)
                .build()

            workManager.enqueueUniqueWork(
                trigger.uniqueWorkName,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    fun cancelAllAgendaNotifications() {
        runCatching {
            WorkManager.getInstance(context)
                .cancelAllWorkByTag(AgendaNotificationSchedulePlanner.WORK_TAG)
        }
    }

    fun cancelForEvent(eventId: String) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            AgendaNotificationSchedulePlanner.allWorkNamesFor(eventId).forEach { workName ->
                workManager.cancelUniqueWork(workName)
            }
        }
    }
}
