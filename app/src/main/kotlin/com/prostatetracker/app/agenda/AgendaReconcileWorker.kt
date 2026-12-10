package com.prostatetracker.app.agenda

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Worker leve enfileirado por `AgendaSystemEventsReceiver` após reboot,
 * atualização do app ou mudança de fuso/horário do dispositivo (`04` §3.3).
 */
@HiltWorker
class AgendaReconcileWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val agendaNotificationScheduler: AgendaNotificationScheduler,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        agendaNotificationScheduler.reconcileAllFromDatabase()
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "agenda_reconcile_system_events"

        fun buildRequest(): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<AgendaReconcileWorker>()
                .addTag(AgendaNotificationSchedulePlanner.WORK_TAG)
                .build()
    }
}
