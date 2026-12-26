package com.androidwalesir.accuratemoneytracker.notification

import com.androidwalesir.accuratemoneytracker.BuildConfig
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R

/** Notification channels (created once at startup) and a permission-aware post helper. */
object Notifications {
    const val CH_BUDGET = "budget_alerts"
    const val CH_BILLS = "bills"
    const val CH_REPORTS = "reports"
    const val CH_REMINDERS = "reminders"
    const val CH_LENDING = "lending"
    const val CH_DETECTED = "detected"
    const val CH_UPDATES = "updates"
    const val CH_DAILY = "daily_reminder"

    // Notification ids: one slot per kind and entity.
    fun budgetId(budgetId: Long) = 10_000 + budgetId.toInt()
    fun ruleId(ruleId: Long) = 20_000 + ruleId.toInt()
    const val SUMMARY_ID = 30_000
    fun loanId(loanId: Long) = 40_000 + loanId.toInt()
    fun cardId(accountId: Long) = 45_000 + accountId.toInt()
    const val HABIT_NUDGE_ID = 50_000
    const val DAILY_REMINDER_ID = 51_000
    fun detectionId(id: Long) = 60_000 + id.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_BUDGET, context.getString(R.string.channel_budget), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_budget_desc) },
                NotificationChannel(CH_BILLS, context.getString(R.string.channel_bills), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_bills_desc) },
                NotificationChannel(CH_REPORTS, context.getString(R.string.channel_reports), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_reports_desc) },
                NotificationChannel(CH_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_reminders_desc) },
                NotificationChannel(CH_LENDING, context.getString(R.string.channel_lending), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_lending_desc) },
                NotificationChannel(CH_DAILY, context.getString(R.string.reminder_daily_title), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.reminder_daily_hint) },
                NotificationChannel(CH_DETECTED, context.getString(R.string.channel_detected), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_detected_desc) },
            ) + if (!BuildConfig.UPDATES) emptyList() else listOf(
                NotificationChannel(CH_UPDATES, context.getString(R.string.channel_updates), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_updates_desc) },
            )
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Nothing may still tell about data that was erased. */
    fun cancelAll(context: Context) = androidx.core.app.NotificationManagerCompat.from(context).cancelAll()

    /** An intent that opens the app and is handled by [AppActivity] (see its ACTION_* constants). */
    fun openApp(context: Context, action: String, requestCode: Int, extras: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, AppActivity::class.java).setAction(action).apply(extras)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Posts if allowed; silently does nothing when the user hasn't granted notifications. */
    fun post(context: Context, id: Int, channel: String, title: String, text: String, tap: PendingIntent) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_money)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }
}
