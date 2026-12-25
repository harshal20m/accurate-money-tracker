package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.export.Csv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate

class Phase3DomainTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun row(
        type: TransactionType, day: String, base: Long?, amount: Long = base ?: 0, cat: Long? = 1, top: Long? = cat,
        acct: Long = 1, mode: String? = null, merchant: String? = null, currency: String = "INR",
    ) = StatRow(0, type, DayKey.of(d(day)), amount, currency, base, cat, top, acct, mode, merchant)

    // ---- Insights ----

    @Test fun insightsRollUpCategoriesAndSkipUnconverted() {
        val range = DateRange(d("2026-12-01"), d("2026-12-31"))
        val rows = listOf(
            row(TransactionType.EXPENSE, "2026-12-01", 100, cat = 11, top = 1, merchant = "Blue Tokai"),
            row(TransactionType.EXPENSE, "2026-12-02", 300, cat = 1, top = 1, merchant = "blue  tokai "),
            row(TransactionType.EXPENSE, "2026-12-02", 50, cat = 2, top = 2, mode = "UPI"),
            row(TransactionType.EXPENSE, "2026-12-03", null, amount = 999, cat = 2),
            row(TransactionType.INCOME, "2026-12-05", 5000, cat = 9),
            row(TransactionType.EXPENSE, "2027-01-01", 7, cat = 2), // outside range
        )
        val r = InsightsCalculator.compute(rows, range, useBase = true)
        assertEquals(450L, r.expenseMinor)
        assertEquals(5000L, r.incomeMinor)
        assertEquals(1, r.unconverted)
        assertEquals(listOf<Pair<Long?, Long>>(1L to 400L, 2L to 50L), r.byCategory)
        assertEquals(listOf("Blue Tokai" to 400L), r.topMerchants)
        assertEquals(BucketSize.DAY, r.bucketSize)
        assertEquals(31, r.buckets.size)
        assertEquals(350L, r.buckets[1].expenseMinor)
        assertEquals(350L, r.byWeekday[d("2026-12-02").dayOfWeek])
        assertEquals(listOf<Pair<String?, Long>>(null to 400L, "UPI" to 50L), r.byPaymentMode)

        // Currency mode uses face values, so the unconverted row counts.
        val usd = InsightsCalculator.compute(rows, range, useBase = false)
        assertEquals(450L + 999L, usd.expenseMinor)
        assertEquals(0, usd.unconverted)
    }

    @Test fun aSmallShareIsNotNothing() {
        assertEquals("25%", InsightsCalculator.share(25, 100))
        assertEquals("<1%", InsightsCalculator.share(883, 184_600_00))
        assertEquals("1%", InsightsCalculator.share(5, 1_000))
        assertEquals("0%", InsightsCalculator.share(0, 100))
        assertEquals("100%", InsightsCalculator.share(100, 100))
        assertEquals("0%", InsightsCalculator.share(0, 0))
    }

    @Test fun aRunningMonthIsComparedWithAsManyDays() {
        val november = DateRange(d("2026-11-01"), d("2026-11-30"))
        val december = DateRange(d("2026-12-01"), d("2026-12-31"))
        val rows = listOf(
            row(TransactionType.EXPENSE, "2026-11-10", 1_000),
            row(TransactionType.EXPENSE, "2026-11-28", 9_000),
            row(TransactionType.EXPENSE, "2026-12-08", 1_200),
            row(TransactionType.EXPENSE, "2026-12-30", 500), // entered ahead
        )
        fun change(today: String) = InsightsCalculator.change(rows, december, november, d(today), useBase = true)
        assertEquals(InsightsCalculator.Change(20, 1_000, soFar = true), change("2026-12-25"))
        assertEquals("on its last day it's whole", InsightsCalculator.Change(-83, 10_000, soFar = false), change("2026-12-31"))
        assertEquals("a month of the past", InsightsCalculator.Change(-83, 10_000, soFar = false), change("2027-02-15"))
        assertEquals("nothing by this day last month", InsightsCalculator.Change(null, 0, soFar = true), change("2026-12-09"))
    }

    @Test fun longRangesBucketByMonthAndPerPeriodTotals() {
        val range = DateRange(d("2026-01-01"), d("2026-12-31"))
        val rows = listOf(row(TransactionType.EXPENSE, "2026-03-15", 10), row(TransactionType.EXPENSE, "2026-03-31", 5), row(TransactionType.INCOME, "2026-04-01", 7))
        val r = InsightsCalculator.compute(rows, range, true)
        assertEquals(BucketSize.MONTH, r.bucketSize)
        assertEquals(12, r.buckets.size)
        assertEquals(15L, r.buckets[2].expenseMinor)
        val periods = listOf(DateRange(d("2026-03-01"), d("2026-03-31")), DateRange(d("2026-04-01"), d("2026-04-30")))
        val t = InsightsCalculator.perPeriod(rows, periods, true)
        assertEquals(15L, t[0].expenseMinor)
        assertEquals(7L, t[1].incomeMinor)
        assertEquals(50, InsightsCalculator.changePercent(150, 100))
        assertNull(InsightsCalculator.changePercent(150, 0))
    }

    // ---- Budgets ----

    private fun budget(amount: Long, period: BudgetPeriod = BudgetPeriod.MONTHLY, cat: Long? = null, rollover: Boolean = false, thresholds: String = "50,80,100") =
        BudgetEntity(id = 7, categoryId = cat, amountMinor = amount, period = period, rollover = rollover, alertThresholds = thresholds)

    @Test fun whatIsLeftForTodaySoTheBudgetLasts() {
        fun left(day: String, spent: Long, today: Long = 0, limit: Long = 3100) =
            BudgetStatus(budget(limit), DateRange(d("2026-12-01"), d("2026-12-31")), limit, spent, 0, today).leftToday(d(day))
        assertEquals("an even share for each of the 31 days", 100, left("2026-12-01", 0))
        assertEquals("less what today took already", 60, left("2026-12-01", 40, today = 40))
        assertEquals("over for today, not over the budget", -50, left("2026-12-01", 150, today = 150))
        // What a day took too much is spread over the days that are left.
        assertEquals((3100L - 150) / 30, left("2026-12-02", 150))
        assertEquals("the last day gets all that's left", 700, left("2026-12-31", 2400))
        // Used up: that's what counts, not today.
        assertEquals(-200, left("2026-12-20", 1200, limit = 1000))
        assertEquals(-200, left("2026-12-20", 1200, today = 300, limit = 1000))
    }

    @Test fun monthlyBudgetFollowsMonthStartDayAndCategoryTree() {
        val b = budget(1000, cat = 1)
        val rows = listOf(
            row(TransactionType.EXPENSE, "2026-12-24", 500, cat = 11, top = 1), // previous period (start day 25)
            row(TransactionType.EXPENSE, "2026-12-25", 300, cat = 11, top = 1),
            row(TransactionType.EXPENSE, "2027-01-10", 200, cat = 1, top = 1),
            row(TransactionType.EXPENSE, "2027-01-10", 900, cat = 2, top = 2), // other category
            row(TransactionType.EXPENSE, "2027-01-11", null, amount = 50, cat = 1, top = 1),
            row(TransactionType.INCOME, "2027-01-11", 10_000, cat = 1),
        )
        val s = BudgetMath.evaluate(b, rows, d("2027-01-12"), monthStartDay = 25, firstDay = DayOfWeek.MONDAY)!!
        assertEquals(DateRange(d("2026-12-25"), d("2027-01-24")), s.range)
        assertEquals(500L, s.spentMinor)
        assertEquals(1, s.unconverted)
        assertEquals(50, s.percent)
        assertEquals(500L, s.remainingMinor)
        assertEquals("nothing today", 0L, s.todayMinor)
        assertEquals("only this category and what's below it", 200L, BudgetMath.evaluate(b, rows, d("2027-01-10"), 25, DayOfWeek.MONDAY)!!.todayMinor)
    }

    @Test fun rolloverCarriesLeftoverAndOverspend() {
        val rows = listOf(row(TransactionType.EXPENSE, "2026-11-10", 700), row(TransactionType.EXPENSE, "2026-12-03", 100))
        val leftover = BudgetMath.evaluate(budget(1000, rollover = true), rows, d("2026-12-18"), 1, DayOfWeek.MONDAY)!!
        assertEquals(1300L, leftover.limitMinor)
        val over = BudgetMath.evaluate(budget(500, rollover = true), rows, d("2026-12-18"), 1, DayOfWeek.MONDAY)!!
        assertEquals(300L, over.limitMinor)
        assertEquals(DateRange(d("2026-11-01"), d("2026-12-31")), BudgetMath.queryRange(budget(1, rollover = true), d("2026-12-18"), 1, DayOfWeek.MONDAY))
    }

    @Test fun weeklyAndCustomPeriods() {
        val w = BudgetMath.period(budget(1, BudgetPeriod.WEEKLY), d("2026-12-18"), 1, DayOfWeek.SUNDAY)
        assertEquals(DateRange(d("2026-12-13"), d("2026-12-19")), w)
        val c = BudgetMath.period(budget(1, BudgetPeriod.CUSTOM).copy(customStart = 20261230, customEnd = 20261220), d("2026-12-18"), 1, DayOfWeek.SUNDAY)
        assertEquals(DateRange(d("2026-12-20"), d("2026-12-30")), c)
        assertNull(BudgetMath.period(budget(1, BudgetPeriod.CUSTOM), d("2026-12-18"), 1, DayOfWeek.SUNDAY))
    }

    @Test fun alertsFireOncePerThreshold() {
        val s = BudgetStatus(budget(1000), DateRange(d("2026-12-01"), d("2026-12-31")), 1000, 850, 0)
        assertEquals(80, BudgetMath.alertFor(s, emptySet()))
        assertNull(BudgetMath.alertFor(s, setOf(80)))
        assertEquals(50, BudgetMath.alertFor(s.copy(spentMinor = 600), emptySet()))
        assertEquals(100, BudgetMath.alertFor(s.copy(spentMinor = 1200), setOf(50, 80)))
        assertEquals("7:20261201:80", BudgetMath.alertKey(s, 80))
        assertEquals(listOf(50, 80, 100), BudgetMath.thresholds(" 100,50, x,80,80"))
        assertEquals(100, s.copy(limitMinor = 0).percent) // overspent a zero/negative rolled-over limit
    }

    // ---- Recurrence ----

    private fun rule(start: String, freq: Frequency, interval: Int = 1, end: String? = null, left: Int? = null, next: String = start) =
        RecurringRuleEntity(
            kind = RecurringKind.RENT, type = TransactionType.EXPENSE, amountMinor = 100, currency = "INR", accountId = 1,
            frequency = freq, interval = interval, dayOfPeriod = if (freq == Frequency.MONTHLY || freq == Frequency.YEARLY) d(start).dayOfMonth else null,
            startDate = DayKey.of(d(start)), endDate = end?.let { DayKey.of(d(it)) }, occurrencesLeft = left,
            mode = RecurringMode.AUTO_CREATE, nextDueLocalDate = DayKey.of(d(next)),
        )

    @Test fun monthlyOn31stClampsAndReturns() {
        val a = d("2027-01-31")
        val feb = Recurrence.next(a, Frequency.MONTHLY, 1, 31)
        assertEquals(d("2027-02-28"), feb)
        assertEquals(d("2027-03-31"), Recurrence.next(feb, Frequency.MONTHLY, 1, 31))
        assertEquals(d("2028-02-29"), Recurrence.next(d("2027-02-28"), Frequency.YEARLY, 1, 29))
        assertEquals(d("2027-01-14"), Recurrence.next(d("2026-12-31"), Frequency.WEEKLY, 2, null))
    }

    @Test fun dueCatchesUpAndRespectsLimits() {
        val r = Recurrence.due(rule("2026-10-05", Frequency.MONTHLY), d("2026-12-18"))
        assertEquals(listOf(d("2026-10-05"), d("2026-11-05"), d("2026-12-05")), r.dates)
        assertEquals(d("2027-01-05"), r.nextDue)

        val counted = Recurrence.due(rule("2026-10-05", Frequency.MONTHLY, left = 2), d("2026-12-18"))
        assertEquals(2, counted.dates.size)
        assertNull(counted.nextDue)
        assertEquals(0, counted.occurrencesLeft)

        val ended = Recurrence.due(rule("2026-12-01", Frequency.WEEKLY, end = "2026-12-10"), d("2026-12-18"))
        assertEquals(listOf(d("2026-12-01"), d("2026-12-08")), ended.dates)
        assertNull(ended.nextDue)

        val notYet = Recurrence.due(rule("2026-12-25", Frequency.DAILY), d("2026-12-18"))
        assertEquals(emptyList<LocalDate>(), notYet.dates)
        assertEquals(d("2026-12-25"), notYet.nextDue)
    }

    // ---- FX ----

    private val ecb = """
        <?xml version="1.0" encoding="UTF-8"?>
        <gesmes:Envelope><Cube><Cube time='2026-12-17'>
        <Cube currency='USD' rate='1.0500'/><Cube currency='JPY' rate='160.00'/><Cube currency='INR' rate='89.25'/>
        </Cube></Cube></gesmes:Envelope>
    """.trimIndent()

    @Test fun parsesEcbAndCrossesThroughEuro() {
        val fx = FxRates.parseEcb(ecb)!!
        assertEquals(d("2026-12-17"), fx.date)
        assertEquals(BigDecimal("85"), fx.rate(CurrencyCode("USD"), CurrencyCode("INR")))
        assertEquals(BigDecimal("89.25"), fx.rate(CurrencyCode("EUR"), CurrencyCode("INR")))
        // 10.00 USD → 1,523.81 JPY → yen has no minor units
        assertEquals(Money(1524, CurrencyCode("JPY")), fx.convert(Money(1000, CurrencyCode("USD")), CurrencyCode("JPY")))
        assertNull(fx.rate(CurrencyCode("USD"), CurrencyCode("BRL")))
        assertNull(FxRates.parseEcb("<html>maintenance</html>"))
    }

    @Test fun frankfurterRatesParse() {
        val fx = FxRates.parseFrankfurter("""{"amount":1.0,"base":"EUR","date":"2026-12-18","rates":{"IDR":19717.36,"INR":98.813,"USD":1.0704}}""")!!
        assertEquals(LocalDate.of(2026, 12, 18), fx.date)
        assertEquals("92.31", fx.rate(CurrencyCode("USD"), CurrencyCode("INR"))!!.setScale(2, java.math.RoundingMode.HALF_EVEN).toPlainString())
        assertNull(FxRates.parseFrankfurter("<html>Security Check</html>"))
        assertNull(FxRates.parseFrankfurter("""{"base":"USD","date":"2026-12-18","rates":{"INR":92.3}}"""))
    }

    // ---- CSV ----

    @Test fun csvEscapesAndDefusesFormulas() {
        assertEquals("plain", Csv.escape("plain"))
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("'=SUM(A1)", Csv.escape("=SUM(A1)"))
        assertEquals("-250.00", Csv.escape("-250.00"))
        assertEquals("", Csv.escape(null))
        assertEquals("a,\"b\nc\",", Csv.line(listOf("a", "b\nc", null)))
    }
}
