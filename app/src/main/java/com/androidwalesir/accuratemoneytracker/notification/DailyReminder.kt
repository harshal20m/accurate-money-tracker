package com.androidwalesir.accuratemoneytracker.notification

import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.androidwalesir.accuratemoneytracker.MainActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.DailyReminder
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.ReminderTime
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The optional evening reminder. An alarm with a ten-minute window needs no exact-alarm permission and is
 * closer to the chosen time than WorkManager. One alarm at a time: each one sets the next.
 */
@Singleton
class DailyReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPrefsRepository,
    private val transactions: TransactionRepository,
    private val clock: Clock,
) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    fun schedule(r: DailyReminder) {
        val next = if (r.enabled) ReminderTime.next(ZonedDateTime.now(), r.minuteOfDay, r.days) else null
        if (next == null) alarms.cancel(alarm()) else alarms.setWindow(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), WINDOW_MS, alarm())
    }

    private fun alarm() = PendingIntent.getBroadcast(
        context, 0, Intent(context, DailyReminderReceiver::class.java).setAction(DailyReminderReceiver.ACTION_FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    suspend fun reschedule() = schedule(prefs.prefs.first().reminder)

    /** The alarm went off: remind unless today is already taken care of, then set the next one. */
    suspend fun fire() {
        val r = prefs.prefs.first().reminder
        if (r.enabled) {
            val today = LocalDate.now(clock)
            val days = transactions.loggedDays(today.minusDays(400), today)
            if (!r.onlyIfNothingLogged || today !in days) show(r, SmallTalk.streak(days, today))
        }
        schedule(r)
    }

    /** "Try it now" in the settings. */
    suspend fun showNow() {
        val today = LocalDate.now(clock)
        show(prefs.prefs.first().reminder, SmallTalk.streak(transactions.loggedDays(today.minusDays(400), today), today))
    }

    private fun show(r: DailyReminder, streak: Int) {
        if (!Notifications.canPost(context)) return
        val res = context.inAppLanguage().resources
        val lines = res.getStringArray(R.array.reminder_lines)
        val title = if (streak >= 2) res.getQuantityString(R.plurals.reminder_title_streak, streak, streak) else res.getString(R.string.reminder_title)
        val text = r.message.ifBlank { lines[LocalDate.now(clock).toEpochDay().mod(lines.size)] }
        val n = NotificationCompat.Builder(context, Notifications.CH_DAILY)
            .setSmallIcon(R.drawable.ic_stat_money)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(Notifications.openApp(context, MainActivity.ACTION_TELL_AI, Notifications.DAILY_REMINDER_ID))
            .addAction(0, res.getString(R.string.reminder_action_tell), Notifications.openApp(context, MainActivity.ACTION_TELL_AI, Notifications.DAILY_REMINDER_ID))
            .addAction(0, res.getString(R.string.shortcut_add_expense), Notifications.openApp(context, MainActivity.ACTION_ADD_EXPENSE, Notifications.DAILY_REMINDER_ID + 1))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(Notifications.DAILY_REMINDER_ID, n)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    private companion object { const val WINDOW_MS = 10 * 60 * 1000L }
}

/** The alarm itself, and everything that loses or shifts alarms: restart, app update, clock and time zone changes. */
@AndroidEntryPoint
class DailyReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var reminders: DailyReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val fire = intent.action == ACTION_FIRE
        if (!fire && intent.action !in SYSTEM) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                runCatching { if (fire) reminders.fire() else reminders.reschedule() }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.androidwalesir.accuratemoneytracker.DAILY_REMINDER"
        private val SYSTEM = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }
}
