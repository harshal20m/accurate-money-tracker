package com.androidwalesir.accuratemoneytracker.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.edit
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Takes the widgets into the new day. A widget is only a picture the app drew: after midnight "Today" goes on showing
 * yesterday until the app draws again, and many phones stop apps they think nobody needs. So there are three ways into
 * the new day, and each works without the others:
 * - alarms at midnight ([arm]);
 * - the system's own hourly call (`updatePeriodMillis` of the widgets), which stays even when the app's alarms are lost;
 * - every start of the app's process, whatever it was for ([catchUp]).
 * Each draws at once, while Android lets the app run: a job for later is what a phone holds back.
 */
class NewDayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_NEW_DAY && intent.action !in CLOCK) return
        if (intent.action == ACTION_NEW_DAY) alarmCame = true
        if (!arm(context)) return
        Widgets.newDay.tryEmit(Unit)
        // The second alarm of the night has nothing left to do.
        if (intent.action == ACTION_NEW_DAY && Widgets.drawnToday(context)) return
        val done = goAsync()
        Widgets.scope.launch { try { Widgets.draw(context, limitMs = Widgets.BROADCAST_MS) } finally { done?.finish() } }
    }

    companion object {
        private const val ACTION_NEW_DAY = "com.androidwalesir.accuratemoneytracker.NEW_DAY"
        private const val WINDOW_MS = 10 * 60 * 1000L
        private const val EXPECTED = "expected"
        /** A sleeping phone may hold an alarm back for an hour. Later than this, it was lost. */
        private const val LOST_MS = 2 * 60 * 60 * 1000L
        private const val STARTED_MS = 10 * 60 * 1000L
        private val CLOCK = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)

        @Volatile private var overdue = false
        @Volatile private var alarmCame = false

        /** The phone stopped the app and its alarm with it, so the widgets stayed on an earlier day until now. */
        val wasStopped: Boolean get() = overdue && !alarmCame

        /** Whether there's a widget on the home screen, as far as [arm] has seen. */
        val placed = MutableStateFlow(false)

        /** The user was told, so once is enough. */
        fun told() { overdue = false }

        private fun alarm(context: Context, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, NewDayReceiver::class.java).setAction(ACTION_NEW_DAY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Sets the alarms for the next midnight if there is a widget to refresh, and says whether there is. */
        fun arm(context: Context): Boolean {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val widgets = AppWidgetManager.getInstance(context) ?: return false
            val placed = Widgets.kinds.keys.any { widgets.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
            val midnight = nextDay(ZonedDateTime.now()).toInstant().toEpochMilli()
            if (placed) {
                // Wakes the phone for a moment once a night, so the day is right when it's picked up.
                alarms.setWindow(AlarmManager.RTC_WAKEUP, midnight, WINDOW_MS, alarm(context, 0))
                // In deep sleep the first one waits until the phone is used; this one may come before that.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, midnight + WINDOW_MS, alarm(context, 1))
            } else for (code in 0..1) alarms.cancel(alarm(context, code))
            Widgets.notes(context).edit { putLong(EXPECTED, if (placed) midnight else 0) }
            this.placed.value = placed
            return placed
        }

        /** The app's process has started, for whatever reason: if the alarms were lost, the widgets are behind. */
        suspend fun catchUp(context: Context) {
            val expected = Widgets.notes(context).getLong(EXPECTED, 0)
            // Right after the phone was switched on, the news of that is still on its way here.
            overdue = expected > 0 && System.currentTimeMillis() - expected > LOST_MS && SystemClock.elapsedRealtime() > STARTED_MS
            if (arm(context) && !Widgets.drawnToday(context)) Widgets.draw(context)
        }

        /** The first moment of the next day. Not always 0:00: some countries change their clocks at midnight. */
        fun nextDay(now: ZonedDateTime): ZonedDateTime = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)

        internal fun today() = DayKey.of(LocalDate.now())
    }
}
