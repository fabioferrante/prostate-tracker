package com.prostatetracker.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.prostatetracker.app.agenda.AgendaNotificationChannels
import com.prostatetracker.app.flavor.AgendaCapabilities
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ProstateTrackerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var agendaCapabilities: AgendaCapabilities

    override fun onCreate() {
        super.onCreate()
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
