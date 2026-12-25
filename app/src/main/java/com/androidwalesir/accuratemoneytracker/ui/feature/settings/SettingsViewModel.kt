package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import android.content.Context
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.domain.SettingsTips
import com.androidwalesir.accuratemoneytracker.notification.DailyReminderScheduler
import com.androidwalesir.accuratemoneytracker.data.prefs.DailyReminder
import com.androidwalesir.accuratemoneytracker.data.prefs.AnimationSpeed
import com.androidwalesir.accuratemoneytracker.data.prefs.ScreenAnimation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.ThemeMode
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.ui.AppLock
import com.androidwalesir.accuratemoneytracker.widget.NewDayReceiver
import com.androidwalesir.accuratemoneytracker.widget.Widgets
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import com.androidwalesir.accuratemoneytracker.data.repo.FxRepository
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: UserPrefsRepository,
    private val fx: FxRepository,
    private val scheduler: WorkScheduler,
    private val reminders: DailyReminderScheduler,
    @param:ApplicationContext private val context: Context,
    transactions: TransactionDao,
) : ViewModel() {
    val state = prefs.prefs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPrefs())

    /** The one suggestion on top, or null. */
    val tip = combine(prefs.prefs, transactions.observeCount()) { p, entries ->
        val state = SettingsTips.State(
            stopped = NewDayReceiver.wasStopped && !Widgets.hintOff(context), entries = entries,
            lastBackup = maxOf(p.lastBackupAt, p.cloud.lastAt), appLock = p.appLock, canLock = AppLock.available(context),
        )
        SettingsTips.pick(state, p.tipsHidden, System.currentTimeMillis())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun hideTip(t: SettingsTips.Tip) = launch { prefs.hideTip(t) }

    /** The stored reference rates, or null if none yet (or the setting is off). */
    val fxRates = fx.latest.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    enum class Loading { NO, YES, FAILED }
    val fxLoading = kotlinx.coroutines.flow.MutableStateFlow(Loading.NO)

    // App observes this setting and schedules/cancels the daily refresh.
    fun setFxOnline(on: Boolean) = launch { prefs.setFxOnline(on); if (on) loadFx() else fxLoading.value = Loading.NO }
    fun refreshFx() = launch { loadFx() }

    /** Here and not only in a worker, so the screen can say what happens. */
    private suspend fun loadFx() {
        if (fxLoading.value == Loading.YES) return
        fxLoading.value = Loading.YES
        fxLoading.value = try { fx.refresh(); Loading.NO } catch (_: java.io.IOException) { Loading.FAILED }
    }

    fun setLanguage(tag: String) { com.androidwalesir.accuratemoneytracker.ui.AppLanguage.set(tag); com.androidwalesir.accuratemoneytracker.widget.Widgets.languageChanged.tryEmit(Unit); scheduler.refreshWidgets() }
    fun setRegion(r: String) = launch { prefs.setRegion(r) }
    fun setBaseCurrency(c: CurrencyCode) = launch { prefs.setBaseCurrency(c) }
    fun setMonthStartDay(d: Int) = launch { prefs.setMonthStartDay(d); prefs.markSetupDone(SetupItem.PERIODS) }
    fun setFirstDayOfWeek(d: DayOfWeek?) = launch { prefs.setFirstDayOfWeek(d); prefs.markSetupDone(SetupItem.PERIODS) }
    fun setTheme(t: ThemeMode) = launch { prefs.setTheme(t) }
    fun setDynamicColor(on: Boolean) = launch { prefs.setDynamicColor(on) }
    fun setDesign(d: com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign) = launch { prefs.setDesign(d) }
    fun setScreenAnimation(a: ScreenAnimation) = launch { prefs.setScreenAnimation(a) }
    fun setAnimationSpeed(s: AnimationSpeed) = launch { prefs.setAnimationSpeed(s) }
    fun setToastAnimations(on: Boolean) = launch { prefs.setToastAnimations(on) }
    fun updateReminder(change: (DailyReminder) -> DailyReminder) = launch { prefs.updateReminder(change) }
    fun setLoanDays(days: Int) = launch { prefs.setLoanDays(days) }
    fun tryReminder() = launch { reminders.showNow() }
    fun endTour() = launch { prefs.setTourDone() }
    fun rerunSetup() = launch { prefs.restartOnboarding() }

    /** Called after a successful authentication, so the user can't lock themselves out. */
    fun setAppLock(on: Boolean) = launch { prefs.setAppLock(on); if (on) prefs.markSetupDone(SetupItem.APP_LOCK) }
    fun setHideAmounts(on: Boolean) = launch { prefs.setHideAmounts(on); scheduler.refreshWidgets() }
    fun setSecureScreen(on: Boolean) = launch { prefs.setSecureScreen(on) }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}
