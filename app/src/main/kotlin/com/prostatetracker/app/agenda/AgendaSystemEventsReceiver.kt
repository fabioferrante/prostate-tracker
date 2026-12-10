package com.prostatetracker.app.agenda

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager

/**
 * Receiver leve (`android:directBootAware="false"`) que valida estritamente `intent.action`
 * contra allow-list de eventos de sistema e enfileira `AgendaReconcileWorker` com
 * `ExistingWorkPolicy.KEEP`, sem nunca acessar Room na main thread (`04` §2.1 e §3.3).
 */
class AgendaSystemEventsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                AgendaReconcileWorker.UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                AgendaReconcileWorker.buildRequest(),
            )
        }
    }

    companion object {
        val ALLOWED_ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
        )
    }
}
