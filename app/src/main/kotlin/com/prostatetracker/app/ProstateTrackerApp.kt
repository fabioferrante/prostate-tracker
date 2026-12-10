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
        // Garante coleta estritamente desativada na inicialização até confirmação de opt-in persistido.
        analyticsTracker.applyOptInState(false)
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
