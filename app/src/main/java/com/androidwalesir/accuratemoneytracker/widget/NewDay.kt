package com.androidwalesir.accuratemoneytracker.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.AndroidEntryPoint
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * Widgets only redraw when an entry changes, so after midnight "Today" would go on showing yesterday. One alarm
 * at a time takes them into the new day; it never wakes the phone, a sleeping one is told when it wakes up.
 */
@AndroidEntryPoint
class NewDayReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: WorkScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_NEW_DAY && intent.action !in CLOCK) return
        if (!arm(context)) return
        Widgets.newDay.tryEmit(Unit)
        scheduler.refreshWidgets()
    }

    companion object {
        private const val ACTION_NEW_DAY = "com.androidwalesir.accuratemoneytracker.NEW_DAY"
        private const val WINDOW_MS = 10 * 60 * 1000L
        private val CLOCK = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)

        /** Sets the alarm for the next midnight if there is a widget to refresh, and says whether there is. */
        fun arm(context: Context): Boolean {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val alarm = PendingIntent.getBroadcast(
                context, 0, Intent(context, NewDayReceiver::class.java).setAction(ACTION_NEW_DAY),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val widgets = AppWidgetManager.getInstance(context) ?: return false
            val placed = Widgets.receivers.any { widgets.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
            if (placed) alarms.setWindow(AlarmManager.RTC, nextDay(ZonedDateTime.now()).toInstant().toEpochMilli(), WINDOW_MS, alarm)
            else alarms.cancel(alarm)
            return placed
        }

        /** The first moment of the next day. Not always 0:00: some countries change their clocks at midnight. */
        fun nextDay(now: ZonedDateTime): ZonedDateTime = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    }
}
