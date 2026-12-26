package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.SpendRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatsAndForecastTest {
    private var next = 1L
    private val today = LocalDate.of(2026, 12, 18)
    private fun d(s: String) = LocalDate.parse(s)
    private fun row(date: LocalDate, rupees: Int, shop: String? = null, note: String? = null, key: String? = null, top: String? = key, rule: Long? = null, category: Long? = 1, currency: String = "INR", base: Long? = rupees * 100L) =
        SpendRow(next++, DayKey.of(date), rupees * 100L, currency, base, shop, note, category, key, top, 1, null, rule)
    private fun monthly(shop: String, rupees: Int, from: String, times: Int, key: String? = null) = List(times) { row(d(from).plusMonths(it.toLong()), rupees, shop, key = key) }
    private fun find(rows: List<SpendRow>) = Repeats.find(rows, today)

    // ---- What repeats ----

    @Test fun findsWhatComesEveryMonthWeekAndYear() {
        val r = find(monthly("Netflix", 649, "2026-07-20", 5) + List(6) { row(today.minusWeeks(it.toLong()), 200, note = "Yoga class") } + listOf(row(d("2025-02-03"), 1499, "Domain"), row(d("2026-02-04"), 1499, "Domain")) + List(3) { row(d("2026-04-10").plusMonths(3L * it), 500, "Magazine") })
        assertEquals(mapOf("Netflix" to Every.MONTH, "Yoga class" to Every.WEEK, "Domain" to Every.YEAR, "Magazine" to Every.QUARTER), r.associate { it.name to it.every })
        assertEquals(listOf(d("2026-12-20"), d("2026-12-25"), d("2027-02-04"), d("2027-01-10")), listOf("Netflix", "Yoga class", "Domain", "Magazine").map { n -> r.first { it.name == n }.next })
        assertEquals("the dearest first", listOf("Yoga class", "Netflix", "Magazine", "Domain"), r.map { it.name })
        assertEquals(64900L * 12, r.first { it.name == "Netflix" }.yearMinor)
        assertTrue(r.none { it.stopped || it.bill })
    }

    @Test fun dinnersAndShoppingAreNoSubscription() {
        val random = Random(3)
        repeat(40) { _ ->
            val rows = List(60) { row(today.minusDays(random.nextLong(200)), random.nextInt(150, 900), "Swiggy", key = "food_delivery", top = "food") } +
                List(8) { row(today.minusDays(random.nextLong(200)), random.nextInt(500, 4000), "Amazon", key = "shopping") } +
                List(6) { row(d("2026-06-10").plusMonths(it.toLong()).plusDays(random.nextLong(6)), random.nextInt(150, 280), note = "Haircut", key = "personal_care") }
            assertEquals(emptyList<String>(), find(rows).map { it.name })
        }
    }

    @Test fun aPriceThatWentUp() {
        val r = find(monthly("Spotify", 99, "2026-06-05", 5) + monthly("Spotify", 119, "2026-11-05", 2)).single()
        assertEquals(9_900L to d("2026-10-05"), r.before)
        assertEquals(11_900L, r.amountMinor)
        assertNull("it became cheaper", find(monthly("Gym", 1200, "2026-06-05", 5) + monthly("Gym", 900, "2026-11-05", 2)).single().before)
    }

    @Test fun notPaidLately() {
        val old = find(monthly("News app", 199, "2026-04-09", 6)).single()
        assertTrue(old.stopped); assertEquals(d("2026-09-09"), old.last)
        assertFalse("a week late is only late", find(monthly("Gym", 900, "2026-09-11", 3)).single().stopped)
    }

    @Test fun aForgottenMonthAndTwoPlansAtOneShop() {
        assertEquals(Every.MONTH, find(monthly("Gym", 900, "2026-05-02", 8).filterIndexed { i, _ -> i != 4 }).single().every)
        val two = find(monthly("Google", 130, "2026-07-03", 5) + monthly("Google", 149, "2026-07-21", 5))
        assertEquals(setOf(13_000L, 14_900L), two.map { it.amountMinor }.toSet())
        assertEquals("each can be hidden by itself", 2, two.map { it.key }.distinct().size)
    }

    @Test fun billsAreToldApart() {
        val rows = listOf(d("2026-08-07") to 900, d("2026-09-06") to 1450, d("2026-10-08") to 1100, d("2026-11-07") to 1300).map { (day, rs) -> row(day, rs, note = "Electricity", key = "utilities", top = "bills") } +
            List(4) { row(d("2026-09-03").plusMonths(it.toLong()), 14_000, key = "rent", top = "bills", category = 9) } + monthly("Netflix", 649, "2026-08-20", 4, "bills") + monthly("Hotstar", 299, "2026-08-22", 4, "subscriptions")
        val r = find(rows).associateBy { it.name }
        assertEquals(setOf("Electricity", "", "Netflix", "Hotstar"), r.keys)
        assertEquals(listOf(true, true, false, false), listOf("Electricity", "", "Netflix", "Hotstar").map { r[it]!!.bill })
        assertNull("bills differ every month", r["Electricity"]!!.before)
    }

    @Test fun prepaidPlansComeEveryTwentyEightDays() {
        val r = find(List(4) { row(d("2026-09-01").plusDays(28L * it), 299, "Jio") }).single()
        assertEquals(d("2026-11-24").plusDays(28), r.next)
        assertEquals("the end of the month stays the end", d("2026-12-31"), find(listOf("2026-08-31", "2026-09-30", "2026-10-31", "2026-11-30").map { row(d(it), 500, "Rent") }).single().next.let { if (it.dayOfMonth >= 30) d("2026-12-31") else it })
    }

    // ---- The forecast ----

    private val december = DateRange(d("2026-12-01"), d("2026-12-31"))
    private val november = DateRange(d("2026-11-01"), d("2026-11-30"))
    private fun rule(name: String, rupees: Int, due: String, id: Long = 7, mode: RecurringMode = RecurringMode.REMIND, frequency: Frequency = Frequency.MONTHLY) = RecurringRuleEntity(
        id = id, kind = RecurringKind.OTHER, type = TransactionType.EXPENSE, amountMinor = rupees * 100L, currency = "INR", accountId = 1, categoryId = 1, note = name,
        frequency = frequency, dayOfPeriod = d(due).dayOfMonth, startDate = DayKey.of(d(due)), mode = mode, nextDueLocalDate = DayKey.of(d(due)),
    )
    private fun forecast(rows: List<SpendRow>, rules: List<RecurringRuleEntity> = emptyList(), reminded: Set<String> = emptySet(), hidden: Set<String> = emptySet(), on: LocalDate = today) =
        Forecaster.of(rows, rules, reminded, hidden, on, december, november, "INR", 100)
    /** 600 rupees every day since the start of October. */
    private val steady = generateSequence(d("2026-10-01")) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList().flatMap { listOf(row(it, 250, note = "Lunch ${it.toEpochDay() % 4}"), row(it, 350, note = "Things ${it.toEpochDay() % 3}")) }

    @Test fun spentPlusBillsPlusEverydayThings() {
        val f = forecast(steady + monthly("Netflix", 649, "2026-08-20", 4), listOf(rule("Wi-Fi", 799, "2026-12-28")))!!
        assertEquals(60_000L * 18, f.spentMinor)
        assertEquals(listOf("Netflix" to 64_900L, "Wi-Fi" to 79_900L), f.bills.map { it.name to it.minor })
        assertEquals(13 to 60_000L, f.days to f.perDayMinor)
        assertEquals(f.spentMinor + f.billsMinor + f.everydayMinor, f.totalMinor)
        assertEquals(20_000_00L, f.aboutMinor.let { it / 100_000 * 100_000 })
        assertEquals(18, f.soFar.size); assertEquals(f.spentMinor, f.soFar.last())
        assertTrue(f.lowMinor <= f.aboutMinor && f.highMinor >= f.aboutMinor)
        assertEquals(60_000L * 30 + 64_900, f.lastMonthMinor)
    }

    @Test fun todayCountsUntilHalfOfAUsualDayWasSpent() {
        val before = steady.filter { it.localDate < DayKey.of(today) }
        assertEquals(14, forecast(before)!!.days)
        assertEquals("a tea for one rupee", 14, forecast(before + row(today, 1, note = "Tea"))!!.days)
        assertEquals(13, forecast(before + row(today, 300, note = "Lunch"))!!.days)
    }

    @Test fun aNewPhoneSaysNothingAboutTomorrow() = assertEquals(60_000L, forecast(steady + row(d("2026-12-10"), 52_000, "Croma"))!!.perDayMinor)

    @Test fun aBillIsCountedOnce() {
        val netflix = monthly("Netflix", 649, "2026-08-20", 4)
        assertEquals("found in the entries, and a rule for it", 1, forecast(steady + netflix, listOf(rule("Netflix", 649, "2026-12-20")))!!.bills.size)
        assertEquals("already entered by hand", 0, forecast(steady + row(d("2026-12-17"), 799, note = "wi-fi"), listOf(rule("Wi-Fi", 799, "2026-12-18")))!!.bills.size)
        assertEquals("asked for, not entered yet", listOf(today), forecast(steady, listOf(rule("Wi-Fi", 799, "2027-01-15")), setOf("7:20261215"))!!.bills.map { it.date })
        assertEquals("every week", 2, forecast(steady, listOf(rule("Maid", 500, "2026-12-21", frequency = Frequency.WEEKLY)))!!.bills.size)
        assertEquals("not a subscription", 0, forecast(steady + netflix, hidden = setOf("netflix"))!!.bills.size)
    }

    @Test fun saysNothingWithTooLittle() {
        assertNull(forecast(emptyList()))
        assertNull(forecast(steady.filter { it.localDate >= 20261214 }))
        assertNull("the month is over", Forecaster.of(steady + row(d("2026-12-31"), 400, note = "Dinner"), emptyList(), emptySet(), emptySet(), d("2026-12-31"), december, november, "INR", 100))
        assertNull("last month was only half written down", forecast(steady.filter { it.localDate >= 20261115 })!!.lastMonthMinor)
    }

    @Test fun roundFigures() {
        assertEquals(35_300_00L, Forecaster.round(35_258_00, 3)); assertEquals(620_00L, Forecaster.round(618_43, 2)); assertEquals(0L, Forecaster.round(0, 3))
    }

    /** Made-up people with rent, bills, daily small things and now and then something big: how close does it come? */
    @Test fun isCloseMostOfTheTime() {
        val errors = mutableListOf<Double>(); var inside = 0; var n = 0
        for (seed in 1..120) {
            val r = Random(seed)
            val rows = mutableListOf<SpendRow>()
            var day = d("2026-08-10")
            val scale = r.nextInt(1, 6)
            while (!day.isAfter(december.endInclusive)) {
                repeat(r.nextInt(0, 5)) { rows += row(day, r.nextInt(20, 180) * scale, note = "n${r.nextInt(9)}", key = "food", top = "food") }
                if (day.dayOfWeek.value >= 6 && r.nextInt(3) > 0) rows += row(day, r.nextInt(300, 900) * scale, "Shop ${r.nextInt(4)}", key = "shopping")
                if (r.nextInt(25) == 0) rows += row(day, r.nextInt(1000, 3000) * scale, "Store ${r.nextInt(9)}", key = "shopping")
                if (day.dayOfMonth == 3) rows += row(day, 9000 * scale, note = "Rent", key = "rent", top = "bills")
                if (day.dayOfMonth == 21) rows += row(day, r.nextInt(900, 1400), note = "Power", key = "utilities", top = "bills")
                day = day.plusDays(1)
            }
            val real = rows.filter { it.localDate in december.startKey..december.endKey }.sumOf { it.amountMinor }
            for (on in listOf(d("2026-12-08"), d("2026-12-15"), d("2026-12-22"))) {
                // Any time of the day: only some of today's entries are there yet.
                val todays = rows.filter { it.localDate == DayKey.of(on) }.let { it.take(r.nextInt(0, it.size + 1)) }
                val f = assertNotNullAnd(forecast(rows.filter { it.localDate < DayKey.of(on) } + todays, on = on))
                errors += abs(f.totalMinor - real).toDouble() / real; n++
                if (real in f.lowMinor..f.highMinor) inside++
            }
        }
        println("FORECAST mean error ${"%.1f".format(errors.average() * 100)}%, worst ${"%.0f".format(errors.max() * 100)}%, inside the range $inside of $n")
        assertTrue("mean error ${errors.average()}", errors.average() < 0.1)
        assertTrue("inside $inside of $n", inside >= n * 7 / 10)
    }

    private fun assertNotNullAnd(f: Forecast?): Forecast { assertNotNull(f); return f!! }
}
