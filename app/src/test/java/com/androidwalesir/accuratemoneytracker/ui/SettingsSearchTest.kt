package com.androidwalesir.accuratemoneytracker.ui

import android.content.res.Configuration
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.domain.SettingsSearch
import com.androidwalesir.accuratemoneytracker.domain.SettingsTips
import com.androidwalesir.accuratemoneytracker.domain.SettingsTips.Tip
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.Setting
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.settingEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

/** With the app's real texts. */
@RunWith(RobolectricTestRunner::class)
class SettingsSearchTest {
    private fun find(query: String, language: String = "en", p: UserPrefs = UserPrefs()): List<Setting> {
        val app = RuntimeEnvironment.getApplication()
        val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
        return SettingsSearch.find(query, settingEntries(context, p))
    }

    @Test fun everydayWordsFindTheSetting() {
        for ((query, setting) in listOf(
            "fingerprint" to Setting.APP_LOCK, "password" to Setting.APP_LOCK, "salary day" to Setting.MONTH_START, "wallpaper" to Setting.DESIGN, "hindi" to Setting.LANGUAGE,
            "dollar" to Setting.CURRENCY, "exchange rate" to Setting.RATES, "delete" to Setting.CLEAR, "version" to Setting.ABOUT, "monday" to Setting.FIRST_DAY,
            "how to change the theme" to Setting.THEME, "daily reminder" to Setting.DAILY, "notification" to Setting.DAILY, "trip" to Setting.PROJECTS, "App Lock" to Setting.APP_LOCK,
            "speed" to Setting.ANIMATIONS, "gemini" to Setting.AI, "tutorial" to Setting.TOUR, "screenshot" to Setting.SCREENSHOTS, "backup" to Setting.BACKUP, "favorite" to Setting.FAVOURITES, "one tap" to Setting.FAVOURITES, "quick settings" to Setting.TILES, "tile" to Setting.TILES,
        )) assertEquals(query, setting, find(query).firstOrNull())
        assertEquals(listOf(Setting.HIDE_AMOUNTS, Setting.SCREENSHOTS), find("hide"))
    }

    @Test fun hindiMarathiAndEnglishAllWork() {
        for ((query, setting) in listOf("फ़िंगरप्रिंट" to Setting.APP_LOCK, "फिंगरप्रिंट" to Setting.APP_LOCK, "सैलरी" to Setting.MONTH_START, "वॉलपेपर" to Setting.DESIGN, "fingerprint" to Setting.APP_LOCK, "भाषा" to Setting.LANGUAGE)) {
            assertEquals(query, setting, find(query, "hi").firstOrNull())
        }
        for ((query, setting) in listOf("फिंगरप्रिंट" to Setting.APP_LOCK, "पगार" to Setting.MONTH_START, "वॉलपेपर" to Setting.DESIGN, "salary" to Setting.MONTH_START)) {
            assertEquals(query, setting, find(query, "mr").firstOrNull())
        }
    }

    @Test fun everySettingIsFoundByItsOwnName() {
        val app = RuntimeEnvironment.getApplication()
        for (language in listOf("en", "hi", "mr")) {
            val res = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }).resources
            for (s in Setting.entries.filter { it.shown(UserPrefs()) }) assertTrue("$language $s", s in find(res.getString(s.title), language))
        }
    }

    @Test fun aSlipOfTheFingerIsForgiven() {
        assertEquals(Setting.APP_LOCK, find("fingreprint").first())
        assertEquals(Setting.DESIGN, find("walpaper").first())
        assertEquals(Setting.CURRENCY, find("curency").first())
        assertFalse("bank isn't back", Setting.DESIGN in find("bank"))
        assertTrue("bank isn't back", find("bark").isEmpty())
        assertTrue(find("xyzzy").isEmpty()); assertTrue(find("  ").isEmpty())
    }

    @Test fun withADesignThereIsNoThemeToFind() {
        val gold = UserPrefs(design = AppDesign.MIDNIGHT_GOLD)
        assertFalse(Setting.THEME in find("dark", p = gold))
        assertEquals(Setting.DESIGN, find("dark", p = gold).first())
        assertEquals(Setting.DESIGN, find("theme", p = gold).first())
    }

    private val day = 86_400_000L
    private val now = 20_000 * day
    private fun state(stopped: Boolean = false, entries: Int = 50, backupDaysAgo: Int = 1, lock: Boolean = true) =
        SettingsTips.State(stopped, entries, now - backupDaysAgo * day, lock, canLock = true)

    @Test fun suggestionsComeOnlyWhenTheyHelp() {
        assertNull(SettingsTips.pick(state(), emptySet(), now))
        assertEquals(Tip.BACKUP, SettingsTips.pick(state(backupDaysAgo = 21), emptySet(), now))
        assertEquals(3, SettingsTips.weeks(now - 21 * day, now))
        assertEquals(Tip.BACKUP, SettingsTips.pick(state().copy(lastBackup = 0), emptySet(), now))
        assertEquals(Tip.APP_LOCK, SettingsTips.pick(state(lock = false), emptySet(), now))
        assertNull(SettingsTips.pick(state(lock = false).copy(canLock = false), emptySet(), now))
        assertEquals("the phone's setting first", Tip.BACKGROUND, SettingsTips.pick(state(stopped = true, backupDaysAgo = 30, lock = false), emptySet(), now))
        assertNull("a new user has nothing to lose yet", SettingsTips.pick(state(entries = 3, backupDaysAgo = 400, lock = false), emptySet(), now))
    }

    @Test fun notNowIsRespected() {
        val old = state(backupDaysAgo = 21, lock = false)
        val hidden = SettingsTips.hide(Tip.BACKUP, emptySet(), now)
        assertNull("not the next one at once", SettingsTips.pick(old, hidden, now))
        assertNull(SettingsTips.pick(old, hidden, now + 6 * day))
        assertEquals(Tip.APP_LOCK, SettingsTips.pick(old, hidden, now + 8 * day))
        assertEquals(Tip.BACKUP, SettingsTips.pick(old, hidden, now + 31 * day))
        assertEquals(1, SettingsTips.hide(Tip.BACKUP, hidden, now + day).size)
    }
}
