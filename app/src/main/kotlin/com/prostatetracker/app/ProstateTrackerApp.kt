package com.prostatetracker.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.prostatetracker.app.agenda.AgendaNotificationChannels
import com.prostatetracker.app.analytics.AnalyticsTracker
import com.prostatetracker.app.flavor.AgendaCapabilities
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ProstateTrackerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var agendaCapabilities: AgendaCapabilities

    @Inject
    lateinit var analyticsTracker: AnalyticsTracker

    override fun onCreate() {
        super.onCreate()
        // Ativa telemetria técnica agregada por padrão (sem publicidade, sem dados clínicos e sem conta Google).
        // Quando google-services.json não está presente, o backend opera de forma segura em modo no-op.
        analyticsTracker.applyOptInState(true)
        AgendaNotificationChannels.ensureChannelsCreated(
            context = this,
            agendaCapabilities = agendaCapabilities,
        )
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
