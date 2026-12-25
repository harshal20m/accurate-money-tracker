package com.androidwalesir.accuratemoneytracker

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.filter
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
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

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltAndroidApp
class App : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var scheduler: WorkScheduler
    @Inject lateinit var prefs: UserPrefsRepository

    @Inject lateinit var reminders: DailyReminderScheduler
    @Inject lateinit var filler: com.androidwalesir.accuratemoneytracker.data.repo.FxFiller
    @Inject lateinit var transactions: com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        // First, so even a crash while the app starts leaves a report.
        com.androidwalesir.accuratemoneytracker.core.crash.CrashReports.install(this)
        super.onCreate()
        fontScale = resources.configuration.fontScale
        Notifications.createChannels(inAppLanguage())
        scheduler.onAppStart()
        // Schedule or cancel the optional reference-rate refresh when the setting changes.
        appScope.launch {
            prefs.prefs.map { it.fxOnlineEnabled }.distinctUntilChanged().collect { on ->
                scheduler.setFxEnabled(on)
            }
        }
        // The GitHub edition looks for new versions, unless the user turned that off.
        if (BuildConfig.UPDATES) appScope.launch {
            prefs.prefs.map { it.updates.enabled }.distinctUntilChanged().collect { on ->
                val age = System.currentTimeMillis() - prefs.prefs.first().updates.checkedAt
                scheduler.setUpdateChecks(on, stale = age !in 0..UPDATE_CHECK_AGE_MS)
            }
        }
        // Entries in another currency get their value as soon as they appear, wherever they come from.
        appScope.launch {
            prefs.prefs.map { p -> p.baseCurrency?.code?.takeIf { p.fxOnlineEnabled } }.distinctUntilChanged()
                .flatMapLatest { base -> if (base == null) flowOf(emptyList()) else transactions.observeUnconverted(base).map { l -> l.map { it.id } } }
                .distinctUntilChanged().filter { it.isNotEmpty() }
                .collect {
                    try { if (filler.fill() > 0) scheduler.checkBudgetsSoon() } catch (_: java.io.IOException) { scheduler.convertWhenOnline() }
                }
        }
        // The widgets wear the app's look and follow its region.
        appScope.launch {
            prefs.prefs.map { listOf(it.design, it.theme, it.dynamicColor, it.region) }.distinctUntilChanged().drop(1).collect { scheduler.refreshWidgets() }
        }
        // Only with a widget: it would open the database at every start for nothing.
        appScope.launch {
            com.androidwalesir.accuratemoneytracker.widget.NewDayReceiver.placed
                .flatMapLatest { if (it) com.androidwalesir.accuratemoneytracker.widget.Widgets.changes(this@App) else kotlinx.coroutines.flow.emptyFlow() }
                .collect { scheduler.refreshWidgets() }
        }
        appScope.launch { com.androidwalesir.accuratemoneytracker.widget.NewDayReceiver.catchUp(this@App) }
        // Sets, moves or cancels the daily reminder's alarm (also at start, in case it was lost).
        appScope.launch { prefs.prefs.map { it.reminder }.distinctUntilChanged().collect(reminders::schedule) }
    }

    /** What has room in a widget depends on the phone's text size. */
    private var fontScale = 0f

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.fontScale == fontScale) return
        fontScale = newConfig.fontScale
        com.androidwalesir.accuratemoneytracker.widget.Widgets.languageChanged.tryEmit(Unit)
        scheduler.refreshWidgets()
    }

    private companion object { const val UPDATE_CHECK_AGE_MS = 6 * 60 * 60 * 1000L }
}
