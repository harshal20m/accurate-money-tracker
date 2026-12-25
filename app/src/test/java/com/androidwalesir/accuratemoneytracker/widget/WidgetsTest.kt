package com.androidwalesir.accuratemoneytracker.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalDepositEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val system = AppWidgetManager.getInstance(ctx)
    private val app = EntryPointAccessors.fromApplication(ctx, WidgetEntryPoint::class.java)
    private val alarms get() = shadowOf(ctx.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private var last = 0

    private fun place(kind: Class<out MoneyWidgetReceiver>, wide: Int = 150, high: Int = 72): Int {
        val id = ++last
        shadowOf(system).addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(ctx, kind); initialLayout = androidx.glance.appwidget.R.layout.glance_default_loading_layout })
        system.updateAppWidgetOptions(id, Bundle().apply {
            for (k in listOf(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)) putInt(k, wide)
            for (k in listOf(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)) putInt(k, high)
        })
        return id
    }

    /** The main thread and its clock stand still in a test unless they're moved on. Counted in rounds: the clock is no measure then. */
    private fun tick() { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); Thread.sleep(1) }

    /** Glance composes on the main thread. */
    private fun <T> run(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.Default).async { block() }
        var rounds = 0
        while (!job.isCompleted) { check(++rounds < 8_000) { "hangs" }; tick() }
        return job.getCompleted()
    }

    /** The app's own jobs draw too. The main thread is reset after a test, and a picture begun before would never be finished. */
    @After fun finish() {
        var quiet = 0; var rounds = 0
        while (quiet < 40 && ++rounds < 4_000) { tick(); if (Widgets.busy) quiet = 0 else quiet++ }
    }

    private fun texts(id: Int): List<String> {
        fun of(v: View): List<String> = when (v) { is TextView -> listOf(v.text.toString()); is ViewGroup -> (0 until v.childCount).flatMap { of(v.getChildAt(it)) }; else -> emptyList() }
        return of(shadowOf(system).getViewFor(id)).filter { it.isNotBlank() }
    }

    /** Why a picture failed: drawing itself only writes it down. */
    private fun assertDrawn(what: String) = assertTrue(
        what + org.robolectric.shadows.ShadowLog.getLogsForTag("Widgets").joinToString { "\n${it.msg}: ${it.throwable?.stackTraceToString()?.take(900)}" }, Widgets.drawnToday(ctx),
    )

    private suspend fun setUp() = app.prefs().completeOnboarding("IN", CurrencyCode("INR"))

    private suspend fun fill() {
        val db = app.database(); val today = LocalDate.now()
        val account = db.accountDao().insert(AccountEntity(name = "Cash", type = AccountType.CASH, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        val food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "🍕", color = 0, type = CategoryType.EXPENSE))
        db.categoryDao().insert(CategoryEntity(name = "Old", icon = "🕰", color = 0, type = CategoryType.EXPENSE, isArchived = true))
        for ((ago, amount) in listOf(0L to 5_050L, 3L to 20_000L)) today.minusDays(ago).let { day ->
            db.transactionDao().insert(TransactionEntity(type = TransactionType.EXPENSE, amountMinor = amount, currency = "INR", accountId = account, baseAmountMinor = amount, categoryId = food,
                dateTime = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), zoneId = "UTC", localDate = DayKey.of(day), createdAt = 0, updatedAt = 0))
        }
        app.budgets().save(BudgetEntity(categoryId = null, amountMinor = 10_000_000, period = BudgetPeriod.MONTHLY))
        val goal = db.goalDao().insert(GoalEntity(name = "Goa trip", icon = "🏖️", color = 0, targetMinor = 100_000, currency = "INR", createdAt = 0))
        db.goalDao().insertDeposit(GoalDepositEntity(goalId = goal, amountMinor = 45_000, localDate = DayKey.of(today), createdAt = 0))
        db.recurringDao().insert(RecurringRuleEntity(kind = RecurringKind.RENT, type = TransactionType.EXPENSE, amountMinor = 1_500_000, currency = "INR", accountId = account, categoryId = food, note = "House rent",
            frequency = Frequency.MONTHLY, startDate = DayKey.of(today), mode = RecurringMode.REMIND, nextDueLocalDate = DayKey.of(today.plusDays(1))))
    }

    @Test fun everyWidgetIsDrawnInEverySize() {
        // As low and narrow as a launcher may make them, the usual size, and pulled wide.
        val ids = Widgets.kinds.keys.flatMap { kind -> listOf(110 to 40, 150 to 72, 330 to 110).map { (w, h) -> place(kind, w, h) } }
        // Before the setup, without anything to show, and with everything: none may fail.
        run { Widgets.draw(ctx) }
        assertDrawn("not set up")
        for (id in ids) assertEquals(listOf(ctx.getString(R.string.widget_setup)), texts(id))
        for (step in listOf<suspend () -> Unit>({ setUp() }, { fill() }, { app.prefs().setDesign(AppDesign.EMERALD_DECO) })) {
            Widgets.notes(ctx).edit().clear().commit()
            run { step(); Widgets.draw(ctx) }
            assertDrawn("step")
        }
    }

    @Test fun whatTheSmallOnesSay() {
        run { setUp() }
        val left = place(LeftTodayWidgetReceiver::class.java); val goal = place(GoalWidgetReceiver::class.java); val next = place(NextPaymentWidgetReceiver::class.java); val days = place(LastDaysWidgetReceiver::class.java, wide = 200)
        run { Widgets.draw(ctx) }
        assertEquals(listOf("No monthly budget yet  ›"), texts(left)); assertEquals(listOf("No savings goal yet  ›"), texts(goal)); assertEquals(listOf("No recurring payment yet  ›"), texts(next))
        run { fill(); Widgets.draw(ctx) }
        assertTrue("${texts(left)}", "Left for today" in texts(left))
        assertEquals(listOf("🏖️", "Goa trip", "₹550.00 to go"), texts(goal))
        assertEquals(listOf("🍕", "Tomorrow", "House rent", "₹15,000.00"), texts(next))
        assertEquals("₹250.50", texts(days)[1])
    }

    @Test fun theAlarmsForMidnight() {
        assertFalse("no widget, no alarm", NewDayReceiver.arm(ctx))
        assertEquals(0, alarms.size)
        place(TodayWidgetReceiver::class.java)
        assertTrue(NewDayReceiver.arm(ctx))
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals("one that comes even in deep sleep", listOf(0L, 600_000L), alarms.map { it.triggerAtMs - midnight }.sorted())
        NewDayReceiver.arm(ctx)
        assertEquals("set again, not added", 2, alarms.size)
    }

    @Test fun aNewGoalAsksForNewPictures() {
        NewDayReceiver.arm(ctx)
        assertFalse("without a widget nothing is watched", NewDayReceiver.placed.value)
        place(GoalWidgetReceiver::class.java); NewDayReceiver.arm(ctx)
        assertTrue(NewDayReceiver.placed.value)
        val changed = CoroutineScope(Dispatchers.Default).async { Widgets.changes(ctx).first() }
        // Watching begins a moment later, so one of several changes has to be noticed.
        run { var n = 0; while (!changed.isCompleted && n++ < 100) { app.database().goalDao().insert(GoalEntity(name = "Goa", icon = "", color = 0, targetMinor = 1, currency = "INR", createdAt = 0)); delay(20) } }
        assertTrue(changed.isCompleted); assertTrue("goals" in changed.getCompleted())
    }

    @Test fun aPhoneThatStopsTheAppIsNoticed() {
        place(TodayWidgetReceiver::class.java)
        fun lost(hours: Long) { Widgets.notes(ctx).edit().putLong("expected", System.currentTimeMillis() - hours * 3_600_000).commit(); run { NewDayReceiver.catchUp(ctx) } }
        lost(5)
        assertFalse("just switched on: the phone was off at midnight", NewDayReceiver.wasStopped)
        ShadowSystemClock.advanceBy(Duration.ofHours(7))
        lost(1)
        assertFalse("a sleeping phone may be late", NewDayReceiver.wasStopped)
        lost(5)
        assertTrue(NewDayReceiver.wasStopped)
        assertDrawn("and the widgets are right again")
        // The next midnight is expected now, so an ordinary start says nothing.
        run { NewDayReceiver.catchUp(ctx) }
        assertFalse(NewDayReceiver.wasStopped)
        lost(5); NewDayReceiver.told()
        assertFalse(NewDayReceiver.wasStopped)
        // The app was started by the alarm itself, only very late.
        lost(5)
        NewDayReceiver().onReceive(ctx, shadowOf(alarms.first().operation).savedIntent)
        assertFalse(NewDayReceiver.wasStopped)
    }

    @Test fun amountsAreAsExactAsTheRoomAllows() {
        val today = LocalDate.of(2026, 12, 25)
        val d = WidgetData(true, CurrencyCode("INR"), today, 0, 0, DateRange(today, today), 0, null, emptyMap(), DayOfWeek.MONDAY, MoneyFormatter(Locale("en", "IN")), ctx, WidgetLook.of(ctx, UserPrefs()), dates = Locale("en", "IN"))
        assertEquals(listOf("₹32,419.50", "₹32,420", "₹32.4K", "₹32K"), (200 downTo 10).map { d.money(3_241_950, it.toFloat(), 14) }.distinct())
        assertEquals("small amounts are never shortened", listOf("₹976.00", "₹976"), (200 downTo 10).map { d.money(97_600, it.toFloat(), 14) }.distinct())
        assertEquals("a smaller font before a shorter amount", 13, d.fontFor(3_241_950, 51f, 20, 13))
        assertEquals(listOf(11, 14), d.fit(60f, 11, 14))
        assertTrue(d.lines(*d.fit(24f, 11, 14).toIntArray()) <= 24f)
        assertEquals("25 Dec", d.day(today)); assertEquals("Fri, 25 Dec", d.day(today, weekday = true))
        assertEquals("Dec 25", d.copy(dates = Locale.US).day(today))
    }
}
