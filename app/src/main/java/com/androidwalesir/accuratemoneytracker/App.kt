package com.androidwalesir.accuratemoneytracker

import com.androidwalesir.accuratemoneytracker.notification.DailyReminderScheduler
import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class App : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var scheduler: WorkScheduler
    @Inject lateinit var prefs: UserPrefsRepository

    @Inject lateinit var reminders: DailyReminderScheduler

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scheduler.onAppStart()
        // Schedule or cancel the optional reference-rate refresh when the setting changes.
        appScope.launch {
            prefs.prefs.map { it.fxOnlineEnabled }.distinctUntilChanged().collect { on ->
                scheduler.setFxEnabled(on)
            }
        }
        // Sets, moves or cancels the daily reminder's alarm (also at start, in case it was lost).
        appScope.launch { prefs.prefs.map { it.reminder }.distinctUntilChanged().collect(reminders::schedule) }
    }
}
