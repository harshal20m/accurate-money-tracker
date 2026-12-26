package com.androidwalesir.accuratemoneytracker.data.prefs

import com.androidwalesir.accuratemoneytracker.domain.Favourite
import com.androidwalesir.accuratemoneytracker.domain.Favourites
import com.androidwalesir.accuratemoneytracker.domain.SettingsTips
import kotlinx.coroutines.flow.distinctUntilChanged
import com.androidwalesir.accuratemoneytracker.update.Release
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.BuildConfig
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

/** A wallpaper with matching colours (Settings → Design). Stored by name. */
enum class AppDesign {
    NONE, AURORA, BOTANICAL, CITY_LIGHTS, MOUNTAIN_DAWN, BLOCK_PRINT, GREAT_WAVES, POP_SHAPES, MIDNIGHT_GOLD, EMERALD_DECO, ROSE_NOIR, CELESTIAL, BLACK_MARBLE, AMETHYST
}

/** How one screen gives way to the next (Settings → Animations). */
enum class ScreenAnimation { SLIDE, FADE, ZOOM, RISE, BOUNCE, NONE }
enum class AnimationSpeed { RELAXED, NORMAL, FAST }

/** Optional setup steps shown on the home "Finish setting up" card. */
enum class SetupItem {
    ACCOUNTS, PERIODS, CATEGORIES, BUDGET, APP_LOCK, BACKUP, DETECTION, AI_ASSISTANT;

    companion object {
        /** The items whose feature this edition of the app has. */
        val available: List<SetupItem> get() = entries.filter { it != DETECTION || BuildConfig.DETECTION }
    }
}

/** "What did you spend today?", at the user's own time. Off until the user turns it on. */
data class DailyReminder(
    val enabled: Boolean = false,
    val minuteOfDay: Int = 21 * 60,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    /** Stay quiet on days that already have an entry. */
    val onlyIfNothingLogged: Boolean = true,
    /** The user's own words; empty = the app's. */
    val message: String = "",
)

data class UserPrefs(
    val onboardingDone: Boolean = false,
    /** ISO 3166 region, e.g. "IN". Empty until onboarding picks one. */
    val region: String = "",
    val baseCurrency: CurrencyCode? = null,
    val monthStartDay: Int = 1,
    /** null = derive from region. */
    val firstDayOfWeek: DayOfWeek? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    /** With a design, [theme] and [dynamicColor] rest. */
    val design: AppDesign = AppDesign.NONE,
    val screenAnimation: ScreenAnimation = ScreenAnimation.SLIDE,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    /** Animate the messages shown after saving and deleting. */
    val toastAnimations: Boolean = true,
    val setupChecklistDismissed: Boolean = false,
    val setupCompleted: Set<SetupItem> = emptySet(),
    val lastUsedAccountId: Long? = null,
    /** The choices of the last entry made in the add sheet, preselected for the next one. */
    val lastType: TransactionType? = null,
    val lastExpenseCategoryId: Long? = null,
    val lastIncomeCategoryId: Long? = null,
    val lastPaymentMode: String? = null,
    /** Saved with one tap in the add sheet, in this order. */
    val favourites: List<Favourite> = emptyList(),
    /** For the QR code a friend gets; empty: not given. Stay on this phone. */
    val upiId: String = "",
    val upiName: String = "",
    /** Payments that repeat, but aren't subscriptions ([com.androidwalesir.accuratemoneytracker.domain.Repeat.key]). */
    val notSubscriptions: Set<String> = emptySet(),
    val reminder: DailyReminder = DailyReminder(),
    /** The guided tour was finished or skipped. */
    val tourDone: Boolean = false,
    /** The user has found out that the category chips scroll sideways. */
    val categorySwipeSeen: Boolean = false,
    /** The user has swiped the calendar to another month, so the hint can go. */
    val monthSwipeSeen: Boolean = false,
    /** The last year whose story ("Your year in money") was watched or put away. */
    val yearSeen: Int = 0,
    /** Opt-in: fetch ECB reference rates (only for showing converted values and suggesting rates). */
    val fxOnlineEnabled: Boolean = false,
    /** Weekly and monthly summary notifications. */
    val reportSummaryEnabled: Boolean = false,
    /** Ask for the device's biometric/screen lock when the app opens or returns from the background. */
    val appLock: Boolean = false,
    /** Show "•••" instead of amounts across the app and widgets. */
    val hideAmounts: Boolean = false,
    /** FLAG_SECURE: blocks screenshots and blanks the app in Recents. */
    val secureScreen: Boolean = false,
    /** Epoch millis of the last local backup, 0 = never. */
    val lastBackupAt: Long = 0,
    /** Feature flag: read bank notifications (and, in the foss flavor, SMS) to suggest transactions. */
    val detectionEnabled: Boolean = false,
    /** foss only: also read incoming bank SMS (needs RECEIVE_SMS). */
    val smsEnabled: Boolean = false,
    /** Phase 6 AI engine: each provider is off until the user turns it on. */
    val ai: AiPrefs = AiPrefs(),
    val updates: UpdatePrefs = UpdatePrefs(),
    /** Conversations in Tell AI go into its history. */
    val keepChats: Boolean = true,
    /** Lending also lists what is settled. */
    val showSettled: Boolean = false,
    /** Ask about open loans every so many days; 0 = only on their due date. */
    val loanDays: Int = LOAN_DAYS,
    /** Suggestions in Settings the user said "Not now" to, "TIP:epochMillis". */
    val tipsHidden: Set<String> = emptySet(),
    /** Phase 7 (play): scheduled backup to Google Drive's app data folder. */
    val cloud: CloudBackupPrefs = CloudBackupPrefs(),
)

/** A week, unless the user chooses otherwise. */
const val LOAN_DAYS = 7

/** For the list behind the bell. [bills]: reminded ones that may still be open, "ruleId:yyyyMMdd". */
data class NoticeState(val loanDays: Int, val cleared: Set<String>, val bills: Set<String>)

data class CloudBackupPrefs(
    val enabled: Boolean = false,
    /** false = daily. */
    val weekly: Boolean = false,
    val wifiOnly: Boolean = true,
    /** Epoch millis of the last successful upload, 0 = never. */
    val lastAt: Long = 0,
    /** A CloudError name from the last scheduled run, or null when it worked. */
    val lastError: String? = null,
    /** The Google account's email, shown in Settings and used to revoke access. */
    val account: String? = null,
)

/** Optional AI providers. The rules engine is always on and needs no setting. */
/** The newest release seen on GitHub (GitHub edition only). */
data class UpdatePrefs(
    val enabled: Boolean = true,
    val version: String? = null,
    val url: String? = null,
    val notes: List<String> = emptyList(),
    /** The version the user was already notified about. */
    val notified: String? = null,
    val checkedAt: Long = 0,
) {
    /** The version to update to, or null when this app is the newest. After updating it clears by itself. */
    val newVersion: String? get() = version?.takeIf { BuildConfig.UPDATES && Release.isNewer(it, BuildConfig.VERSION_NAME) }
}

data class AiPrefs(
    val localEnabled: Boolean = false,
    /** Id of the downloaded model (see ai.LocalModels) or "file" for one the user picked. */
    val localModel: String? = null,
    val cloudEnabled: Boolean = false,
    /** GEMINI, OPENAI, ANTHROPIC or OPENAI_COMPATIBLE (OpenRouter and the like). */
    val cloudVendor: String = "OPENROUTER",
    val cloudModel: String = "",
    val cloudBaseUrl: String = "",
    /** The user let the online model see their totals and entries in the chat. */
    val cloudSeesData: Boolean = false,
    /** Let an on-device model read bank messages the rules couldn't (never a cloud provider). */
    val messagesFallback: Boolean = false,
)

@Singleton
class UserPrefsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    val prefs: Flow<UserPrefs> = store.data.map { p ->
        UserPrefs(
            onboardingDone = p[ONBOARDING_DONE] ?: false,
            region = p[REGION] ?: "",
            baseCurrency = p[BASE_CURRENCY]?.takeIf(CurrencyCode::isValid)?.let(::CurrencyCode),
            monthStartDay = p[MONTH_START_DAY] ?: 1,
            firstDayOfWeek = p[FIRST_DAY_OF_WEEK]?.let { runCatching { DayOfWeek.of(it) }.getOrNull() },
            theme = p[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = p[DYNAMIC_COLOR] ?: true,
            design = p[DESIGN]?.let { d -> AppDesign.entries.firstOrNull { it.name == d } } ?: AppDesign.NONE,
            screenAnimation = p[SCREEN_ANIMATION]?.let { runCatching { ScreenAnimation.valueOf(it) }.getOrNull() } ?: ScreenAnimation.SLIDE,
            animationSpeed = p[ANIMATION_SPEED]?.let { runCatching { AnimationSpeed.valueOf(it) }.getOrNull() } ?: AnimationSpeed.NORMAL,
            toastAnimations = p[TOAST_ANIMATIONS] ?: true,
            setupChecklistDismissed = p[CHECKLIST_DISMISSED] ?: false,
            setupCompleted = p[SETUP_COMPLETED].orEmpty()
                .mapNotNull { runCatching { SetupItem.valueOf(it) }.getOrNull() }.toSet(),
            lastUsedAccountId = p[LAST_ACCOUNT],
            lastType = p[LAST_TYPE]?.let { t -> TransactionType.entries.firstOrNull { it.name == t } },
            lastExpenseCategoryId = p[LAST_EXPENSE_CATEGORY],
            lastIncomeCategoryId = p[LAST_INCOME_CATEGORY],
            lastPaymentMode = p[LAST_PAYMENT_MODE],
            favourites = Favourites.fromJson(p[FAVOURITES]),
            upiId = p[UPI_ID].orEmpty(),
            upiName = p[UPI_NAME].orEmpty(),
            notSubscriptions = p[NOT_SUBSCRIPTIONS].orEmpty(),
            reminder = reminderOf(p),
            tourDone = p[TOUR_DONE] ?: false,
            categorySwipeSeen = p[CATEGORY_SWIPE_SEEN] ?: false,
            monthSwipeSeen = p[MONTH_SWIPE_SEEN] ?: false,
            yearSeen = p[YEAR_SEEN] ?: 0,
            tipsHidden = p[TIPS_HIDDEN] ?: emptySet(),
            fxOnlineEnabled = p[FX_ONLINE] ?: false,
            reportSummaryEnabled = p[REPORT_SUMMARY] ?: false,
            appLock = p[APP_LOCK] ?: false,
            hideAmounts = p[HIDE_AMOUNTS] ?: false,
            secureScreen = p[SECURE_SCREEN] ?: false,
            lastBackupAt = p[LAST_BACKUP] ?: 0,
            detectionEnabled = p[DETECTION] ?: false,
            smsEnabled = p[SMS] ?: false,
            keepChats = p[KEEP_CHATS] ?: true,
            showSettled = p[SHOW_SETTLED] ?: false,
            loanDays = p[LOAN_REMIND_DAYS] ?: LOAN_DAYS,
            updates = UpdatePrefs(
                enabled = p[UPDATES] ?: true,
                version = p[UPDATE_VERSION],
                url = p[UPDATE_URL],
                notes = p[UPDATE_NOTES]?.lines()?.filter { it.isNotBlank() }.orEmpty(),
                notified = p[UPDATE_NOTIFIED],
                checkedAt = p[UPDATE_CHECKED] ?: 0,
            ),
            ai = AiPrefs(
                localEnabled = p[AI_LOCAL] ?: false,
                localModel = p[AI_LOCAL_MODEL],
                cloudEnabled = p[AI_CLOUD] ?: false,
                cloudVendor = p[AI_CLOUD_VENDOR] ?: "OPENROUTER",
                cloudModel = p[AI_CLOUD_MODEL] ?: "",
                cloudBaseUrl = p[AI_CLOUD_URL] ?: "",
                cloudSeesData = p[AI_CLOUD_DATA] ?: false,
                messagesFallback = p[AI_MESSAGES] ?: false,
            ),
            cloud = CloudBackupPrefs(
                enabled = p[CLOUD] ?: false,
                weekly = p[CLOUD_WEEKLY] ?: false,
                wifiOnly = p[CLOUD_WIFI] ?: true,
                lastAt = p[CLOUD_LAST_AT] ?: 0,
                lastError = p[CLOUD_ERROR],
                account = p[CLOUD_ACCOUNT],
            ),
        )
    }

    suspend fun completeOnboarding(region: String, baseCurrency: CurrencyCode) = store.edit {
        it[REGION] = region
        it[BASE_CURRENCY] = baseCurrency.code
        it[ONBOARDING_DONE] = true
    }

    suspend fun restartOnboarding() = store.edit { it[ONBOARDING_DONE] = false }
    suspend fun setRegion(region: String) = store.edit { it[REGION] = region }
    suspend fun setBaseCurrency(c: CurrencyCode) = store.edit { it[BASE_CURRENCY] = c.code }
    suspend fun setMonthStartDay(day: Int) = store.edit { it[MONTH_START_DAY] = day }
    suspend fun setFirstDayOfWeek(d: DayOfWeek?) = store.edit {
        if (d == null) it.remove(FIRST_DAY_OF_WEEK) else it[FIRST_DAY_OF_WEEK] = d.value
    }
    suspend fun setTheme(t: ThemeMode) = store.edit { it[THEME] = t.name }
    suspend fun setDynamicColor(on: Boolean) = store.edit { it[DYNAMIC_COLOR] = on }
    suspend fun setDesign(d: AppDesign) = store.edit { it[DESIGN] = d.name }
    suspend fun setScreenAnimation(a: ScreenAnimation) = store.edit { it[SCREEN_ANIMATION] = a.name }
    suspend fun setAnimationSpeed(s: AnimationSpeed) = store.edit { it[ANIMATION_SPEED] = s.name }
    suspend fun setToastAnimations(on: Boolean) = store.edit { it[TOAST_ANIMATIONS] = on }
    suspend fun dismissChecklist() = store.edit { it[CHECKLIST_DISMISSED] = true }
    suspend fun markSetupDone(item: SetupItem) = store.edit {
        it[SETUP_COMPLETED] = it[SETUP_COMPLETED].orEmpty() + item.name
    }
    suspend fun updateFavourites(change: (List<Favourite>) -> List<Favourite>) = store.edit { it[FAVOURITES] = Favourites.toJson(change(Favourites.fromJson(it[FAVOURITES]))) }
    suspend fun setUpi(id: String, name: String) = store.edit { it[UPI_ID] = id; it[UPI_NAME] = name }
    suspend fun setNotSubscription(key: String, on: Boolean) = store.edit { p -> p[NOT_SUBSCRIPTIONS] = p[NOT_SUBSCRIPTIONS].orEmpty().let { if (on) it + key else it - key } }
    /** Rules that get a notification the day before, too. */
    suspend fun remindBefore(): Set<Long> = store.data.first()[REMIND_BEFORE].orEmpty().mapNotNull(String::toLongOrNull).toSet()
    suspend fun setRemindBefore(ruleId: Long, on: Boolean) = store.edit { p -> p[REMIND_BEFORE] = p[REMIND_BEFORE].orEmpty().let { if (on) it + "$ruleId" else it - "$ruleId" } }
    suspend fun sentBefore(): Set<String> = store.data.first()[BEFORE_SENT].orEmpty()
    suspend fun setSentBefore(keys: Set<String>) = store.edit { it[BEFORE_SENT] = keys }
    suspend fun setLastUsedAccount(id: Long) = store.edit { it[LAST_ACCOUNT] = id }
    suspend fun setLastType(type: TransactionType) = store.edit { it[LAST_TYPE] = type.name }
    suspend fun setLastChoices(income: Boolean, categoryId: Long?, paymentMode: String?) = store.edit {
        if (categoryId != null) it[if (income) LAST_INCOME_CATEGORY else LAST_EXPENSE_CATEGORY] = categoryId
        if (paymentMode != null) it[LAST_PAYMENT_MODE] = paymentMode else it.remove(LAST_PAYMENT_MODE)
    }
    private fun reminderOf(p: Preferences) = DailyReminder(
        enabled = p[REMINDER] ?: false,
        minuteOfDay = (p[REMINDER_MINUTE] ?: (21 * 60)).coerceIn(0, 24 * 60 - 1),
        days = p[REMINDER_DAYS]?.mapNotNull { it.toIntOrNull()?.takeIf { d -> d in 1..7 }?.let(DayOfWeek::of) }?.toSet()?.ifEmpty { null } ?: DayOfWeek.entries.toSet(),
        onlyIfNothingLogged = p[REMINDER_QUIET] ?: true,
        message = p[REMINDER_MESSAGE] ?: "",
    )

    suspend fun updateReminder(change: (DailyReminder) -> DailyReminder) {
        store.edit {
            val r = change(reminderOf(it))
            it[REMINDER] = r.enabled
            it[REMINDER_MINUTE] = r.minuteOfDay
            it[REMINDER_DAYS] = r.days.map { d -> d.value.toString() }.toSet()
            it[REMINDER_QUIET] = r.onlyIfNothingLogged
            it[REMINDER_MESSAGE] = r.message.take(120)
        }
    }
    suspend fun setTourDone() = store.edit { it[TOUR_DONE] = true }
    suspend fun setShowSettled(on: Boolean) = store.edit { it[SHOW_SETTLED] = on }
    suspend fun setLoanDays(days: Int) = store.edit { it[LOAN_REMIND_DAYS] = days }

    val noticeState: Flow<NoticeState> = store.data.map { NoticeState(it[LOAN_REMIND_DAYS] ?: LOAN_DAYS, it[NOTICES_CLEARED].orEmpty(), it[BILLS_REMINDED].orEmpty()) }.distinctUntilChanged()
    suspend fun setClearedNotices(keys: Set<String>) = store.edit { it[NOTICES_CLEARED] = keys }
    /** Adds [keys] and drops what was due before [from] (yyyyMMdd). */
    suspend fun addRemindedBills(keys: Set<String>, from: Int) = store.edit { p ->
        p[BILLS_REMINDED] = (p[BILLS_REMINDED].orEmpty() + keys).filter { (it.substringAfter(':').toIntOrNull() ?: 0) >= from }.toSet()
    }
    /** Every setting back to the start. A downloaded AI model stays in use: it is no personal data and large to get again. */
    suspend fun eraseAll() = store.edit { p ->
        val local = p[AI_LOCAL]; val model = p[AI_LOCAL_MODEL]
        p.clear()
        if (local != null) p[AI_LOCAL] = local
        if (model != null) p[AI_LOCAL_MODEL] = model
    }
    suspend fun setKeepChats(on: Boolean) = store.edit { it[KEEP_CHATS] = on }
    suspend fun setUpdatesEnabled(on: Boolean) = store.edit { it[UPDATES] = on }
    suspend fun setUpdateNotified(version: String) = store.edit { it[UPDATE_NOTIFIED] = version }
    suspend fun setLatestRelease(r: Release?, at: Long) = store.edit {
        it[UPDATE_CHECKED] = at
        if (r == null) { it.remove(UPDATE_VERSION); return@edit }
        it[UPDATE_VERSION] = r.version; it[UPDATE_URL] = r.url; it[UPDATE_NOTES] = r.notes.joinToString("\n")
    }
    suspend fun hideTip(tip: SettingsTips.Tip) = store.edit { it[TIPS_HIDDEN] = SettingsTips.hide(tip, it[TIPS_HIDDEN] ?: emptySet(), System.currentTimeMillis()) }
    suspend fun setYearSeen(year: Int) = store.edit { it[YEAR_SEEN] = maxOf(year, it[YEAR_SEEN] ?: 0) }
    suspend fun setMonthSwipeSeen() = store.edit { it[MONTH_SWIPE_SEEN] = true }
    suspend fun setCategorySwipeSeen() = store.edit { it[CATEGORY_SWIPE_SEEN] = true }

    suspend fun setFxOnline(on: Boolean) = store.edit { it[FX_ONLINE] = on }
    suspend fun setReportSummary(on: Boolean) = store.edit { it[REPORT_SUMMARY] = on }

    suspend fun setAppLock(on: Boolean) = store.edit { it[APP_LOCK] = on }
    suspend fun setHideAmounts(on: Boolean) = store.edit { it[HIDE_AMOUNTS] = on }
    suspend fun setSecureScreen(on: Boolean) = store.edit { it[SECURE_SCREEN] = on }
    suspend fun setLastBackup(at: Long) = store.edit { it[LAST_BACKUP] = at }
    suspend fun setDetectionEnabled(on: Boolean) = store.edit { it[DETECTION] = on }
    suspend fun setSmsEnabled(on: Boolean) = store.edit { it[SMS] = on }
    suspend fun setAiLocal(on: Boolean, model: String? = null) = store.edit {
        it[AI_LOCAL] = on
        if (model != null) it[AI_LOCAL_MODEL] = model
    }
    suspend fun clearAiLocalModel() = store.edit { it.remove(AI_LOCAL_MODEL); it[AI_LOCAL] = false }
    suspend fun setAiCloud(on: Boolean, vendor: String, model: String, baseUrl: String) = store.edit {
        it[AI_CLOUD] = on
        it[AI_CLOUD_VENDOR] = vendor
        it[AI_CLOUD_MODEL] = model
        it[AI_CLOUD_URL] = baseUrl
    }
    suspend fun setAiCloudEnabled(on: Boolean) = store.edit { it[AI_CLOUD] = on }
    suspend fun setAiCloudSeesData(on: Boolean) = store.edit { it[AI_CLOUD_DATA] = on }
    suspend fun setAiMessagesFallback(on: Boolean) = store.edit { it[AI_MESSAGES] = on }

    suspend fun setCloudBackup(on: Boolean, account: String?) = store.edit {
        it[CLOUD] = on
        if (account != null) it[CLOUD_ACCOUNT] = account else it.remove(CLOUD_ACCOUNT)
        it.remove(CLOUD_ERROR)
    }
    suspend fun setCloudSchedule(weekly: Boolean, wifiOnly: Boolean) = store.edit {
        it[CLOUD_WEEKLY] = weekly
        it[CLOUD_WIFI] = wifiOnly
    }
    suspend fun setCloudResult(at: Long?, error: String?) = store.edit {
        if (at != null) it[CLOUD_LAST_AT] = at
        if (error != null) it[CLOUD_ERROR] = error else it.remove(CLOUD_ERROR)
    }

    /** Loan reminder keys ("loanId:dueDate") already notified. */
    suspend fun sentLoanReminders(): Set<String> = store.data.first()[LOAN_REMINDERS_SENT].orEmpty()
    suspend fun setSentLoanReminders(keys: Set<String>) = store.edit { it[LOAN_REMINDERS_SENT] = keys }

    /** Card bills already notified about ([com.androidwalesir.accuratemoneytracker.domain.CardBills.key]). */
    suspend fun sentCardReminders(): Set<String> = store.data.first()[CARD_REMINDERS_SENT].orEmpty()
    suspend fun setSentCardReminders(keys: Set<String>) = store.edit { it[CARD_REMINDERS_SENT] = keys }

    /** Budget alert keys ("budgetId:periodStart:threshold") already notified, so each fires once per period. */
    suspend fun sentBudgetAlerts(): Set<String> = store.data.first()[BUDGET_ALERTS_SENT].orEmpty()
    suspend fun setSentBudgetAlerts(keys: Set<String>) = store.edit { it[BUDGET_ALERTS_SENT] = keys }

    /** Last summary period sent, e.g. "W20261214" or "M20261201". */
    suspend fun sentSummaries(): Set<String> = store.data.first()[SUMMARIES_SENT].orEmpty()
    suspend fun setSentSummaries(keys: Set<String>) = store.edit { it[SUMMARIES_SENT] = keys }

    companion object {
        /**
         * Keys a backup leaves out: device-specific security choices and notification bookkeeping.
         * Restoring must not silently turn app lock on or off, or re-send old alerts.
         */
        val NOT_BACKED_UP = setOf(
            "app_lock", "secure_screen", "last_backup_at", "settings_tips_hidden",
            "updates", "update_version", "update_url", "update_notes", "update_notified", "update_checked",
            // Said to stay on this phone.
            "upi_id", "upi_name",
            "remind_before_sent", "budget_alerts_sent", "summaries_sent", "loan_reminders_sent", "notices_cleared", "bills_reminded",
            // Detection depends on permissions granted on this device.
            "detection_enabled", "sms_enabled",
            // AI providers depend on this device (model files, hardware) and the key never leaves it.
            "ai_nano", "ai_local", "ai_local_model", "ai_cloud", "ai_cloud_vendor", "ai_cloud_model", "ai_cloud_url", "ai_cloud_data", "ai_messages",
            // Cloud backup is tied to this device's Google account and Keystore-held password.
            "cloud_backup", "cloud_weekly", "cloud_wifi_only", "cloud_last_at", "cloud_last_error", "cloud_account",
        )
        private val CLOUD = booleanPreferencesKey("cloud_backup")
        private val CLOUD_WEEKLY = booleanPreferencesKey("cloud_weekly")
        private val CLOUD_WIFI = booleanPreferencesKey("cloud_wifi_only")
        private val CLOUD_LAST_AT = longPreferencesKey("cloud_last_at")
        private val CLOUD_ERROR = stringPreferencesKey("cloud_last_error")
        private val CLOUD_ACCOUNT = stringPreferencesKey("cloud_account")
        private val AI_LOCAL = booleanPreferencesKey("ai_local")
        private val AI_LOCAL_MODEL = stringPreferencesKey("ai_local_model")
        private val AI_CLOUD = booleanPreferencesKey("ai_cloud")
        private val AI_CLOUD_VENDOR = stringPreferencesKey("ai_cloud_vendor")
        private val AI_CLOUD_MODEL = stringPreferencesKey("ai_cloud_model")
        private val AI_CLOUD_URL = stringPreferencesKey("ai_cloud_url")
        private val AI_CLOUD_DATA = booleanPreferencesKey("ai_cloud_data")
        private val AI_MESSAGES = booleanPreferencesKey("ai_messages")
        private val DETECTION = booleanPreferencesKey("detection_enabled")
        private val SMS = booleanPreferencesKey("sms_enabled")
        private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val REGION = stringPreferencesKey("region")
        private val BASE_CURRENCY = stringPreferencesKey("base_currency")
        private val MONTH_START_DAY = intPreferencesKey("month_start_day")
        private val FIRST_DAY_OF_WEEK = intPreferencesKey("first_day_of_week")
        private val THEME = stringPreferencesKey("theme")
        private val DESIGN = stringPreferencesKey("design")
        private val SCREEN_ANIMATION = stringPreferencesKey("screen_animation")
        private val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        private val TOAST_ANIMATIONS = booleanPreferencesKey("toast_animations")
        private val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val CHECKLIST_DISMISSED = booleanPreferencesKey("setup_checklist_dismissed")
        private val SETUP_COMPLETED = stringSetPreferencesKey("setup_completed")
        private val LAST_TYPE = stringPreferencesKey("last_type")
        private val LAST_EXPENSE_CATEGORY = longPreferencesKey("last_expense_category")
        private val LAST_INCOME_CATEGORY = longPreferencesKey("last_income_category")
        private val LAST_PAYMENT_MODE = stringPreferencesKey("last_payment_mode")
        private val FAVOURITES = stringPreferencesKey("favourites")
        private val UPI_ID = stringPreferencesKey("upi_id")
        private val UPI_NAME = stringPreferencesKey("upi_name")
        private val NOT_SUBSCRIPTIONS = stringSetPreferencesKey("not_subscriptions")
        private val REMIND_BEFORE = stringSetPreferencesKey("remind_before")
        private val BEFORE_SENT = stringSetPreferencesKey("remind_before_sent")
        private val LOAN_REMIND_DAYS = intPreferencesKey("loan_remind_days")
        private val NOTICES_CLEARED = stringSetPreferencesKey("notices_cleared")
        private val BILLS_REMINDED = stringSetPreferencesKey("bills_reminded")
        private val SHOW_SETTLED = booleanPreferencesKey("show_settled")
        private val KEEP_CHATS = booleanPreferencesKey("keep_chats")
        private val UPDATES = booleanPreferencesKey("updates")
        private val UPDATE_VERSION = stringPreferencesKey("update_version")
        private val UPDATE_URL = stringPreferencesKey("update_url")
        private val UPDATE_NOTES = stringPreferencesKey("update_notes")
        private val UPDATE_NOTIFIED = stringPreferencesKey("update_notified")
        private val UPDATE_CHECKED = longPreferencesKey("update_checked")
        private val TOUR_DONE = booleanPreferencesKey("tour_done")
        private val TIPS_HIDDEN = stringSetPreferencesKey("settings_tips_hidden")
        private val YEAR_SEEN = intPreferencesKey("year_seen")
        private val MONTH_SWIPE_SEEN = booleanPreferencesKey("month_swipe_seen")
        private val CATEGORY_SWIPE_SEEN = booleanPreferencesKey("category_swipe_seen")
        private val REMINDER = booleanPreferencesKey("daily_reminder")
        private val REMINDER_MINUTE = intPreferencesKey("daily_reminder_minute")
        private val REMINDER_DAYS = stringSetPreferencesKey("daily_reminder_days")
        private val REMINDER_QUIET = booleanPreferencesKey("daily_reminder_only_if_empty")
        private val REMINDER_MESSAGE = stringPreferencesKey("daily_reminder_message")
        private val LAST_ACCOUNT = longPreferencesKey("last_used_account")
        private val FX_ONLINE = booleanPreferencesKey("fx_online_enabled")
        private val REPORT_SUMMARY = booleanPreferencesKey("report_summary_enabled")
        private val BUDGET_ALERTS_SENT = stringSetPreferencesKey("budget_alerts_sent")
        private val SUMMARIES_SENT = stringSetPreferencesKey("summaries_sent")
        private val APP_LOCK = booleanPreferencesKey("app_lock")
        private val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        private val SECURE_SCREEN = booleanPreferencesKey("secure_screen")
        private val LAST_BACKUP = longPreferencesKey("last_backup_at")
        private val CARD_REMINDERS_SENT = stringSetPreferencesKey("card_reminders_sent")
        private val LOAN_REMINDERS_SENT = stringSetPreferencesKey("loan_reminders_sent")
    }
}
