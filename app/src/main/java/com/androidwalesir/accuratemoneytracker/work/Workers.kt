package com.androidwalesir.accuratemoneytracker.work

import com.androidwalesir.accuratemoneytracker.update.AppUpdates
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.androidwalesir.accuratemoneytracker.backup.CloudBackupWorker
import com.androidwalesir.accuratemoneytracker.data.repo.FxRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Recurring entries, budget alerts and summaries. Runs daily, and when the app is first opened on a day. */
@HiltWorker
class DailyWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tasks: BackgroundTasks,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { tasks.runDaily() }.fold({ Result.success() }, { Result.retry() })
}

/** Checks budgets after a transaction is saved. */
@HiltWorker
class BudgetCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tasks: BackgroundTasks,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { tasks.checkBudgets() }.fold({ Result.success() }, { Result.failure() })
}

/** Re-renders home screen widgets after data changes. */
@HiltWorker
class WidgetWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        runCatching { com.androidwalesir.accuratemoneytracker.widget.Widgets.updateAll(applicationContext) }
            .fold({ Result.success() }, { Result.failure() })
}

/** The evening habit nudge; reschedules itself for the next evening. */
@HiltWorker
class HabitNudgeWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tasks: BackgroundTasks,
    private val scheduler: WorkScheduler,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { tasks.nudgeHabits() }
        scheduler.scheduleHabitNudge(replace = true)
        return Result.success()
    }
}

/** Refreshes the optional ECB reference rates (only scheduled while the setting is on). */
@HiltWorker
class FxRatesWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val fx: FxRepository,
    private val filler: com.androidwalesir.accuratemoneytracker.data.repo.FxFiller,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        fx.refresh(); filler.fill(); Result.success()
    } catch (e: IOException) {
        android.util.Log.w("FxRatesWorker", "Reference rate refresh failed", e)
        if (runAttemptCount < 6) Result.retry() else Result.failure()
    }
}

/** Looks for a new version of the GitHub edition. */
@HiltWorker
class UpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val updates: AppUpdates,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        updates.checkAndTell(); Result.success()
    } catch (_: IOException) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

/** All WorkManager scheduling in one place. Inexact, battery-friendly; no exact alarms. */
@Singleton
class WorkScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val wm get() = WorkManager.getInstance(context)

    /** The day the app was last opened on, since the process started. */
    private var openedOn: java.time.LocalDate? = null

    /** The process started, maybe only for a widget at midnight: no reminders now, just the daily routine. */
    fun onAppStart() {
        wm.enqueueUniquePeriodicWork(
            "daily", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build(),
        )
        scheduleHabitNudge()
    }

    /** The app is on screen: catch up once a day, so recurring entries due [today] are there when it opens. */
    fun onAppOpened(today: java.time.LocalDate) {
        if (today == openedOn) return
        openedOn = today
        catchUp()
    }

    /** The daily work right now: an entry that is due today, from a rule just saved or restored, appears at once. */
    fun catchUp() {
        wm.enqueueUniqueWork("daily-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<DailyWorker>().build())
    }

    private companion object {
        const val NUDGE_HOUR = 20
    }

    /** Widgets redraw shortly after a change; rapid changes collapse into one update. */
    fun refreshWidgets() {
        wm.enqueueUniqueWork(
            "widgets", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetWorker>().setInitialDelay(1, TimeUnit.SECONDS).build(),
        )
    }

    /**
     * Inexact one-shot work at about 20:00 local time. Rescheduled by the worker itself, so the time
     * follows daylight saving changes (a 24 h periodic request would drift).
     */
    fun scheduleHabitNudge(replace: Boolean = false) {
        val now = java.time.ZonedDateTime.now()
        var at = now.toLocalDate().atTime(NUDGE_HOUR, 0).atZone(now.zone)
        if (!at.isAfter(now.plusMinutes(1))) at = at.plusDays(1)
        val delay = java.time.Duration.between(now, at).toMinutes()
        wm.enqueueUniqueWork(
            "habit-nudge", if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<HabitNudgeWorker>().setInitialDelay(delay, TimeUnit.MINUTES).build(),
        )
    }

    fun checkBudgetsSoon() {
        wm.enqueueUniqueWork(
            "budget-check", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BudgetCheckWorker>().setInitialDelay(2, TimeUnit.SECONDS).build(),
        )
        refreshWidgets()
    }

    /** Daily, and soon after opening the app when the last check is [stale]. */
    fun setUpdateChecks(on: Boolean, stale: Boolean) {
        if (!on) { wm.cancelUniqueWork("updates"); wm.cancelUniqueWork("updates-now"); return }
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork(
            "updates", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).setConstraints(network).build(),
        )
        if (stale) wm.enqueueUniqueWork("updates-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(network).build())
    }

    /** Entries wait for a rate and there was no internet. */
    fun convertWhenOnline() {
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniqueWork(
            "fx-now", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<FxRatesWorker>().setConstraints(network).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build(),
        )
    }

    fun setFxEnabled(on: Boolean) {
        if (!on) {
            wm.cancelUniqueWork("fx"); wm.cancelUniqueWork("fx-now"); return
        }
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork(
            "fx", ExistingPeriodicWorkPolicy.KEEP,
            // KEEP: re-enabling or restarting the app doesn't trigger extra downloads. A new periodic
            // request runs right away, so turning the setting on fetches rates once.
            PeriodicWorkRequestBuilder<FxRatesWorker>(1, TimeUnit.DAYS).setConstraints(network)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build(),
        )
    }

    /**
     * Google Drive backup. UPDATE keeps the schedule's phase when only the settings change; the first
     * run waits one period because turning it on already uploaded once.
     */
    fun setCloudBackup(on: Boolean, weekly: Boolean, wifiOnly: Boolean) {
        if (!on) { wm.cancelUniqueWork("cloud-backup"); return }
        val days = if (weekly) 7L else 1L
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        wm.enqueueUniquePeriodicWork(
            "cloud-backup", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<CloudBackupWorker>(days, TimeUnit.DAYS).setConstraints(constraints)
                .setInitialDelay(days, TimeUnit.DAYS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES).build(),
        )
    }
}
