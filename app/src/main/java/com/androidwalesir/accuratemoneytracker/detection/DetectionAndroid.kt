package com.androidwalesir.accuratemoneytracker.detection

import android.app.NotificationManager
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import kotlinx.coroutines.withContext
import android.widget.Toast
import android.app.Notification
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.CategoryDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Which apps' notifications are read. Everything else is ignored before any text is looked at. */
object DetectionSources {
    /** SMS apps: bank SMS show up as their notifications (the only SMS route in the play flavor). */
    val MESSAGING = setOf(
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.android.messaging",
        "com.oneplus.mms", "com.motorola.messaging", "com.sonyericsson.conversations", "com.truecaller",
    )

    /** Payment and banking apps. Any package with "bank" in its name is read too. */
    val FINANCE = setOf(
        // India
        "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp", "com.dreamplug.androidapp",
        "com.snapwork.hdfc", "com.csam.icici.bank.imobile", "com.sbi.lotusintouch", "com.sbi.upi", "com.axis.mobile", "com.msf.kbank.mobile",
        // Global
        "com.google.android.apps.walletnfcrel", "com.paypal.android.p2pmobile", "com.venmo", "com.squareup.cash", "com.revolut.revolut",
        "co.uk.getmondo", "com.transferwise.android", "com.starlingbank.android", "de.number26.android",
        "com.chase.sig.android", "com.americanexpress.android.acctsvcs.us", "com.infonow.bofa", "com.wf.wellsfargomobile", "com.konylabs.capitalone",
        "com.nu.production", "br.com.intermedium", "com.safaricom.mpesa.lifestyle",
    )

    fun isAllowed(pkg: String): Boolean = pkg in MESSAGING || pkg in FINANCE || "bank" in pkg.lowercase()

    data class Message(val text: String, val sender: String)

    /** The message text and who it's from: the conversation for SMS apps, the app itself otherwise. */
    fun extract(pkg: String, n: Notification): Message? {
        val e: Bundle = n.extras ?: return null
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        if (pkg in MESSAGING) {
            val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
            val last = style?.messages?.lastOrNull()
            val text = last?.text?.toString() ?: (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString()
            val sender = last?.person?.name?.toString() ?: style?.conversationTitle?.toString() ?: title
            return text?.takeIf { it.isNotBlank() }?.let { Message(it, sender) }
        }
        val body = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val text = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        return text.takeIf { it.isNotBlank() }?.let { Message(it, pkg) }
    }
}

/** Reads notifications from [DetectionSources] while detection is on. Granted in system settings. */
@AndroidEntryPoint
class DetectionListenerService : NotificationListenerService() {
    @Inject lateinit var repo: DetectionRepository
    @Inject lateinit var scheduler: WorkScheduler
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (!DetectionSources.isAllowed(sbn.packageName)) return
        val msg = DetectionSources.extract(sbn.packageName, n) ?: return
        scope.launch {
            runCatching { repo.ingest(msg.text, msg.sender, TransactionSource.NOTIFICATION, sbn.postTime) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isEnabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun component(context: Context) = ComponentName(context, DetectionListenerService::class.java)
    }
}

/** Add / Ignore straight from the notification (Edit opens the app instead). */
@AndroidEntryPoint
class DetectionActionReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: DetectionRepository
    @Inject lateinit var scheduler: WorkScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, 0)
        if (id == 0L) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    ACTION_ADD -> when (repo.accept(id)) {
                        is AddResult.Added -> scheduler.checkBudgetsSoon()
                        // It waits in the inbox with the label; say so, or the tap would seem to do nothing.
                        AddResult.Duplicate -> withContext(Dispatchers.Main) {
                            Toast.makeText(context, R.string.toast_review_duplicate, Toast.LENGTH_LONG).show()
                        }
                        else -> Unit
                    }
                    ACTION_IGNORE -> repo.ignore(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_ADD = "com.androidwalesir.accuratemoneytracker.detection.ADD"
        const val ACTION_IGNORE = "com.androidwalesir.accuratemoneytracker.detection.IGNORE"
        const val EXTRA_ID = "detection_id"

        fun intent(context: Context, action: String, id: Long): PendingIntent =
            PendingIntent.getBroadcast(
                context, (id * 4 + if (action == ACTION_ADD) 1 else 2).toInt(),
                Intent(context, DetectionActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

@Singleton
class AndroidDetectionNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPrefsRepository,
    private val accounts: AccountDao,
    private val categories: CategoryDao,
) : DetectionNotifier {

    override suspend fun updated(d: DetectedTransactionEntity, quickAdd: Boolean) {
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications
        if (shown.any { it.id == Notifications.detectionId(d.id) }) detected(d, quickAdd)
    }

    override suspend fun detected(d: DetectedTransactionEntity, quickAdd: Boolean) {
        if (!Notifications.canPost(context)) return
        val p = prefs.prefs.first()
        // The app's chosen language (AppCompat per-app locales don't reach background work on API 29–32).
        val res = context.inAppLanguage().resources
        val locale = formattingLocale(res.configuration.locales[0] ?: Locale.getDefault(), p.region)
        val amount = MoneyFormatter(locale, p.hideAmounts).format(Money(d.amountMinor, CurrencyCode(d.currency)))
        val title = when {
            d.type == TransactionType.TRANSFER -> res.getString(R.string.detect_title_atm, amount)
            d.type == TransactionType.INCOME && d.merchant != null -> res.getString(R.string.detect_title_received_from, amount, d.merchant)
            d.type == TransactionType.INCOME -> res.getString(R.string.detect_title_received, amount)
            d.merchant != null -> res.getString(R.string.detect_title_spent_at, amount, d.merchant)
            else -> res.getString(R.string.detect_title_spent, amount)
        }
        val account = d.accountId?.let { accounts.get(it) }
        val category = d.categoryId?.let { categories.get(it) }
        val text = listOfNotNull(
            account?.let { "${it.icon} ${it.name}".trim() } ?: res.getString(R.string.detect_account_unknown),
            category?.let { "${it.icon} ${categoryName(it, res)}".trim() },
        ).joinToString(" · ")

        val open = Notifications.openApp(context, AppActivity.ACTION_OPEN_REVIEW, Notifications.detectionId(d.id))
        val edit = Notifications.openApp(context, AppActivity.ACTION_REVIEW_DETECTION, Notifications.detectionId(d.id) + 1_000_000) {
            putExtra(AppActivity.EXTRA_DETECTION_ID, d.id)
        }
        val public = NotificationCompat.Builder(context, Notifications.CH_DETECTED)
            .setSmallIcon(R.drawable.ic_stat_money)
            .setContentTitle(res.getString(R.string.detect_public_title))
            .build()
        val b = NotificationCompat.Builder(context, Notifications.CH_DETECTED)
            .setSmallIcon(R.drawable.ic_stat_money)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            // Amounts stay off the lock screen.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        if (quickAdd) b.addAction(0, res.getString(R.string.detect_add), DetectionActionReceiver.intent(context, DetectionActionReceiver.ACTION_ADD, d.id))
        b.addAction(0, res.getString(R.string.detect_edit), edit)
        b.addAction(0, res.getString(R.string.detect_ignore), DetectionActionReceiver.intent(context, DetectionActionReceiver.ACTION_IGNORE, d.id))
        try {
            NotificationManagerCompat.from(context).notify(Notifications.detectionId(d.id), b.build())
        } catch (_: SecurityException) {
        }
    }

    override fun dismiss(id: Long) = NotificationManagerCompat.from(context).cancel(Notifications.detectionId(id))
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DetectionModule {
    @Binds abstract fun notifier(impl: AndroidDetectionNotifier): DetectionNotifier
    @Binds abstract fun messageAi(impl: OnDeviceMessageAi): MessageAi
}

/**
 * Bank messages go only to on-device providers (the downloaded model), only when the user
 * turned this on, and with a time limit: an SMS broadcast has about ten seconds.
 */
class OnDeviceMessageAi @javax.inject.Inject constructor(
    private val engine: com.androidwalesir.accuratemoneytracker.ai.AiEngine,
    private val prefs: com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository,
) : MessageAi {
    override suspend fun read(text: String): com.androidwalesir.accuratemoneytracker.ai.AiTasks.MessageGuess? {
        if (!prefs.prefs.first().ai.messagesFallback) return null
        return kotlinx.coroutines.withTimeoutOrNull(8_000) {
            engine.run(com.androidwalesir.accuratemoneytracker.ai.AiTasks.message(text), onDeviceOnly = true)?.value?.value
        }
    }
}
