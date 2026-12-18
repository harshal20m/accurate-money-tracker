package com.androidwalesir.accuratemoneytracker.data.prefs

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
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

/** Optional setup steps shown on the home "Finish setting up" card. */
enum class SetupItem { ACCOUNTS, PERIODS, CATEGORIES }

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
    val setupChecklistDismissed: Boolean = false,
    val setupCompleted: Set<SetupItem> = emptySet(),
    val lastUsedAccountId: Long? = null,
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
            setupChecklistDismissed = p[CHECKLIST_DISMISSED] ?: false,
            setupCompleted = p[SETUP_COMPLETED].orEmpty()
                .mapNotNull { runCatching { SetupItem.valueOf(it) }.getOrNull() }.toSet(),
            lastUsedAccountId = p[LAST_ACCOUNT],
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
    suspend fun dismissChecklist() = store.edit { it[CHECKLIST_DISMISSED] = true }
    suspend fun markSetupDone(item: SetupItem) = store.edit {
        it[SETUP_COMPLETED] = it[SETUP_COMPLETED].orEmpty() + item.name
    }
    suspend fun setLastUsedAccount(id: Long) = store.edit { it[LAST_ACCOUNT] = id }

    private companion object {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val REGION = stringPreferencesKey("region")
        val BASE_CURRENCY = stringPreferencesKey("base_currency")
        val MONTH_START_DAY = intPreferencesKey("month_start_day")
        val FIRST_DAY_OF_WEEK = intPreferencesKey("first_day_of_week")
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val CHECKLIST_DISMISSED = booleanPreferencesKey("setup_checklist_dismissed")
        val SETUP_COMPLETED = stringSetPreferencesKey("setup_completed")
        val LAST_ACCOUNT = longPreferencesKey("last_used_account")
    }
}
